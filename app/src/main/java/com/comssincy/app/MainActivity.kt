package com.comssincy.app

import android.Manifest
import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import com.comssincy.app.core.ConnectionController
import com.comssincy.app.core.ProfilePinger
import com.comssincy.app.data.ComssRepository
import com.comssincy.app.data.ProfileParser
import com.comssincy.app.data.SettingsStore
import com.comssincy.app.model.AppSettings
import com.comssincy.app.model.ComssNodesResponse
import com.comssincy.app.model.DeviceHwidInfo
import com.comssincy.app.model.DiagnosticsResult
import com.comssincy.app.model.ProxyProfile
import com.comssincy.app.model.TunnelStatus
import com.comssincy.app.ui.ComssIncyApp
import com.comssincy.app.ui.ComssIncyTheme
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private val vpnPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            ConnectionController.appendLog("[VpnService] Разрешение VPN получено")
            ConnectionController.launchVpnService(this)
        } else {
            ConnectionController.appendLog("[VpnService] Пользователь отклонил разрешение VPN")
            ConnectionController.updateState(TunnelStatus.DISCONNECTED, null, "Разрешение VPN отклонено")
        }
    }

    private val notifPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }

        val store = SettingsStore(this)
        val androidId = Settings.Secure.getString(contentResolver, Settings.Secure.ANDROID_ID).orEmpty()
        val deviceHwid = DeviceHwidInfo(
            hwid = androidId,
            os = "Android",
            osVersion = Build.VERSION.RELEASE.orEmpty(),
            model = Build.MODEL.orEmpty()
        )

        // Purge any stale placeholder 0.0.0.0:1 profiles left by restricted subscriptions
        val loadedProfiles = store.loadProfiles()
        val cleanProfiles = loadedProfiles.filterNot(ProfileParser::isPlaceholderProfile)
        var initialSettings = store.loadSettings()
        if (cleanProfiles.size != loadedProfiles.size) {
            store.saveProfiles(cleanProfiles)
            ConnectionController.appendLog(
                "[Migration] Удалены профили-заглушки (0.0.0.0:1): ${loadedProfiles.size - cleanProfiles.size}"
            )
        }
        val selectedValid = cleanProfiles.any { it.id == initialSettings.selectedProfileId }
        if (!selectedValid) {
            initialSettings = initialSettings.copy(
                selectedProfileId = cleanProfiles.firstOrNull()?.id,
                incyEnabled = if (cleanProfiles.isEmpty()) false else initialSettings.incyEnabled
            )
            store.saveSettings(initialSettings)
        }

        setContent {
            ComssIncyTheme {
                val scope = rememberCoroutineScope()
                val connectionState by ConnectionController.state.collectAsState()
                val logs by ConnectionController.logs.collectAsState()
                val lastConfigJson by ConnectionController.lastConfigJson.collectAsState()
                val rootAvailable by ConnectionController.rootAvailable.collectAsState()

                var settings by remember { mutableStateOf(initialSettings) }
                var profiles by remember { mutableStateOf(cleanProfiles) }
                var nodes by remember { mutableStateOf<ComssNodesResponse?>(store.loadCachedNodes()) }
                var nodesLoading by remember { mutableStateOf(false) }
                var nodesError by remember { mutableStateOf<String?>(null) }
                var diagnostics by remember { mutableStateOf<DiagnosticsResult?>(null) }
                var checking by remember { mutableStateOf(false) }
                var pingMap by remember { mutableStateOf<Map<String, Int?>>(emptyMap()) }
                var pingingAll by remember { mutableStateOf(false) }
                var importing by remember { mutableStateOf(false) }
                var importStatus by remember { mutableStateOf<String?>(null) }

                fun reconnectIfActive(
                    nextSettings: AppSettings = settings,
                    nextProfiles: List<ProxyProfile> = profiles
                ) {
                    if (connectionState.status == TunnelStatus.CONNECTED) {
                        scope.launch {
                            ConnectionController.appendLog("[Auto] Переподключение с новыми настройками/профилем...")
                            val activeProfile = nextProfiles.firstOrNull { it.id == nextSettings.selectedProfileId }
                            val aiProxyProfile = nextProfiles.firstOrNull { it.id == nextSettings.aiProxyProfileId }
                            ConnectionController.connect(
                                context = this@MainActivity,
                                settings = nextSettings,
                                profile = activeProfile,
                                nodes = nodes,
                                aiProxyProfile = aiProxyProfile,
                                onNeedVpnPermission = { intent -> vpnPermissionLauncher.launch(intent) }
                            )
                        }
                    }
                }

                fun updateSettings(next: AppSettings, reconnect: Boolean = true) {
                    val shouldReconnect = reconnect && (
                        next.comssAiEnabled != settings.comssAiEnabled ||
                            next.incyEnabled != settings.incyEnabled ||
                            next.routeComssViaProxy != settings.routeComssViaProxy ||
                            next.blockQuicForAi != settings.blockQuicForAi ||
                            next.engineMode != settings.engineMode ||
                            next.selectedProfileId != settings.selectedProfileId ||
                            next.aiProxyProfileId != settings.aiProxyProfileId
                        )
                    settings = next
                    store.saveSettings(next)
                    if (shouldReconnect) reconnectIfActive(nextSettings = next)
                }

                fun refreshNodes() {
                    scope.launch {
                        nodesLoading = true
                        nodesError = null
                        val res = ComssRepository.fetchNodes()
                        res.onSuccess { fetched ->
                            nodes = fetched
                            store.saveCachedNodes(fetched)
                            ConnectionController.appendLog(
                                "[Comss] Узлы обновлены: DNS=${fetched.dns.joinToString(",")}, доменов=${fetched.nrpt.size + fetched.nrpt2.size}"
                            )
                        }.onFailure { err ->
                            nodesError = err.message
                            ConnectionController.appendLog("[Comss ERROR] ${err.message}")
                        }
                        nodesLoading = false
                    }
                }

                // Initial checks on launch
                remember {
                    scope.launch { ConnectionController.checkRoot() }
                    refreshNodes()
                    true
                }

                ComssIncyApp(
                    connectionState = connectionState,
                    settings = settings,
                    profiles = profiles,
                    nodes = nodes,
                    nodesLoading = nodesLoading,
                    nodesError = nodesError,
                    diagnostics = diagnostics,
                    checking = checking,
                    pingMap = pingMap,
                    pingingAll = pingingAll,
                    rootAvailable = rootAvailable,
                    logs = logs,
                    lastConfigJson = lastConfigJson,
                    importStatus = importStatus,
                    importing = importing,
                    deviceHwid = deviceHwid.hwid,
                    onCopyHwid = {
                        val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        cm.setPrimaryClip(ClipData.newPlainText("HWID", deviceHwid.hwid))
                        Toast.makeText(this@MainActivity, "HWID скопирован", Toast.LENGTH_SHORT).show()
                    },
                    onToggleConnection = {
                        scope.launch {
                            if (connectionState.status == TunnelStatus.CONNECTED ||
                                connectionState.status == TunnelStatus.CONNECTING
                            ) {
                                ConnectionController.disconnect(this@MainActivity)
                            } else {
                                val activeProfile = profiles.firstOrNull { it.id == settings.selectedProfileId }
                                val aiProxyProfile = profiles.firstOrNull { it.id == settings.aiProxyProfileId }
                                ConnectionController.connect(
                                    context = this@MainActivity,
                                    settings = settings,
                                    profile = activeProfile,
                                    nodes = nodes,
                                    aiProxyProfile = aiProxyProfile,
                                    onNeedVpnPermission = { intent -> vpnPermissionLauncher.launch(intent) }
                                )
                            }
                        }
                    },
                    onUpdateSettings = ::updateSettings,
                    onRefreshNodes = ::refreshNodes,
                    onCheckComss = {
                        scope.launch {
                            checking = true
                            diagnostics = null
                            val connected = connectionState.status == TunnelStatus.CONNECTED
                            val result = ComssRepository.runFullDiagnostics(useLocalProxy = connected)
                            diagnostics = result
                            ConnectionController.appendLog(
                                "[Diag] ping=${result.pingMs ?: "?"}ms • Google GL=${result.googleGl ?: "?"} • " +
                                    "Gemini=${if (result.geminiOk) "OK" else "BLOCKED"} • ChatGPT=${result.chatGptSummary ?: "?"}"
                            )
                            checking = false
                        }
                    },
                    onPingAllProfiles = { list ->
                        if (!pingingAll && list.isNotEmpty()) {
                            scope.launch {
                                pingingAll = true
                                pingMap = emptyMap()
                                ProfilePinger.pingAll(list) { partial ->
                                    pingMap = partial
                                }
                                pingingAll = false
                            }
                        }
                    },
                    onSetAiProxyProfile = { id ->
                        val nextId = if (settings.aiProxyProfileId == id) null else id
                        updateSettings(settings.copy(aiProxyProfileId = nextId))
                    },
                    onImportInput = { raw ->
                        scope.launch {
                            importing = true
                            importStatus = null
                            val hwid = if (settings.sendHwid) deviceHwid else null
                            ProfileParser.importInput(raw, hwid).onSuccess { added ->
                                val nextList = profiles + added
                                profiles = nextList
                                store.saveProfiles(nextList)
                                val nextSettings = if (settings.selectedProfileId == null) {
                                    settings.copy(
                                        selectedProfileId = added.first().id,
                                        incyEnabled = true
                                    )
                                } else {
                                    settings
                                }
                                if (nextSettings != settings) {
                                    settings = nextSettings
                                    store.saveSettings(nextSettings)
                                }
                                importStatus = "Добавлено профилей: ${added.size}"
                                ConnectionController.appendLog("[INCY] Импортировано профилей: ${added.size}")
                                reconnectIfActive(nextSettings = nextSettings, nextProfiles = nextList)
                            }.onFailure { err ->
                                importStatus = "Ошибка: ${err.message}"
                                ConnectionController.appendLog("[INCY ERROR] ${err.message}")
                            }
                            importing = false
                        }
                    },
                    onReadClipboard = {
                        val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        cm.primaryClip?.getItemAt(0)?.coerceToText(this@MainActivity)?.toString().orEmpty()
                    },
                    onSelectProfile = { id ->
                        updateSettings(settings.copy(selectedProfileId = id, incyEnabled = true))
                    },
                    onDeleteProfile = { id ->
                        val nextList = profiles.filterNot { it.id == id }
                        profiles = nextList
                        store.saveProfiles(nextList)
                        val nextSelected = if (settings.selectedProfileId == id) nextList.firstOrNull()?.id else settings.selectedProfileId
                        val nextAi = if (settings.aiProxyProfileId == id) null else settings.aiProxyProfileId
                        val nextIncy = if (nextList.isEmpty()) false else settings.incyEnabled
                        if (nextSelected != settings.selectedProfileId || nextAi != settings.aiProxyProfileId || nextIncy != settings.incyEnabled) {
                            updateSettings(
                                settings.copy(
                                    selectedProfileId = nextSelected,
                                    aiProxyProfileId = nextAi,
                                    incyEnabled = nextIncy
                                )
                            )
                        }
                    },
                    onClearProfiles = {
                        profiles = emptyList()
                        store.saveProfiles(emptyList())
                        pingMap = emptyMap()
                        updateSettings(settings.copy(selectedProfileId = null, aiProxyProfileId = null, incyEnabled = false))
                    },
                    onClearLogs = { ConnectionController.clearLogs() }
                )
            }
        }
    }
}
