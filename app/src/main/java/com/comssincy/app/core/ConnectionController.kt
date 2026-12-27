package com.comssincy.app.core

import android.content.Context
import android.content.Intent
import android.net.VpnService
import com.comssincy.app.data.ProfileParser
import com.comssincy.app.data.RoutingRepository
import com.comssincy.app.model.AppSettings
import com.comssincy.app.model.BridgeMode
import com.comssincy.app.model.ConnectionState
import com.comssincy.app.model.EngineMode
import com.comssincy.app.model.ProxyProfile
import com.comssincy.app.model.TunnelStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale

object ConnectionController {
    private val operations = Mutex()
    private const val MAX_LOGS = 250
    private val timeFmt = DateTimeFormatter.ofPattern("HH:mm:ss", Locale.ROOT)

    @Volatile
    private var appContext: Context? = null

    @Volatile
    private var pendingExcludedPackages: List<String> = emptyList()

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
        appContext = context.applicationContext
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
        appContext = context.applicationContext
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
        val prev = _state.value
        val since = when (status) {
            TunnelStatus.CONNECTED -> prev.connectedSinceEpochMs ?: System.currentTimeMillis()
            TunnelStatus.CONNECTING -> prev.connectedSinceEpochMs
            TunnelStatus.DISCONNECTED, TunnelStatus.ERROR -> null
        }
        _state.value = ConnectionState(
            status = status,
            activeMode = mode,
            message = message,
            connectedSinceEpochMs = since
        )
        DualHopTileService.requestUpdate(appContext)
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
        aiProxyProfile: ProxyProfile? = null,
        onNeedVpnPermission: (Intent) -> Unit
    ) = operations.withLock {
        appContext = context.applicationContext
        // Finish a root transaction even if the activity is recreated.
        withContext(NonCancellable) {
            try {
                val previousMode = state.value.activeMode
                if (previousMode != null && !stopActive(context)) return@withContext
                connectInternal(
                    context = context,
                    settings = settings,
                    profile = profile,
                    aiProxyProfile = aiProxyProfile,
                    rootAlreadyStopped = previousMode == EngineMode.APATCH_TPROXY,
                    onNeedVpnPermission = onNeedVpnPermission
                )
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
        aiProxyProfile: ProxyProfile?,
        rootAlreadyStopped: Boolean,
        onNeedVpnPermission: (Intent) -> Unit
    ) {
        if (profile == null || ProfileParser.isPlaceholderProfile(profile)) {
            updateState(TunnelStatus.ERROR, null, "Выберите основной профиль")
            return
        }

        val hasBridge = aiProxyProfile != null &&
            aiProxyProfile.id != profile.id &&
            !ProfileParser.isPlaceholderProfile(aiProxyProfile)
        val activeBridge = if (hasBridge) aiProxyProfile else null

        updateState(TunnelStatus.CONNECTING, null, "Подготовка конфигурации...")
        val targetMode = resolveTargetMode(settings.engineMode)
        val excludedPackages = withContext(Dispatchers.IO) {
            RoutingRepository.resolveExcludedPackages(context, settings)
        }

        if (targetMode == EngineMode.VPN_SERVICE) {
            startVpnWithPermission(context, settings, profile, activeBridge, excludedPackages, onNeedVpnPermission)
            return
        }

        val configJson = SingBoxConfigGenerator.generate(
            settings = settings,
            profile = profile,
            activeMode = EngineMode.APATCH_TPROXY,
            aiProxyProfile = activeBridge
        )
        _lastConfigJson.value = configJson

        val configFile = File(context.filesDir, "sing-box-config.json")
        withContext(Dispatchers.IO) { configFile.writeText(configJson) }
        val bridgeLabel = when {
            activeBridge != null && settings.bridgeMode == BridgeMode.ALL_TRAFFIC -> " (каскад → ${activeBridge.name.trim()})"
            activeBridge != null -> " (мост → ${activeBridge.name.trim()})"
            else -> ""
        }
        appendLog("[Config] ${targetMode.label}$bridgeLabel")

        val excludedUids = withContext(Dispatchers.IO) {
            RoutingRepository.resolveExcludedUids(context, excludedPackages)
        }
        if (excludedUids.isNotEmpty()) {
            appendLog("[APatch] В обход туннеля: ${excludedUids.size} прил.")
        }

        val res = RootTProxyManager.start(
            context = context,
            configFile = configFile,
            alreadyStopped = rootAlreadyStopped,
            excludedUids = excludedUids,
            onLog = ::appendLog
        )
        res.onSuccess {
            val msg = when {
                activeBridge != null && settings.bridgeMode == BridgeMode.ALL_TRAFFIC ->
                    "APatch · Каскад → ${activeBridge.name.trim()}"
                activeBridge != null ->
                    "APatch · Мост → ${activeBridge.name.trim()}"
                else ->
                    "APatch · TPROXY"
            }
            updateState(TunnelStatus.CONNECTED, EngineMode.APATCH_TPROXY, msg)
        }.onFailure { err ->
            val msg = err.message ?: "Ошибка APatch TPROXY"
            appendLog("[TPROXY ERROR] $msg")
            if (settings.engineMode == EngineMode.AUTO) {
                appendLog("[AUTO] Пробую fallback на VpnService...")
                startVpnWithPermission(context, settings, profile, activeBridge, excludedPackages, onNeedVpnPermission)
            } else {
                updateState(TunnelStatus.ERROR, null, msg)
            }
        }
    }

    private suspend fun startVpnWithPermission(
        context: Context,
        settings: AppSettings,
        profile: ProxyProfile,
        aiProxyProfile: ProxyProfile?,
        excludedPackages: Set<String>,
        onNeedVpnPermission: (Intent) -> Unit
    ) {
        val vpnConfigJson = SingBoxConfigGenerator.generate(
            settings = settings,
            profile = profile,
            activeMode = EngineMode.VPN_SERVICE,
            aiProxyProfile = aiProxyProfile
        )
        _lastConfigJson.value = vpnConfigJson
        val configFile = File(context.filesDir, "sing-box-config.json")
        withContext(Dispatchers.IO) { configFile.writeText(vpnConfigJson) }
        pendingExcludedPackages = excludedPackages.toList()

        val prepIntent = VpnService.prepare(context)
        if (prepIntent != null) {
            updateState(TunnelStatus.DISCONNECTED, null, "Требуется разрешение VPN")
            onNeedVpnPermission(prepIntent)
            return
        }

        launchVpnService(context, configFile)
    }

    fun launchVpnService(context: Context, configFile: File = File(context.filesDir, "sing-box-config.json")) {
        appContext = context.applicationContext
        updateState(TunnelStatus.CONNECTING, EngineMode.VPN_SERVICE, "Запуск VPN")
        val intent = Intent(context, HybridVpnService::class.java).apply {
            action = HybridVpnService.ACTION_START
            putExtra(HybridVpnService.EXTRA_CONFIG_PATH, configFile.absolutePath)
            putStringArrayListExtra(
                HybridVpnService.EXTRA_EXCLUDED_PACKAGES,
                ArrayList(pendingExcludedPackages)
            )
        }
        try {
            context.startForegroundService(intent)
        } catch (e: RuntimeException) {
            updateState(TunnelStatus.ERROR, null, e.message ?: "Не удалось запустить VPN")
        }
    }

    suspend fun disconnect(context: Context) = operations.withLock {
        appContext = context.applicationContext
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
