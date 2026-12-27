package com.comssincy.app.core

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.VpnService
import android.os.ParcelFileDescriptor
import com.comssincy.app.MainActivity
import com.comssincy.app.model.EngineMode
import com.comssincy.app.model.TunnelStatus
import hev.htproxy.TProxyService
import java.io.File
import kotlin.concurrent.thread
import kotlinx.coroutines.*
import java.net.InetSocketAddress
import java.net.Socket

class HybridVpnService : VpnService() {
    private var tunInterface: ParcelFileDescriptor? = null
    private var singBoxProcess: Process? = null
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var tunnelJob: Job? = null

    private val destroyed = CompletableDeferred<Unit>()

    override fun onCreate() {
        super.onCreate()
        currentLifetime = destroyed
        requestStop = {
            tunnelJob?.cancel()
            stopTunnel()
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            tunnelJob?.cancel()
            stopTunnel()
            stopSelf()
            return START_NOT_STICKY
        }

        val configPath = intent?.getStringExtra(EXTRA_CONFIG_PATH)
        if (configPath.isNullOrBlank()) {
            stopSelf()
            return START_NOT_STICKY
        }
        val excludedPackages = intent.getStringArrayListExtra(EXTRA_EXCLUDED_PACKAGES).orEmpty()

        createNotificationChannel()
        startForeground(NOTIFICATION_ID, buildNotification("Подключение VPN…"))

        tunnelJob?.cancel()
        stopTunnel()
        tunnelJob = scope.launch {
            try {
                check(awaitPreviousExit()) { "Предыдущий процесс VPN ещё работает" }
                val exit = startTunnel(File(configPath), excludedPackages)
                ConnectionController.updateState(TunnelStatus.CONNECTED, EngineMode.VPN_SERVICE, "Android VPN")
                updateNotification("VPN подключён")
                val code = exit.await()
                error("sing-box завершил работу с кодом $code")
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (err: Exception) {
                ensureActive()
                val message = err.message ?: "Ошибка VPN"
                ConnectionController.appendLog("[VpnService] $message")
                ConnectionController.updateState(TunnelStatus.ERROR, null, message)
                stopTunnel()
                stopSelf(startId)
            }
        }
        return START_NOT_STICKY
    }

    private suspend fun startTunnel(configFile: File, excludedPackages: List<String>): Deferred<Int> {
        val bin = File(applicationInfo.nativeLibraryDir, "libsingbox.so")
        if (!bin.exists()) {
            error("Не найден бинарник sing-box: ${bin.absolutePath}")
        }

        ConnectionController.appendLog("[VpnService] Запуск sing-box...")
        singBoxProcess = ProcessBuilder(bin.absolutePath, "run", "-c", configFile.absolutePath)
            .directory(filesDir)
            .redirectErrorStream(true)
            .start()

        val proc = singBoxProcess!!
        val exit = CompletableDeferred<Int>()
        previousExit = exit
        thread(isDaemon = true, name = "singbox-vpn-log") {
            runCatching {
                proc.inputStream.bufferedReader().forEachLine { line ->
                    ConnectionController.appendLog("[sing-box] $line")
                }
            }
            // EOF normally follows process termination. Always reap even if the
            // service coroutine was cancelled during startup or reconnection.
            try {
                exit.complete(proc.waitFor())
            } catch (e: InterruptedException) {
                exit.completeExceptionally(e)
                Thread.currentThread().interrupt()
            }
        }
        proc.outputStream.close()
        proc.errorStream.close()

        // Probe only during startup. No periodic health checks once connected.
        val ready = withTimeoutOrNull(4000) {
            withContext(Dispatchers.IO) {
                while (proc.isAlive) {
                    try {
                        Socket().use {
                            it.connect(InetSocketAddress("127.0.0.1", SingBoxConfigGenerator.MIXED_PORT), 150)
                        }
                        return@withContext true
                    } catch (_: java.io.IOException) {
                        delay(100)
                    }
                }
                false
            }
        }
        check(proc.isAlive) { "sing-box завершил работу с кодом ${proc.exitValue()}" }
        check(ready == true) { "Локальный прокси не отвечает" }

        val builder = Builder()
            .setSession("DualHop")
            .setMtu(TUN_MTU)
            .addAddress("198.18.0.1", 30)
            .addRoute("0.0.0.0", 0)
            .addDnsServer("8.8.8.8")
            .addDisallowedApplication(packageName)
        excludedPackages.distinct().filter { it != packageName }.forEach { pkg ->
            runCatching { builder.addDisallowedApplication(pkg) }
        }

        tunInterface = builder.establish() ?: error("Система не выдала TUN-интерфейс")

        val tproxyConf = File(filesDir, "hev-socks5-tunnel.yml")
        tproxyConf.writeText(
            """
            tunnel:
              name: tun0
              mtu: $TUN_MTU
              multi-queue: false
            socks5:
              port: ${SingBoxConfigGenerator.MIXED_PORT}
              address: 127.0.0.1
              udp: 'udp'
            misc:
              task-stack-size: 81920
              tcp-buffer-size: 65536
              connect-timeout: 5000
              read-write-timeout: 60000
              log-level: warn
            """.trimIndent()
        )

        val started = TProxyService.TProxyStartService(tproxyConf.absolutePath, tunInterface!!.fd)
        if (!started) {
            error("hev-socks5-tunnel не смог запуститься")
        }
        ConnectionController.appendLog("[VpnService] TUN + hev-socks5-tunnel активны")
        return exit
    }

    private fun stopTunnel() {
        runCatching {
            if (TProxyService.TProxyIsRunning()) {
                TProxyService.TProxyStopService()
            }
        }
        runCatching { tunInterface?.close() }
        tunInterface = null

        runCatching { singBoxProcess?.destroyForcibly() }
        singBoxProcess = null
    }

    override fun onRevoke() {
        scope.launch {
            tunnelJob?.cancel()
            stopTunnel()
            ConnectionController.appendLog("[VpnService] Доступ к VPN отозван системой")
        }
        super.onRevoke()
    }

    override fun onDestroy() {
        scope.cancel()
        stopTunnel()
        if (ConnectionController.state.value.activeMode == EngineMode.VPN_SERVICE) {
            ConnectionController.updateState(TunnelStatus.DISCONNECTED, null, "Отключено")
        }
        if (currentLifetime === destroyed) {
            requestStop = null
            currentLifetime = null
        }
        destroyed.complete(Unit)
        super.onDestroy()
    }

    private fun createNotificationChannel() {
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, "DualHop VPN", NotificationManager.IMPORTANCE_LOW)
        )
    }

    private fun buildNotification(text: String): Notification {
        val openIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE
        )
        val stopIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, HybridVpnService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE
        )

        return Notification.Builder(this, CHANNEL_ID)
            .setContentTitle("DualHop")
            .setContentText(text)
            .setSmallIcon(android.R.drawable.ic_lock_lock)
            .setContentIntent(openIntent)
            .addAction(
                Notification.Action.Builder(
                    null,
                    "Остановить",
                    stopIntent
                ).build()
            )
            .setOngoing(true)
            .build()
    }

    private fun updateNotification(text: String) {
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.notify(NOTIFICATION_ID, buildNotification(text))
    }

    companion object {
        // Accessed on Main only. A service stop request is asynchronous.
        private var currentLifetime: CompletableDeferred<Unit>? = null
        private var requestStop: (() -> Unit)? = null
        private var previousExit: Deferred<Int>? = null

        private suspend fun awaitPreviousExit(): Boolean {
            val exit = previousExit ?: return true
            return withTimeoutOrNull(2000) { exit.join() } != null
        }

        suspend fun stopAndAwait(context: Context): Boolean {
            val lifetime = currentLifetime
            // Release the TUN before waiting for Android to unbind the service.
            requestStop?.invoke()
            context.stopService(Intent(context, HybridVpnService::class.java))
            if (lifetime != null && withTimeoutOrNull(4000) { lifetime.await() } == null) return false
            return awaitPreviousExit()
        }

        const val ACTION_START = "com.comssincy.app.VPN_START"
        const val ACTION_STOP = "com.comssincy.app.VPN_STOP"
        const val EXTRA_CONFIG_PATH = "config_path"
        const val EXTRA_EXCLUDED_PACKAGES = "excluded_packages"
        private const val CHANNEL_ID = "comss_incy_vpn"
        private const val NOTIFICATION_ID = 1001
        private const val TUN_MTU = 8500
    }
}
