package com.comssincy.app

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import com.comssincy.app.core.ConnectionController
import com.comssincy.app.core.ProfilePinger
import com.comssincy.app.core.SingBoxConfigGenerator
import com.comssincy.app.data.ProfileParser
import com.comssincy.app.data.RoutingRepository
import com.comssincy.app.data.SettingsStore
import com.comssincy.app.model.AppSettings
import com.comssincy.app.model.DeviceHwidInfo
import com.comssincy.app.model.DiagnosticsResult
import com.comssincy.app.model.EngineMode
import com.comssincy.app.model.InstalledAppInfo
import com.comssincy.app.model.ProxyProfile
import com.comssincy.app.model.SavedSubscription
import com.comssincy.app.model.TunnelStatus
import com.comssincy.app.ui.ComssIncyApp
import com.comssincy.app.ui.ComssIncyTheme
import com.comssincy.app.ui.isDarkThemeActive
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {
    companion object {
        const val EXTRA_REQUEST_CONNECT = "request_connect"
    }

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

    private var pendingTileConnect by mutableStateOf(false)

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.getBooleanExtra(EXTRA_REQUEST_CONNECT, false)) {
            pendingTileConnect = true
            intent.removeExtra(EXTRA_REQUEST_CONNECT)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        if (intent?.getBooleanExtra(EXTRA_REQUEST_CONNECT, false) == true) {
            pendingTileConnect = true
            intent.removeExtra(EXTRA_REQUEST_CONNECT)
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }

        val store = SettingsStore(this)
        // Some subscriptions bind to ANDROID_ID. Read it only on an explicit
        // copy request or when the user enables subscription identification.
        @SuppressLint("HardwareIds")
        val deviceHwid by lazy {
            DeviceHwidInfo(
                hwid = Settings.Secure.getString(contentResolver, Settings.Secure.ANDROID_ID).orEmpty(),
                osVersion = Build.VERSION.RELEASE.orEmpty(),
                model = Build.MODEL.orEmpty()
            )
        }

        val loaded = store.loadProfiles()
        val cleanProfiles = loaded.profiles
        var initialSettings = store.loadSettings()
        if (loaded.damaged) {
            Toast.makeText(this, "Не все профили прочитаны. Исходные данные сохранены.", Toast.LENGTH_LONG).show()
        }
        if (cleanProfiles.none { it.id == initialSettings.selectedProfileId }) {
            initialSettings = initialSettings.copy(selectedProfileId = cleanProfiles.firstOrNull()?.id)
            if (!loaded.damaged) store.saveSettings(initialSettings)
        }
        if (initialSettings.aiProxyProfileId != null &&
            (initialSettings.aiProxyProfileId == initialSettings.selectedProfileId ||
                cleanProfiles.none { it.id == initialSettings.aiProxyProfileId })
        ) {
            initialSettings = initialSettings.copy(aiProxyProfileId = null)
            if (!loaded.damaged) store.saveSettings(initialSettings)
        }
        val initialSubscriptions = store.loadSubscriptions()

        setContent {
            val scope = rememberCoroutineScope()
            val snackbarHostState = remember { SnackbarHostState() }
            val connectionState by ConnectionController.state.collectAsState()
            val lastConfigJson by ConnectionController.lastConfigJson.collectAsState()
            val rootAvailable by ConnectionController.rootAvailable.collectAsState()

            var settings by remember { mutableStateOf(initialSettings) }
            var profiles by remember { mutableStateOf(cleanProfiles) }
            var subscriptions by remember { mutableStateOf(initialSubscriptions) }
            var installedApps by remember { mutableStateOf<List<InstalledAppInfo>?>(null) }
            var appsLoading by remember { mutableStateOf(false) }
            var diagnostics by remember { mutableStateOf<DiagnosticsResult?>(null) }
            var checking by remember { mutableStateOf(false) }
            var pingMap by remember { mutableStateOf<Map<String, Int?>>(emptyMap()) }
            var pingingAll by remember { mutableStateOf(false) }
            var pingProgress by remember { mutableStateOf<Pair<Int, Int>?>(null) }
            var pingJob by remember { mutableStateOf<Job?>(null) }
            var pingViaTunnel by remember { mutableStateOf(false) }
            var importing by remember { mutableStateOf(false) }
            var refreshingSubUrl by remember { mutableStateOf<String?>(null) }
            var importStatus by remember {
                mutableStateOf(
                    if (loaded.damaged) "Часть данных повреждена. При изменении списка оригинал останется в резервной копии."
                    else null
                )
            }

            val darkActive = isDarkThemeActive(settings.themeMode)
            DisposableEffect(darkActive) {
                enableEdgeToEdge(
                    statusBarStyle = if (darkActive) {
                        SystemBarStyle.dark(Color.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                    },
                    navigationBarStyle = if (darkActive) {
                        SystemBarStyle.dark(Color.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                    }
                )
                onDispose {}
            }

            LaunchedEffect(connectionState.status) {
                if (connectionState.status != TunnelStatus.CONNECTED) {
                    pingViaTunnel = false
                }
            }

            fun showMessage(msg: String) {
                scope.launch {
                    snackbarHostState.currentSnackbarData?.dismiss()
                    snackbarHostState.showSnackbar(msg, duration = SnackbarDuration.Short)
                }
            }

            fun copyText(label: String, text: String, feedback: String) {
                val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                cm.setPrimaryClip(ClipData.newPlainText(label, text))
                showMessage(feedback)
            }

            fun ensureInstalledAppsLoaded() {
                if (installedApps != null || appsLoading) return
                scope.launch {
                    appsLoading = true
                    installedApps = withContext(Dispatchers.IO) {
                        RoutingRepository.loadInstalledApps(this@MainActivity)
                    }
                    appsLoading = false
                }
            }

            fun reconnectIfActive(
                nextSettings: AppSettings = settings,
                nextProfiles: List<ProxyProfile> = profiles
            ) {
                if (connectionState.status == TunnelStatus.CONNECTED) {
                    scope.launch {
                        val activeProfile = nextProfiles.firstOrNull { it.id == nextSettings.selectedProfileId }
                        if (activeProfile == null) {
                            ConnectionController.disconnect(this@MainActivity)
                            return@launch
                        }
                        ConnectionController.appendLog("[Auto] Переподключение с новыми настройками...")
                        val bridgeProfile = nextProfiles.firstOrNull { it.id == nextSettings.aiProxyProfileId }
                        ConnectionController.connect(
                            context = this@MainActivity,
                            settings = nextSettings,
                            profile = activeProfile,
                            aiProxyProfile = bridgeProfile,
                            onNeedVpnPermission = { intent -> vpnPermissionLauncher.launch(intent) }
                        )
                    }
                }
            }

            fun updateSettings(next: AppSettings, reconnect: Boolean = true) {
                val shouldReconnect = reconnect && (
                    next.customAiDomains != settings.customAiDomains ||
                        next.verboseLogs != settings.verboseLogs ||
                        next.bridgeMode != settings.bridgeMode ||
                        next.bridgePresets != settings.bridgePresets ||
                        next.blockQuicForAi != settings.blockQuicForAi ||
                        next.bypassRuApps != settings.bypassRuApps ||
                        next.bypassRuDomains != settings.bypassRuDomains ||
                        next.excludedAppPackages != settings.excludedAppPackages ||
                        next.engineMode != settings.engineMode ||
                        next.selectedProfileId != settings.selectedProfileId ||
                        next.aiProxyProfileId != settings.aiProxyProfileId
                    )
                settings = next
                store.saveSettings(next)
                if (next.bypassRuApps && installedApps == null) ensureInstalledAppsLoaded()
                if (shouldReconnect) reconnectIfActive(nextSettings = next)
            }

            fun applySubscriptionImport(
                rawUrl: String?,
                added: List<ProxyProfile>,
                subscription: SavedSubscription?,
                label: String
            ) {
                val prevCount = profiles.size
                val nextList = ProfileParser.mergeProfiles(profiles, added, rawUrl)
                profiles = nextList
                store.saveProfiles(nextList)

                if (subscription != null) {
                    val nextSubs = (subscriptions.filterNot { it.url == subscription.url } + subscription)
                        .sortedBy { it.name.lowercase() }
                    subscriptions = nextSubs
                    store.saveSubscriptions(nextSubs)
                }

                val nextSelected = settings.selectedProfileId?.takeIf { id -> nextList.any { it.id == id } }
                    ?: nextList.firstOrNull()?.id
                val nextBridge = settings.aiProxyProfileId?.takeIf { id ->
                    id != nextSelected && nextList.any { it.id == id }
                }
                if (nextSelected != settings.selectedProfileId || nextBridge != settings.aiProxyProfileId) {
                    updateSettings(settings.copy(selectedProfileId = nextSelected, aiProxyProfileId = nextBridge))
                }

                val delta = nextList.size - prevCount
                importStatus = if (rawUrl != null) {
                    "$label: ${added.size} узл. (всего в списке: ${nextList.size})"
                } else if (delta > 0) {
                    "Добавлено профилей: $delta"
                } else {
                    "Все профили уже есть в списке"
                }
                ConnectionController.appendLog("[Профили] $importStatus")
            }

            LaunchedEffect(Unit) {
                if (settings.engineMode != EngineMode.VPN_SERVICE && rootAvailable == null) {
                    launch { ConnectionController.initializeRoot(this@MainActivity) }
                }
                if (settings.bypassRuApps) ensureInstalledAppsLoaded()
            }

            LaunchedEffect(pendingTileConnect) {
                if (pendingTileConnect) {
                    pendingTileConnect = false
                    val activeProfile = profiles.firstOrNull { it.id == settings.selectedProfileId }
                    val bridgeProfile = profiles.firstOrNull { it.id == settings.aiProxyProfileId }
                    if (activeProfile != null) {
                        ConnectionController.connect(
                            context = this@MainActivity,
                            settings = settings,
                            profile = activeProfile,
                            aiProxyProfile = bridgeProfile,
                            onNeedVpnPermission = { intent -> vpnPermissionLauncher.launch(intent) }
                        )
                    }
                }
            }

            ComssIncyTheme(
                themeMode = settings.themeMode,
                dynamicColor = settings.dynamicColor
            ) {
                ComssIncyApp(
                    snackbarHostState = snackbarHostState,
                    connectionState = connectionState,
                    settings = settings,
                    profiles = profiles,
                    subscriptions = subscriptions,
                    installedApps = installedApps,
                    appsLoading = appsLoading,
                    diagnostics = diagnostics,
                    checking = checking,
                    pingMap = pingMap,
                    pingingAll = pingingAll,
                    pingProgress = pingProgress,
                    pingViaTunnel = pingViaTunnel,
                    refreshingSubUrl = refreshingSubUrl,
                    rootAvailable = rootAvailable,
                    lastConfigJson = lastConfigJson,
                    importStatus = importStatus,
                    importing = importing,
                    deviceHwid = { deviceHwid.hwid },
                    onLoadInstalledApps = ::ensureInstalledAppsLoaded,
                    onCopyHwid = { copyText("HWID", deviceHwid.hwid, "HWID скопирован") },
                    onCopyProfileUri = { profile ->
                        if (profile.rawUri.isNotBlank()) {
                            copyText(profile.name, profile.rawUri, "Ссылка «${profile.name}» скопирована")
                        } else {
                            showMessage("Для JSON-профиля URI не сохранён")
                        }
                    },
                    onCopyLogs = { logsText ->
                        copyText("DualHop Logs", logsText, "Журнал скопирован")
                    },
                    onToggleConnection = {
                        scope.launch {
                            if (connectionState.activeMode != null ||
                                connectionState.status == TunnelStatus.CONNECTING
                            ) {
                                ConnectionController.disconnect(this@MainActivity)
                            } else {
                                val activeProfile = profiles.firstOrNull { it.id == settings.selectedProfileId }
                                val bridgeProfile = profiles.firstOrNull { it.id == settings.aiProxyProfileId }
                                ConnectionController.connect(
                                    context = this@MainActivity,
                                    settings = settings,
                                    profile = activeProfile,
                                    aiProxyProfile = bridgeProfile,
                                    onNeedVpnPermission = { intent -> vpnPermissionLauncher.launch(intent) }
                                )
                            }
                        }
                    },
                    onUpdateSettings = ::updateSettings,
                    onRunDiagnostics = {
                        scope.launch {
                            checking = true
                            diagnostics = null
                            val connected = connectionState.status == TunnelStatus.CONNECTED
                            val result = RoutingRepository.runFullDiagnostics(useLocalProxy = connected)
                            diagnostics = result
                            ConnectionController.appendLog(
                                "[Diag] ping=${result.pingMs ?: "?"}ms • Google GL=${result.googleGl ?: "?"} • " +
                                    "Gemini=${if (result.geminiOk) "OK" else "BLOCKED"} • ChatGPT=${result.chatGptSummary ?: "?"}"
                            )
                            checking = false
                        }
                    },
                    onTogglePingViaTunnel = { pingViaTunnel = it },
                    onPingAllProfiles = { list ->
                        if (!pingingAll && list.isNotEmpty()) {
                            pingJob?.cancel()
                            pingJob = scope.launch {
                                pingingAll = true
                                pingMap = emptyMap()
                                pingProgress = 0 to list.size
                                try {
                                    val socksPort = if (pingViaTunnel && connectionState.status == TunnelStatus.CONNECTED) {
                                        SingBoxConfigGenerator.MIXED_PORT
                                    } else null
                                    ProfilePinger.pingAll(list, socksProxyPort = socksPort) { snapshot ->
                                        pingMap = snapshot
                                        pingProgress = snapshot.size to list.size
                                    }
                                } catch (_: CancellationException) {
                                    showMessage("Пинг остановлен")
                                } finally {
                                    pingingAll = false
                                    pingProgress = null
                                }
                            }
                        }
                    },
                    onCancelPing = { pingJob?.cancel() },
                    onSetBridgeProfile = { id ->
                        val nextId = if (settings.aiProxyProfileId == id) null else id
                        updateSettings(settings.copy(aiProxyProfileId = nextId))
                    },
                    onClearBridgeProfile = {
                        if (settings.aiProxyProfileId != null) {
                            updateSettings(settings.copy(aiProxyProfileId = null))
                        }
                    },
                    onSwapHops = {
                        val hop1 = settings.selectedProfileId
                        val hop2 = settings.aiProxyProfileId
                        if (hop1 != null && hop2 != null && hop1 != hop2) {
                            updateSettings(settings.copy(selectedProfileId = hop2, aiProxyProfileId = hop1))
                            showMessage("Hop 1 и Hop 2 поменяны местами")
                        }
                    },
                    onImportInput = { raw, onDone ->
                        scope.launch {
                            importing = true
                            importStatus = null
                            val trimmed = raw.trim()
                            val hwid = if (settings.sendHwid && trimmed.startsWith("https://")) deviceHwid else null
                            var ok = false
                            ProfileParser.importDetailed(trimmed, hwid).onSuccess { res ->
                                applySubscriptionImport(
                                    rawUrl = res.subscription?.url,
                                    added = res.profiles,
                                    subscription = res.subscription,
                                    label = "Импортировано"
                                )
                                if (res.skippedTransports > 0) {
                                    showMessage("Пропущено профилей с неподдерживаемым транспортом: ${res.skippedTransports}")
                                }
                                ok = true
                            }.onFailure { err ->
                                importStatus = "Ошибка: ${err.message}"
                                ConnectionController.appendLog("[Импорт ERROR] ${err.message}")
                            }
                            importing = false
                            onDone(ok)
                        }
                    },
                    onRefreshSubscription = { url ->
                        if (refreshingSubUrl == null) {
                            scope.launch {
                                refreshingSubUrl = url
                                importStatus = null
                                val hwid = if (settings.sendHwid && url.startsWith("https://")) deviceHwid else null
                                ProfileParser.importDetailed(url, hwid).onSuccess { res ->
                                    applySubscriptionImport(
                                        rawUrl = res.subscription?.url ?: url,
                                        added = res.profiles,
                                        subscription = res.subscription,
                                        label = "Подписка обновлена"
                                    )
                                    val skipped = if (res.skippedTransports > 0) {
                                        " · пропущено из-за транспорта: ${res.skippedTransports}"
                                    } else ""
                                    showMessage("Подписка обновлена (${res.profiles.size} узл.)$skipped")
                                }.onFailure { err ->
                                    importStatus = "Ошибка обновления: ${err.message}"
                                    ConnectionController.appendLog("[Подписка ERROR] ${err.message}")
                                }
                                refreshingSubUrl = null
                            }
                        }
                    },
                    onDeleteSubscription = { url ->
                        val nextSubs = subscriptions.filterNot { it.url == url }
                        subscriptions = nextSubs
                        store.saveSubscriptions(nextSubs)
                        val nextList = profiles.filterNot { it.subscriptionUrl == url }
                        profiles = nextList
                        store.saveProfiles(nextList)
                        val nextSelected = settings.selectedProfileId?.takeIf { id -> nextList.any { it.id == id } }
                            ?: nextList.firstOrNull()?.id
                        val nextBridge = settings.aiProxyProfileId?.takeIf { id ->
                            id != nextSelected && nextList.any { it.id == id }
                        }
                        if (nextSelected != settings.selectedProfileId || nextBridge != settings.aiProxyProfileId) {
                            updateSettings(settings.copy(selectedProfileId = nextSelected, aiProxyProfileId = nextBridge))
                        }
                        showMessage("Подписка удалена")
                    },
                    onReadClipboard = {
                        val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        cm.primaryClip?.getItemAt(0)?.coerceToText(this@MainActivity)?.toString().orEmpty()
                    },
                    onSelectProfile = { id ->
                        updateSettings(
                            settings.copy(
                                selectedProfileId = id,
                                aiProxyProfileId = settings.aiProxyProfileId?.takeUnless { it == id }
                            )
                        )
                    },
                    onDeleteProfile = { id ->
                        val idx = profiles.indexOfFirst { it.id == id }
                        if (idx < 0) return@ComssIncyApp
                        val deleted = profiles[idx]
                        val prevSettings = settings
                        val nextList = profiles.filterNot { it.id == id }
                        profiles = nextList
                        store.saveProfiles(nextList)
                        val nextSelected = if (settings.selectedProfileId == id) nextList.firstOrNull()?.id else settings.selectedProfileId
                        val nextBridge = settings.aiProxyProfileId?.takeUnless { it == id || it == nextSelected }
                        if (nextSelected != settings.selectedProfileId || nextBridge != settings.aiProxyProfileId) {
                            updateSettings(
                                settings.copy(
                                    selectedProfileId = nextSelected,
                                    aiProxyProfileId = nextBridge
                                )
                            )
                        }
                        scope.launch {
                            snackbarHostState.currentSnackbarData?.dismiss()
                            val res = snackbarHostState.showSnackbar(
                                message = "Удалён «${deleted.name}»",
                                actionLabel = "Отменить",
                                duration = SnackbarDuration.Short
                            )
                            if (res == SnackbarResult.ActionPerformed) {
                                val restored = profiles.toMutableList()
                                restored.add(idx.coerceIn(0, restored.size), deleted)
                                profiles = restored
                                store.saveProfiles(restored)
                                updateSettings(prevSettings)
                            }
                        }
                    },
                    onClearProfiles = {
                        profiles = emptyList()
                        store.saveProfiles(emptyList())
                        subscriptions = emptyList()
                        store.saveSubscriptions(emptyList())
                        pingMap = emptyMap()
                        updateSettings(settings.copy(selectedProfileId = null, aiProxyProfileId = null))
                        showMessage("Все профили удалены")
                    },
                    onClearLogs = { ConnectionController.clearLogs() }
                )
            }
        }
    }
}
