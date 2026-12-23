package com.comssincy.app.core

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.VpnService
import android.os.Build
import android.os.ParcelFileDescriptor
import com.comssincy.app.MainActivity
import com.comssincy.app.model.EngineMode
import com.comssincy.app.model.TunnelStatus
import hev.htproxy.TProxyService
import java.io.File
import kotlin.concurrent.thread

class HybridVpnService : VpnService() {
    private var tunInterface: ParcelFileDescriptor? = null
    private var singBoxProcess: Process? = null
    private var logThread: Thread? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopTunnel()
            stopSelf()
            return START_NOT_STICKY
        }

        val configPath = intent?.getStringExtra(EXTRA_CONFIG_PATH)
        if (configPath.isNullOrBlank()) {
            stopSelf()
            return START_NOT_STICKY
        }

        createNotificationChannel()
        startForeground(NOTIFICATION_ID, buildNotification("Запуск туннеля Comss + INCY..."))

        runCatching {
            startTunnel(File(configPath))
            ConnectionController.updateState(
                status = TunnelStatus.CONNECTED,
                mode = EngineMode.VPN_SERVICE,
                message = "Активно (VpnService + hev-socks5-tunnel)"
            )
            updateNotification("Активно • VpnService")
        }.onFailure { err ->
            val msg = err.message ?: "Неизвестная ошибка VpnService"
            ConnectionController.appendLog("[VpnService ERROR] $msg")
            ConnectionController.updateState(
                status = TunnelStatus.ERROR,
                mode = null,
                message = msg
            )
            stopTunnel()
            stopSelf()
        }

        return START_STICKY
    }

    private fun startTunnel(configFile: File) {
        stopTunnel()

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
        logThread = thread(isDaemon = true, name = "singbox-vpn-log") {
            runCatching {
                proc.inputStream.bufferedReader().forEachLine { line ->
                    ConnectionController.appendLog("[sing-box] $line")
                }
            }
        }

        // Wait briefly for sing-box mixed port to bind
        Thread.sleep(450)
        if (!proc.isAlive) {
            error("sing-box завершил работу с кодом ${proc.exitValue()}")
        }

        val builder = Builder()
            .setSession("Comss + INCY")
            .setMtu(TUN_MTU)
            .addAddress("198.18.0.1", 30)
            .addRoute("0.0.0.0", 0)
            .addDnsServer("8.8.8.8")
            .addDisallowedApplication(packageName)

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
        logThread = null
    }

    override fun onRevoke() {
        ConnectionController.appendLog("[VpnService] Доступ к VPN отозван системой")
        stopTunnel()
        ConnectionController.updateState(TunnelStatus.DISCONNECTED, null, "Отключено")
        super.onRevoke()
    }

    override fun onDestroy() {
        stopTunnel()
        if (ConnectionController.state.value.activeMode == EngineMode.VPN_SERVICE) {
            ConnectionController.updateState(TunnelStatus.DISCONNECTED, null, "Отключено")
        }
        super.onDestroy()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Comss + INCY VPN",
                NotificationManager.IMPORTANCE_LOW
            )
            manager.createNotificationChannel(channel)
        }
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

        val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Notification.Builder(this, CHANNEL_ID)
        } else {
            @Suppress("DEPRECATION")
            Notification.Builder(this)
        }

        return builder
            .setContentTitle("Comss + INCY")
            .setContentText(text)
            .setSmallIcon(android.R.drawable.stat_sys_warning)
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
        const val ACTION_START = "com.comssincy.app.VPN_START"
        const val ACTION_STOP = "com.comssincy.app.VPN_STOP"
        const val EXTRA_CONFIG_PATH = "config_path"
        private const val CHANNEL_ID = "comss_incy_vpn"
        private const val NOTIFICATION_ID = 1001
        private const val TUN_MTU = 8500
    }
}
