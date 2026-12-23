package com.comssincy.app.core

import android.content.Context
import android.content.Intent
import android.net.VpnService
import com.comssincy.app.data.ComssRepository
import com.comssincy.app.data.ProfileParser
import com.comssincy.app.model.AppSettings
import com.comssincy.app.model.ComssNodesResponse
import com.comssincy.app.model.ConnectionState
import com.comssincy.app.model.EngineMode
import com.comssincy.app.model.ProxyProfile
import com.comssincy.app.model.TunnelStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.io.File
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale

object ConnectionController {
    private val operations = Mutex()
    private const val MAX_LOGS = 250
    private const val OFFICIAL_INCY_PACKAGE = "llc.itdev.incy"
    private val timeFmt = DateTimeFormatter.ofPattern("HH:mm:ss", Locale.ROOT)

    private val _state = MutableStateFlow(ConnectionState())
    val state: StateFlow<ConnectionState> = _state.asStateFlow()

    // Only copy the ring when a UI collector needs a snapshot.
    private val logBuffer = ArrayDeque<String>(MAX_LOGS)
    private val logVersion = MutableStateFlow(0L)
    val logs = logVersion.map { synchronized(this) { logBuffer.toList() } }

    private val _lastConfigJson = MutableStateFlow("")
    val lastConfigJson: StateFlow<String> = _lastConfigJson.asStateFlow()

    private val _rootAvailable = MutableStateFlow<Boolean?>(null)
    val rootAvailable: StateFlow<Boolean?> = _rootAvailable.asStateFlow()

    private val events = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    internal fun onRootLogClosed(context: Context, stillCurrent: () -> Boolean) {
        events.launch {
            operations.withLock {
                if (!stillCurrent() || state.value.activeMode != EngineMode.APATCH_TPROXY) return@withLock
                if (RootTProxyManager.daemonExited(context) && stopActive(context)) {
                    appendLog("[APatch] sing-box завершил работу")
                    updateState(TunnelStatus.ERROR, null, "Остановлен процесс sing-box")
                }
            }
        }
    }

    suspend fun initializeRoot(context: Context) = operations.withLock {
        if (_rootAvailable.value != null || state.value.status != TunnelStatus.DISCONNECTED) return@withLock
        if (checkRoot()) {
            runCatching {
                if (withContext(NonCancellable) { RootTProxyManager.restore(context, ::appendLog) }) {
                    updateState(TunnelStatus.CONNECTED, EngineMode.APATCH_TPROXY, "APatch")
                }
            }.onFailure {
                appendLog("[APatch] ${it.message}")
                if (it is RootTProxyManager.CleanupFailed) {
                    updateState(TunnelStatus.ERROR, EngineMode.APATCH_TPROXY, it.message.orEmpty())
                }
            }
        }
    }

    private suspend fun checkRoot(): Boolean {
        val ok = RootTProxyManager.isRootAvailable()
        _rootAvailable.value = ok
        appendLog(if (ok) "[Root] APatch / su доступен (uid=0)" else "[Root] Root недоступен, будет использован VpnService")
        return ok
    }

    fun updateState(status: TunnelStatus, mode: EngineMode?, message: String) {
        _state.value = ConnectionState(status = status, activeMode = mode, message = message)
    }

    @Synchronized
    fun appendLog(line: String) {
        val stamped = "${LocalTime.now().format(timeFmt)} ${line.take(4096)}"
        if (logBuffer.size == MAX_LOGS) logBuffer.removeFirst()
        logBuffer.addLast(stamped)
        logVersion.value++
    }

    @Synchronized
    fun clearLogs() {
        logBuffer.clear()
        logVersion.value++
    }

    private fun findExternalIncyUid(context: Context): Int? {
        return runCatching {
            @Suppress("DEPRECATION")
            context.packageManager.getApplicationInfo(OFFICIAL_INCY_PACKAGE, 0).uid
        }.getOrNull()
    }

    suspend fun resolveTargetMode(preferred: EngineMode): EngineMode {
        return when (preferred) {
            EngineMode.APATCH_TPROXY -> EngineMode.APATCH_TPROXY
            EngineMode.VPN_SERVICE -> EngineMode.VPN_SERVICE
            EngineMode.AUTO -> {
                val hasRoot = _rootAvailable.value ?: checkRoot()
                if (hasRoot) EngineMode.APATCH_TPROXY else EngineMode.VPN_SERVICE
            }
        }
    }

    suspend fun connect(
        context: Context,
        settings: AppSettings,
        profile: ProxyProfile?,
        nodes: ComssNodesResponse?,
        aiProxyProfile: ProxyProfile? = null,
        onNeedVpnPermission: (Intent) -> Unit
    ) = operations.withLock {
        // Finish a root transaction even if the activity is recreated.
        withContext(NonCancellable) {
            try {
                val previousMode = state.value.activeMode
                if (previousMode != null && !stopActive(context)) return@withContext
                connectInternal(context, settings, profile, nodes, aiProxyProfile,
                    previousMode == EngineMode.APATCH_TPROXY, onNeedVpnPermission)
            } catch (e: Exception) {
                val message = e.message ?: "Не удалось подключиться"
                appendLog("[Ошибка] $message")
                val owner = if (e is RootTProxyManager.CleanupFailed) EngineMode.APATCH_TPROXY else null
                updateState(TunnelStatus.ERROR, owner, message)
            }
        }
    }

    private suspend fun connectInternal(
        context: Context,
        settings: AppSettings,
        profile: ProxyProfile?,
        nodes: ComssNodesResponse?,
        aiProxyProfile: ProxyProfile?,
        rootAlreadyStopped: Boolean,
        onNeedVpnPermission: (Intent) -> Unit
    ) {
        if (!settings.comssAiEnabled && !settings.incyEnabled) {
            updateState(TunnelStatus.ERROR, null, "Включите Comss AI или INCY")
            return
        }

        val hasValidBuiltInProxy = settings.incyEnabled &&
            profile != null &&
            !ProfileParser.isPlaceholderProfile(profile)

        val hasAiChain = hasValidBuiltInProxy &&
            aiProxyProfile != null &&
            aiProxyProfile.id != profile!!.id &&
            !ProfileParser.isPlaceholderProfile(aiProxyProfile)

        if (!settings.comssAiEnabled && !hasValidBuiltInProxy) {
            updateState(TunnelStatus.ERROR, null, "Выберите профиль INCY")
            return
        }
        if (settings.incyEnabled && !hasValidBuiltInProxy) {
            appendLog("[WARN] Встроенный профиль INCY отсутствует или это заглушка (0.0.0.0:1) — режим Comss AI поверх внешнего INCY")
        }

        updateState(TunnelStatus.CONNECTING, null, "Подготовка конфигурации...")
        val targetMode = resolveTargetMode(settings.engineMode)
        val effectiveSettings = settings.copy(incyEnabled = hasValidBuiltInProxy)
        if (targetMode == EngineMode.VPN_SERVICE) {
            startVpnWithPermission(context, effectiveSettings, profile, nodes, aiProxyProfile, onNeedVpnPermission)
            return
        }
        val configJson = SingBoxConfigGenerator.generate(
            settings = effectiveSettings,
            profile = if (hasValidBuiltInProxy) profile else null,
            nodes = nodes,
            activeMode = targetMode,
            aiProxyProfile = if (hasAiChain) aiProxyProfile else null
        )
        _lastConfigJson.value = configJson

        val configFile = File(context.filesDir, "sing-box-config.json")
        withContext(Dispatchers.IO) { configFile.writeText(configJson) }
        appendLog("[Config] Сгенерирован конфиг для ${targetMode.label}" + if (hasAiChain) " + AI chain (${aiProxyProfile!!.name})" else "")

        val splitMode = !hasValidBuiltInProxy
        val excludedUids = listOfNotNull(findExternalIncyUid(context))
        if (excludedUids.isNotEmpty()) {
            appendLog("[APatch] Исключён UID официального INCY ($OFFICIAL_INCY_PACKAGE): ${excludedUids.joinToString(",")}")
        }
        val proxyIps = ComssRepository.resolveAllProxyIps(nodes)
        val res = RootTProxyManager.start(
            context = context,
            configFile = configFile,
            splitMode = splitMode,
            alreadyStopped = rootAlreadyStopped,
            proxyIps = proxyIps,
            excludedUids = excludedUids,
            blockQuicForAi = settings.blockQuicForAi,
            interceptProxyIps = !settings.routeComssViaProxy,
            onLog = ::appendLog
        )
        res.onSuccess {
            val msg = when {
                splitMode && settings.routeComssViaProxy ->
                    "Активно (APatch Split • DNS Comss, трафик через INCY)"
                splitMode ->
                    "Активно (APatch Split • Comss напрямую, остальное INCY)"
                hasAiChain ->
                    "Активно (TPROXY • Цепочка ИИ: ${aiProxyProfile!!.name.trim()})"
                else ->
                    "Активно (APatch Full TPROXY • VPN-слот свободен)"
            }
            updateState(TunnelStatus.CONNECTED, EngineMode.APATCH_TPROXY, msg)
        }.onFailure { err ->
            val msg = err.message ?: "Ошибка APatch TPROXY"
            appendLog("[TPROXY ERROR] $msg")
            if (settings.engineMode == EngineMode.AUTO) {
                appendLog("[AUTO] Пробую fallback на VpnService...")
                startVpnWithPermission(context, effectiveSettings, profile, nodes, aiProxyProfile, onNeedVpnPermission)
            } else {
                updateState(TunnelStatus.ERROR, null, msg)
            }
        }
    }

    private suspend fun startVpnWithPermission(
        context: Context,
        settings: AppSettings,
        profile: ProxyProfile?,
        nodes: ComssNodesResponse?,
        aiProxyProfile: ProxyProfile? = null,
        onNeedVpnPermission: (Intent) -> Unit
    ) {
        val vpnConfigJson = SingBoxConfigGenerator.generate(
            settings = settings,
            profile = profile,
            nodes = nodes,
            activeMode = EngineMode.VPN_SERVICE,
            aiProxyProfile = aiProxyProfile
        )
        _lastConfigJson.value = vpnConfigJson
        val configFile = File(context.filesDir, "sing-box-config.json")
        withContext(Dispatchers.IO) { configFile.writeText(vpnConfigJson) }

        val prepIntent = VpnService.prepare(context)
        if (prepIntent != null) {
            updateState(TunnelStatus.DISCONNECTED, null, "Требуется разрешение VPN")
            onNeedVpnPermission(prepIntent)
            return
        }

        launchVpnService(context, configFile)
    }

    fun launchVpnService(context: Context, configFile: File = File(context.filesDir, "sing-box-config.json")) {
        updateState(TunnelStatus.CONNECTING, EngineMode.VPN_SERVICE, "Запуск VPN")
        val intent = Intent(context, HybridVpnService::class.java).apply {
            action = HybridVpnService.ACTION_START
            putExtra(HybridVpnService.EXTRA_CONFIG_PATH, configFile.absolutePath)
        }
        try {
            context.startForegroundService(intent)
        } catch (e: RuntimeException) {
            updateState(TunnelStatus.ERROR, null, e.message ?: "Не удалось запустить VPN")
        }
    }

    suspend fun disconnect(context: Context) = operations.withLock {
        withContext(NonCancellable) { stopActive(context) }
    }

    private suspend fun stopActive(context: Context): Boolean {
        when (val mode = state.value.activeMode) {
            EngineMode.APATCH_TPROXY -> {
                updateState(TunnelStatus.CONNECTING, mode, "Остановка APatch")
                RootTProxyManager.stop(context, ::appendLog).onFailure {
                    val message = it.message ?: "Не удалось остановить APatch"
                    appendLog("[APatch] $message")
                    updateState(TunnelStatus.ERROR, mode, message)
                    return false
                }
            }
            EngineMode.VPN_SERVICE -> {
                updateState(TunnelStatus.CONNECTING, mode, "Остановка VPN")
                if (!HybridVpnService.stopAndAwait(context)) {
                    updateState(TunnelStatus.ERROR, mode, "VPN ещё не остановлен. Повторите попытку.")
                    return false
                }
            }
            else -> Unit
        }
        updateState(TunnelStatus.DISCONNECTED, null, "Отключено")
        return true
    }
}
