package com.comssincy.app.core

import android.content.Context
import android.content.Intent
import android.net.VpnService
import android.os.Build
import com.comssincy.app.data.ComssRepository
import com.comssincy.app.data.ProfileParser
import com.comssincy.app.model.AppSettings
import com.comssincy.app.model.ComssNodesResponse
import com.comssincy.app.model.ConnectionState
import com.comssincy.app.model.EngineMode
import com.comssincy.app.model.ProxyProfile
import com.comssincy.app.model.TunnelStatus
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object ConnectionController {
    private const val MAX_LOGS = 250
    private const val OFFICIAL_INCY_PACKAGE = "llc.itdev.incy"
    private val timeFmt = SimpleDateFormat("HH:mm:ss", Locale.getDefault())

    private val _state = MutableStateFlow(ConnectionState())
    val state: StateFlow<ConnectionState> = _state.asStateFlow()

    private val _logs = MutableStateFlow<List<String>>(emptyList())
    val logs: StateFlow<List<String>> = _logs.asStateFlow()

    private val _lastConfigJson = MutableStateFlow("")
    val lastConfigJson: StateFlow<String> = _lastConfigJson.asStateFlow()

    private val _rootAvailable = MutableStateFlow<Boolean?>(null)
    val rootAvailable: StateFlow<Boolean?> = _rootAvailable.asStateFlow()

    suspend fun checkRoot(): Boolean {
        val ok = RootTProxyManager.isRootAvailable()
        _rootAvailable.value = ok
        appendLog(if (ok) "[Root] APatch / su доступен (uid=0)" else "[Root] Root недоступен, будет использован VpnService")
        return ok
    }

    fun updateState(status: TunnelStatus, mode: EngineMode?, message: String) {
        _state.value = ConnectionState(status = status, activeMode = mode, message = message)
    }

    fun appendLog(line: String) {
        val stamped = "${timeFmt.format(Date())} $line"
        synchronized(this) {
            val current = _logs.value
            _logs.value = (current + stamped).takeLast(MAX_LOGS)
        }
    }

    fun clearLogs() {
        _logs.value = emptyList()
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

        if (settings.incyEnabled && !hasValidBuiltInProxy) {
            appendLog("[WARN] Встроенный профиль INCY отсутствует или это заглушка (0.0.0.0:1) — режим Comss AI поверх внешнего INCY")
        }

        updateState(TunnelStatus.CONNECTING, null, "Подготовка конфигурации...")
        val targetMode = resolveTargetMode(settings.engineMode)
        val effectiveSettings = settings.copy(incyEnabled = hasValidBuiltInProxy)
        val configJson = SingBoxConfigGenerator.generate(
            settings = effectiveSettings,
            profile = if (hasValidBuiltInProxy) profile else null,
            nodes = nodes,
            activeMode = targetMode,
            aiProxyProfile = if (hasAiChain) aiProxyProfile else null
        )
        _lastConfigJson.value = configJson

        val configFile = File(context.filesDir, "sing-box-config.json")
        configFile.writeText(configJson)
        appendLog("[Config] Сгенерирован конфиг для ${targetMode.label}" + if (hasAiChain) " + AI chain (${aiProxyProfile!!.name})" else "")

        if (targetMode == EngineMode.APATCH_TPROXY) {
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
        } else {
            startVpnWithPermission(context, effectiveSettings, profile, nodes, aiProxyProfile, onNeedVpnPermission)
        }
    }

    fun startVpnWithPermission(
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
        configFile.writeText(vpnConfigJson)

        val prepIntent = VpnService.prepare(context)
        if (prepIntent != null) {
            updateState(TunnelStatus.DISCONNECTED, null, "Требуется разрешение VPN")
            onNeedVpnPermission(prepIntent)
            return
        }

        launchVpnService(context, configFile)
    }

    fun launchVpnService(context: Context, configFile: File = File(context.filesDir, "sing-box-config.json")) {
        val intent = Intent(context, HybridVpnService::class.java).apply {
            action = HybridVpnService.ACTION_START
            putExtra(HybridVpnService.EXTRA_CONFIG_PATH, configFile.absolutePath)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.startForegroundService(intent)
        } else {
            context.startService(intent)
        }
    }

    suspend fun disconnect(context: Context) {
        val active = _state.value.activeMode
        if (active == EngineMode.APATCH_TPROXY || active == null) {
            RootTProxyManager.stop(::appendLog)
        }
        if (active == EngineMode.VPN_SERVICE || active == null) {
            val stopIntent = Intent(context, HybridVpnService::class.java).apply {
                action = HybridVpnService.ACTION_STOP
            }
            runCatching { context.startService(stopIntent) }
        }
        updateState(TunnelStatus.DISCONNECTED, null, "Отключено")
    }
}
