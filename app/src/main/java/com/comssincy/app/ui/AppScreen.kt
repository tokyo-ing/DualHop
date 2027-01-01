package com.comssincy.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.withFrameNanos
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.HelpOutline
import androidx.compose.material.icons.automirrored.rounded.List
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Route
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.comssincy.app.core.ConnectionController
import com.comssincy.app.model.AppSettings
import com.comssincy.app.model.BridgeMode
import com.comssincy.app.model.ConnectionState
import com.comssincy.app.model.DiagnosticsResult
import com.comssincy.app.model.DomainPreset
import com.comssincy.app.model.EngineMode
import com.comssincy.app.model.InstalledAppInfo
import com.comssincy.app.model.ProxyProfile
import com.comssincy.app.model.SavedSubscription
import com.comssincy.app.model.ThemeMode
import com.comssincy.app.model.TunnelStatus
import kotlinx.coroutines.delay
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ComssIncyApp(
    snackbarHostState: SnackbarHostState,
    connectionState: ConnectionState,
    settings: AppSettings,
    profiles: List<ProxyProfile>,
    subscriptions: List<SavedSubscription>,
    installedApps: List<InstalledAppInfo>?,
    appsLoading: Boolean,
    diagnostics: DiagnosticsResult?,
    checking: Boolean,
    pingMap: Map<String, Int?>,
    pingingAll: Boolean,
    pingProgress: Pair<Int, Int>?,
    pingViaTunnel: Boolean,
    refreshingSubUrl: String?,
    rootAvailable: Boolean?,
    lastConfigJson: String,
    importStatus: String?,
    importing: Boolean,
    deviceHwid: () -> String,
    onLoadInstalledApps: () -> Unit,
    onCopyHwid: () -> Unit,
    onCopyProfileUri: (ProxyProfile) -> Unit,
    onCopyLogs: (String) -> Unit,
    onToggleConnection: () -> Unit,
    onUpdateSettings: (AppSettings) -> Unit,
    onRunDiagnostics: () -> Unit,
    onTogglePingViaTunnel: (Boolean) -> Unit,
    onPingAllProfiles: (List<ProxyProfile>) -> Unit,
    onCancelPing: () -> Unit,
    onSetBridgeProfile: (String) -> Unit,
    onClearBridgeProfile: () -> Unit,
    onSwapHops: () -> Unit,
    onImportInput: (String, (Boolean) -> Unit) -> Unit,
    onRefreshSubscription: (String) -> Unit,
    onDeleteSubscription: (String) -> Unit,
    onReadClipboard: () -> String,
    onSelectProfile: (String) -> Unit,
    onDeleteProfile: (String) -> Unit,
    onClearProfiles: () -> Unit,
    onClearLogs: () -> Unit
) {
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    var showConfigPreview by remember { mutableStateOf(false) }
    var showHelp by remember { mutableStateOf(false) }

    BackHandler(enabled = selectedTab != 0) { selectedTab = 0 }

    val activeProfile = remember(profiles, settings.selectedProfileId) {
        profiles.firstOrNull { it.id == settings.selectedProfileId }
    }
    val bridgeProfile = remember(profiles, settings.aiProxyProfileId, settings.selectedProfileId) {
        profiles.firstOrNull { it.id == settings.aiProxyProfileId && it.id != settings.selectedProfileId }
    }
    val ruAppsCount = remember(installedApps) { installedApps?.count { it.isRussian } }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        val useRail = maxWidth >= 600.dp

        val navigate: (Int) -> Unit = { tab ->
            if (tab == 2) onLoadInstalledApps()
            selectedTab = tab
        }

        val tabTitles = listOf("DualHop", "Профили", "Настройки")

        val content: @Composable (Modifier) -> Unit = { mod ->
            when (selectedTab) {
                0 -> HomeTab(
                    modifier = mod,
                    wide = useRail,
                    connectionState = connectionState,
                    settings = settings,
                    activeProfile = activeProfile,
                    bridgeProfile = bridgeProfile,
                    ruAppsCount = ruAppsCount,
                    diagnostics = diagnostics,
                    checking = checking,
                    rootAvailable = rootAvailable,
                    onToggleConnection = onToggleConnection,
                    onRunDiagnostics = onRunDiagnostics,
                    onClearBridge = onClearBridgeProfile,
                    onSwapHops = onSwapHops,
                    onOpenProfiles = { navigate(1) },
                    onOpenSettings = { navigate(2) }
                )
                1 -> ProfilesTab(
                    modifier = mod,
                    profiles = profiles,
                    subscriptions = subscriptions,
                    selectedProfileId = settings.selectedProfileId,
                    bridgeProfileId = settings.aiProxyProfileId,
                    isConnected = connectionState.status == TunnelStatus.CONNECTED,
                    pingMap = pingMap,
                    pingingAll = pingingAll,
                    pingProgress = pingProgress,
                    pingViaTunnel = pingViaTunnel,
                    refreshingSubUrl = refreshingSubUrl,
                    sendHwid = settings.sendHwid,
                    deviceHwid = deviceHwid,
                    importing = importing,
                    importStatus = importStatus,
                    onToggleSendHwid = { onUpdateSettings(settings.copy(sendHwid = it)) },
                    onCopyHwid = onCopyHwid,
                    onCopyProfileUri = onCopyProfileUri,
                    onImportInput = onImportInput,
                    onRefreshSubscription = onRefreshSubscription,
                    onDeleteSubscription = onDeleteSubscription,
                    onReadClipboard = onReadClipboard,
                    onTogglePingViaTunnel = onTogglePingViaTunnel,
                    onPingAll = onPingAllProfiles,
                    onCancelPing = onCancelPing,
                    onSelectProfile = onSelectProfile,
                    onSetBridgeProfile = onSetBridgeProfile,
                    onDeleteProfile = onDeleteProfile,
                    onClearProfiles = onClearProfiles
                )
                2 -> SettingsTab(
                    modifier = mod,
                    settings = settings,
                    installedApps = installedApps,
                    appsLoading = appsLoading,
                    ruAppsCount = ruAppsCount,
                    rootAvailable = rootAvailable,
                    onLoadInstalledApps = onLoadInstalledApps,
                    onUpdateSettings = onUpdateSettings,
                    onShowConfig = { showConfigPreview = true },
                    onCopyLogs = onCopyLogs,
                    onClearLogs = onClearLogs
                )
            }
        }

        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            topBar = {
                TopAppBar(
                    title = {
                        Text(
                            text = tabTitles[selectedTab],
                            style = MaterialTheme.typography.titleLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    actions = {
                        if (selectedTab == 0) {
                            IconButton(onClick = { showHelp = true }) {
                                Icon(
                                    Icons.AutoMirrored.Rounded.HelpOutline,
                                    contentDescription = "Как работает DualHop",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.background,
                        titleContentColor = MaterialTheme.colorScheme.onBackground
                    )
                )
            },
            bottomBar = {
                if (!useRail) {
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surfaceContainer,
                        tonalElevation = 0.dp
                    ) {
                        val navColors = NavigationBarItemDefaults.colors(
                            selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            selectedTextColor = MaterialTheme.colorScheme.onSurface,
                            indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                            unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        NavigationBarItem(
                            selected = selectedTab == 0,
                            onClick = { navigate(0) },
                            icon = { Icon(Icons.Rounded.Home, contentDescription = null) },
                            label = { Text("Главная", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            colors = navColors
                        )
                        NavigationBarItem(
                            selected = selectedTab == 1,
                            onClick = { navigate(1) },
                            icon = { Icon(Icons.AutoMirrored.Rounded.List, contentDescription = null) },
                            label = { Text("Профили", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            colors = navColors
                        )
                        NavigationBarItem(
                            selected = selectedTab == 2,
                            onClick = { navigate(2) },
                            icon = { Icon(Icons.Rounded.Settings, contentDescription = null) },
                            label = { Text("Настройки", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            colors = navColors
                        )
                    }
                }
            }
        ) { innerPadding ->
            if (useRail) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier.fillMaxHeight()
                    ) {
                        val railColors = NavigationRailItemDefaults.colors(
                            selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            selectedTextColor = MaterialTheme.colorScheme.onSurface,
                            indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                            unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(12.dp))
                        NavigationRailItem(
                            selected = selectedTab == 0,
                            onClick = { navigate(0) },
                            icon = { Icon(Icons.Rounded.Home, contentDescription = null) },
                            label = { Text("Главная") },
                            colors = railColors
                        )
                        NavigationRailItem(
                            selected = selectedTab == 1,
                            onClick = { navigate(1) },
                            icon = { Icon(Icons.AutoMirrored.Rounded.List, contentDescription = null) },
                            label = { Text("Профили") },
                            colors = railColors
                        )
                        NavigationRailItem(
                            selected = selectedTab == 2,
                            onClick = { navigate(2) },
                            icon = { Icon(Icons.Rounded.Settings, contentDescription = null) },
                            label = { Text("Настройки") },
                            colors = railColors
                        )
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .padding(horizontal = 24.dp),
                        contentAlignment = Alignment.TopCenter
                    ) {
                        content(Modifier.widthIn(max = 880.dp).fillMaxSize())
                    }
                }
            } else {
                content(
                    Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .padding(horizontal = 16.dp)
                )
            }
        }
    }

    if (showHelp) {
        AlertDialog(
            onDismissRequest = { showHelp = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
            title = { Text("Как работает DualHop", style = MaterialTheme.typography.titleLarge) },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    HelpStep(
                        title = "Основной сервер (Hop 1)",
                        body = "Выберите рабочий узел во вкладке «Профили» — через него идёт основной трафик (например, узел обхода LTE)."
                    )
                    HelpStep(
                        title = "Второй мост (Hop 2)",
                        body = "Отметьте второй узел кнопкой «Мост». В «Настройках» выберите режим: только выбранные пресеты (ИИ, Google, YouTube) или весь трафик каскадом."
                    )
                    HelpStep(
                        title = "Исключения и шторка",
                        body = "Включите обход российских приложений и доменов .ru / .рф, либо выберите банки вручную. Плитку DualHop можно добавить в шторку Android."
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { showHelp = false }) { Text("Понятно") }
            }
        )
    }

    if (showConfigPreview) {
        AlertDialog(
            onDismissRequest = { showConfigPreview = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
            title = { Text("Конфиг sing-box JSON", style = MaterialTheme.typography.titleLarge) },
            text = {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(340.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerLowest)
                        .padding(12.dp)
                        .verticalScroll(rememberScrollState())
                        .horizontalScroll(rememberScrollState())
                ) {
                    Text(
                        text = lastConfigJson.ifBlank { "Нажмите «Подключить», чтобы сгенерировать конфиг." },
                        fontFamily = FontFamily.Monospace,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { showConfigPreview = false }) { Text("Закрыть") }
            }
        )
    }
}

@Composable
private fun HelpStep(title: String, body: String) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
        Text(body, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun HomeTab(
    modifier: Modifier,
    wide: Boolean,
    connectionState: ConnectionState,
    settings: AppSettings,
    activeProfile: ProxyProfile?,
    bridgeProfile: ProxyProfile?,
    ruAppsCount: Int?,
    diagnostics: DiagnosticsResult?,
    checking: Boolean,
    rootAvailable: Boolean?,
    onToggleConnection: () -> Unit,
    onRunDiagnostics: () -> Unit,
    onClearBridge: () -> Unit,
    onSwapHops: () -> Unit,
    onOpenProfiles: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val isConnected = connectionState.status == TunnelStatus.CONNECTED
    val retryStop = connectionState.status == TunnelStatus.ERROR && connectionState.activeMode != null
    val isConnecting = connectionState.status == TunnelStatus.CONNECTING
    val colors = LocalDualHopColors.current
    val reduceMotion = LocalReduceMotion.current
    val haptic = LocalHapticFeedback.current

    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(isConnected, connectionState.connectedSinceEpochMs) {
        if (isConnected && connectionState.connectedSinceEpochMs != null) {
            while (true) {
                nowMs = System.currentTimeMillis()
                delay(1000)
            }
        }
    }

    val modeLabel = when (connectionState.activeMode ?: settings.engineMode) {
        EngineMode.APATCH_TPROXY -> "APatch · TPROXY"
        EngineMode.VPN_SERVICE -> "Android VPN"
        EngineMode.AUTO -> when (rootAvailable) {
            true -> "Авто · APatch"
            false -> "Авто · Android VPN"
            null -> "Автоматический выбор"
        }
    }

    val statusColor by animateColorAsState(
        targetValue = when (connectionState.status) {
            TunnelStatus.CONNECTED -> colors.success
            TunnelStatus.CONNECTING -> MaterialTheme.colorScheme.primary
            TunnelStatus.ERROR -> colors.danger
            TunnelStatus.DISCONNECTED -> MaterialTheme.colorScheme.onSurfaceVariant
        },
        animationSpec = tween(if (reduceMotion) 0 else 200),
        label = "statusColor"
    )

    val statusContainer by animateColorAsState(
        targetValue = when (connectionState.status) {
            TunnelStatus.CONNECTED -> colors.successContainer
            TunnelStatus.CONNECTING -> MaterialTheme.colorScheme.primaryContainer
            TunnelStatus.ERROR -> colors.dangerContainer
            TunnelStatus.DISCONNECTED -> MaterialTheme.colorScheme.surfaceContainerHigh
        },
        animationSpec = tween(if (reduceMotion) 0 else 200),
        label = "statusContainer"
    )

    val heroBlock: @Composable () -> Unit = {
        Column(modifier = Modifier.fillMaxWidth()) {
            Surface(
                color = statusContainer,
                shape = CircleShape,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = when (connectionState.status) {
                            TunnelStatus.CONNECTED -> Icons.Rounded.CheckCircle
                            TunnelStatus.ERROR -> Icons.Rounded.ErrorOutline
                            else -> Icons.Rounded.Shield
                        },
                        contentDescription = null,
                        tint = statusColor,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = when (connectionState.status) {
                            TunnelStatus.CONNECTED -> if (bridgeProfile != null) "2-хоповый мост" else "1 узел"
                            TunnelStatus.CONNECTING -> "Запуск…"
                            TunnelStatus.ERROR -> "Нужно внимание"
                            TunnelStatus.DISCONNECTED -> if (bridgeProfile != null) "Готов · 2 хопа" else "Готов · 1 узел"
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = statusColor
                    )
                }
            }

            Spacer(Modifier.height(14.dp))
            Text(
                text = when (connectionState.status) {
                    TunnelStatus.CONNECTED -> "Подключено"
                    TunnelStatus.CONNECTING -> "Подключение…"
                    TunnelStatus.ERROR -> "Ошибка подключения"
                    TunnelStatus.DISCONNECTED -> "Отключено"
                },
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground
            )

            val subtitle = when {
                isConnected && connectionState.connectedSinceEpochMs != null ->
                    "$modeLabel · ${formatDuration(nowMs - connectionState.connectedSinceEpochMs)}"
                isConnected -> modeLabel
                connectionState.message == "Отключено" -> modeLabel
                else -> connectionState.message
            }
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp, bottom = 18.dp)
            )

            Button(
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    if (!isConnected && !retryStop && !isConnecting && activeProfile == null) onOpenProfiles()
                    else onToggleConnection()
                },
                enabled = !isConnecting,
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (isConnected) MaterialTheme.colorScheme.surfaceContainerHigh else MaterialTheme.colorScheme.primary,
                    contentColor = if (isConnected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onPrimary
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 56.dp)
            ) {
                if (isConnecting) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                } else {
                    Icon(Icons.Rounded.PowerSettingsNew, contentDescription = null, modifier = Modifier.size(20.dp))
                }
                Spacer(Modifier.width(10.dp))
                Text(
                    text = when {
                        isConnecting -> "Подождите…"
                        retryStop -> "Повторить остановку"
                        isConnected -> "Отключить"
                        activeProfile == null -> "Выбрать профиль"
                        else -> "Подключить"
                    },
                    style = MaterialTheme.typography.titleMedium
                )
            }
        }
    }

    val routeCard: @Composable () -> Unit = {
        AppCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        Icons.Rounded.Route,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Text("Маршрут", style = MaterialTheme.typography.titleMedium)
                }
                if (activeProfile != null && bridgeProfile != null) {
                    IconButton(onClick = onSwapHops) {
                        Icon(
                            Icons.Rounded.SwapVert,
                            contentDescription = "Поменять местами Hop 1 и Hop 2",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
            Spacer(Modifier.height(8.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 48.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .clickable(onClick = onOpenProfiles)
                    .padding(vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Основной сервер (Hop 1)", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(2.dp))
                    if (activeProfile != null) {
                        Text(
                            text = activeProfile.name,
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${activeProfile.protocol.uppercase()} · ${activeProfile.server}:${activeProfile.port}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    } else {
                        Text(
                            text = "Не выбран — нажмите, чтобы добавить",
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.warning
                        )
                    }
                }
                Icon(
                    Icons.Rounded.ChevronRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp)
                )
            }

            HorizontalDivider(
                modifier = Modifier.padding(vertical = 8.dp),
                color = MaterialTheme.colorScheme.outlineVariant
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 48.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .clickable(onClick = onOpenProfiles)
                    .padding(vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Второй мост (Hop 2)", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(2.dp))
                    if (bridgeProfile != null) {
                        Text(
                            text = bridgeProfile.name,
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.Medium,
                            color = colors.success,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val emptyRules = settings.bridgeMode == BridgeMode.SELECTED_PRESETS &&
                            settings.bridgePresets.isEmpty() && settings.customAiDomains.isBlank()
                        val bridgeScope = when {
                            settings.bridgeMode == BridgeMode.ALL_TRAFFIC -> "Весь трафик (каскад)"
                            emptyRules -> "Правила не выбраны — настройте"
                            else -> buildList {
                                settings.bridgePresets.forEach { add(it.label) }
                                if (settings.customAiDomains.isNotBlank()) add("Свои домены")
                            }.joinToString(" · ")
                        }
                        Text(
                            text = bridgeScope,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (emptyRules) colors.warning else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    } else {
                        Text(
                            text = "Выключен · трафик идёт через 1 узел",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                if (bridgeProfile != null) {
                    IconButton(onClick = onClearBridge) {
                        Icon(
                            Icons.Rounded.Close,
                            contentDescription = "Убрать второй мост",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else {
                    Icon(
                        Icons.Rounded.ChevronRight,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            val bypassSummary = buildList {
                if (settings.bypassRuApps) {
                    add(if (ruAppsCount != null) "РУ-прил. ($ruAppsCount)" else "РУ-приложения")
                }
                if (settings.bypassRuDomains) add(".ru / .рф")
                if (settings.excludedAppPackages.isNotEmpty()) add("+${settings.excludedAppPackages.size} прил.")
            }.joinToString(" · ")
            if (bypassSummary.isNotEmpty()) {
                HorizontalDivider(
                    modifier = Modifier.padding(vertical = 8.dp),
                    color = MaterialTheme.colorScheme.outlineVariant
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 48.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable(onClick = onOpenSettings)
                        .padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "В обход: $bypassSummary",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = "Изменить",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }
    }

    val homeScroll = rememberScrollState()
    var awaitingResult by remember { mutableStateOf(false) }
    LaunchedEffect(diagnostics, checking) {
        if (checking) awaitingResult = true
        if (awaitingResult && diagnostics != null && !checking) {
            awaitingResult = false
            withFrameNanos { }
            if (reduceMotion) homeScroll.scrollTo(homeScroll.maxValue)
            else homeScroll.animateScrollTo(homeScroll.maxValue)
        }
    }

    val diagCard: @Composable () -> Unit = {
        AppCard {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    Icons.Rounded.Speed,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
                Text("Диагностика", style = MaterialTheme.typography.titleMedium)
            }
            Spacer(Modifier.height(10.dp))
            OutlinedButton(
                onClick = onRunDiagnostics,
                enabled = !checking,
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 48.dp)
            ) {
                if (checking) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("Проверка…", textAlign = TextAlign.Center)
                } else {
                    Text(
                        text = if (diagnostics != null) "Повторить проверку" else "Проверить Gemini и ChatGPT",
                        textAlign = TextAlign.Center
                    )
                }
            }
            if (diagnostics != null) {
                Spacer(Modifier.height(12.dp))
                Column(
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
                ) {
                    val pingText = diagnostics.pingMs?.let { "$it мс" } ?: "таймаут"
                    val pingTone = when {
                        diagnostics.pingMs == null -> colors.danger
                        diagnostics.pingMs < 250 -> colors.success
                        else -> colors.warning
                    }
                    StatusLine(
                        icon = if (diagnostics.pingMs != null) Icons.Rounded.CheckCircle else Icons.Rounded.ErrorOutline,
                        tint = pingTone,
                        text = "Пинг (Google 204): $pingText"
                    )

                    val gl = diagnostics.googleGl ?: "?"
                    val geminiText = when {
                        diagnostics.geminiOk -> "Gemini / Google: $gl (доступен)"
                        gl == "RU" -> "Gemini / Google: RU (регион ограничен — включите мост)"
                        else -> "Gemini / Google: $gl (недоступен)"
                    }
                    StatusLine(
                        icon = if (diagnostics.geminiOk) Icons.Rounded.CheckCircle else Icons.Rounded.ErrorOutline,
                        tint = if (diagnostics.geminiOk) colors.success else colors.danger,
                        text = geminiText
                    )

                    if (!diagnostics.chatGptSummary.isNullOrBlank()) {
                        val isRu = diagnostics.chatGptSummary.contains("loc=RU")
                        StatusLine(
                            icon = if (isRu) Icons.Rounded.WarningAmber else Icons.Rounded.CheckCircle,
                            tint = if (isRu) colors.warning else colors.success,
                            text = "ChatGPT: ${diagnostics.chatGptSummary}"
                        )
                    }
                    if (!diagnostics.error.isNullOrBlank()) {
                        Text(
                            text = diagnostics.error,
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.warning
                        )
                    }
                }
            }
        }
    }

    val footerNote: @Composable () -> Unit = {
        if (isConnected) {
            Text(
                text = if (connectionState.activeMode == EngineMode.APATCH_TPROXY) {
                    "Трафик идёт через iptables TPROXY. Системный VPN-слот Android свободен."
                } else {
                    "DualHop использует системный VPN Android."
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }

    if (wide) {
        Row(
            modifier = modifier
                .verticalScroll(homeScroll)
                .padding(top = 8.dp, bottom = 32.dp),
            horizontalArrangement = Arrangement.spacedBy(20.dp),
            verticalAlignment = Alignment.Top
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                heroBlock()
                diagCard()
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                routeCard()
                footerNote()
            }
        }
    } else {
        Column(
            modifier = modifier
                .verticalScroll(homeScroll)
                .padding(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Spacer(Modifier.height(4.dp))
            heroBlock()
            Spacer(Modifier.height(2.dp))
            routeCard()
            diagCard()
            footerNote()
        }
    }
}

@Composable
private fun StatusLine(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    tint: Color,
    text: String
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(16.dp))
        Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface)
    }
}

@Composable
private fun ProfilesTab(
    modifier: Modifier,
    profiles: List<ProxyProfile>,
    subscriptions: List<SavedSubscription>,
    selectedProfileId: String?,
    bridgeProfileId: String?,
    isConnected: Boolean,
    pingMap: Map<String, Int?>,
    pingingAll: Boolean,
    pingProgress: Pair<Int, Int>?,
    pingViaTunnel: Boolean,
    refreshingSubUrl: String?,
    sendHwid: Boolean,
    deviceHwid: () -> String,
    importing: Boolean,
    importStatus: String?,
    onToggleSendHwid: (Boolean) -> Unit,
    onCopyHwid: () -> Unit,
    onCopyProfileUri: (ProxyProfile) -> Unit,
    onImportInput: (String, (Boolean) -> Unit) -> Unit,
    onRefreshSubscription: (String) -> Unit,
    onDeleteSubscription: (String) -> Unit,
    onReadClipboard: () -> String,
    onTogglePingViaTunnel: (Boolean) -> Unit,
    onPingAll: (List<ProxyProfile>) -> Unit,
    onCancelPing: () -> Unit,
    onSelectProfile: (String) -> Unit,
    onSetBridgeProfile: (String) -> Unit,
    onDeleteProfile: (String) -> Unit,
    onClearProfiles: () -> Unit
) {
    val colors = LocalDualHopColors.current
    var inputText by rememberSaveable { mutableStateOf("") }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var activeFilter by rememberSaveable { mutableIntStateOf(0) } // 0=Все, 1=LTE, 2=ИИ
    var sortByPing by rememberSaveable { mutableStateOf(false) }
    var importExpanded by rememberSaveable { mutableStateOf(profiles.isEmpty()) }
    var confirmClear by remember { mutableStateOf(false) }
    var subToDelete by remember { mutableStateOf<SavedSubscription?>(null) }

    LaunchedEffect(profiles.isEmpty(), importStatus) {
        if (profiles.isEmpty() || importStatus?.startsWith("Ошибка") == true) {
            importExpanded = true
        }
    }

    val filteredProfiles = remember(profiles, searchQuery, activeFilter, sortByPing, pingMap) {
        val q = searchQuery.trim().lowercase()
        val base = profiles.filter { p ->
            val matchesFilter = when (activeFilter) {
                1 -> p.name.contains("LTE", ignoreCase = true) || p.name.contains("обход", ignoreCase = true)
                2 -> p.name.contains("ИИ", ignoreCase = true) || p.name.contains("AI", ignoreCase = true)
                else -> true
            }
            val matchesQuery = q.isEmpty() ||
                p.name.lowercase().contains(q) ||
                p.server.lowercase().contains(q) ||
                p.protocol.lowercase().contains(q)
            matchesFilter && matchesQuery
        }
        if (sortByPing) base.sortedBy { pingMap[it.id] ?: Int.MAX_VALUE } else base
    }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
            title = { Text("Удалить все профили?") },
            text = { Text("Подписки и сохранённые серверы будут очищены. Потребуется повторный импорт.") },
            confirmButton = {
                TextButton(onClick = { confirmClear = false; onClearProfiles() }) {
                    Text("Удалить все", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton(onClick = { confirmClear = false }) { Text("Отмена") } }
        )
    }

    if (subToDelete != null) {
        val target = subToDelete!!
        AlertDialog(
            onDismissRequest = { subToDelete = null },
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
            title = { Text("Удалить подписку?") },
            text = { Text("Подписка «${target.name.ifBlank { target.url }}» и её профили будут удалены.") },
            confirmButton = {
                TextButton(onClick = { subToDelete = null; onDeleteSubscription(target.url) }) {
                    Text("Удалить", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton(onClick = { subToDelete = null }) { Text("Отмена") } }
        )
    }

    LazyColumn(
        modifier = modifier.imePadding(),
        contentPadding = PaddingValues(top = 4.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item {
            Text(
                "Нажмите на узел для Hop 1. Для второго моста нажмите «Мост».",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(bottom = 4.dp)
            )
        }

        if (subscriptions.isNotEmpty()) {
            item {
                AppCard {
                    Text("Подписки", style = MaterialTheme.typography.titleSmall)
                    Spacer(Modifier.height(6.dp))
                    subscriptions.forEachIndexed { idx, sub ->
                        if (idx > 0) {
                            HorizontalDivider(
                                modifier = Modifier.padding(vertical = 6.dp),
                                color = MaterialTheme.colorScheme.outlineVariant
                            )
                        }
                        val isRefreshing = refreshingSubUrl == sub.url
                        val meta = formatSubscriptionMeta(sub)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = sub.name.ifBlank { sub.url },
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (meta.isNotEmpty()) {
                                    Text(
                                        text = meta,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            IconButton(
                                onClick = { onRefreshSubscription(sub.url) },
                                enabled = refreshingSubUrl == null
                            ) {
                                if (isRefreshing) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(18.dp),
                                        strokeWidth = 2.dp,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                } else {
                                    Icon(
                                        Icons.Rounded.Refresh,
                                        contentDescription = "Обновить подписку",
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                            IconButton(onClick = { subToDelete = sub }) {
                                Icon(
                                    Icons.Rounded.Delete,
                                    contentDescription = "Удалить подписку",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }

        item {
            if (profiles.isNotEmpty()) {
                FilledTonalButton(
                    onClick = { importExpanded = !importExpanded },
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 48.dp)
                ) {
                    Icon(
                        if (importExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.Add,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(if (importExpanded) "Скрыть форму импорта" else "Добавить профиль или подписку")
                }
            }
            AnimatedVisibility(
                visible = importExpanded || profiles.isEmpty(),
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut()
            ) {
                Box(modifier = Modifier.padding(top = if (profiles.isNotEmpty()) 8.dp else 0.dp)) {
                    AppCard {
                        OutlinedTextField(
                            value = inputText,
                            onValueChange = { inputText = it },
                            label = { Text("Ссылка, подписка или JSON") },
                            maxLines = 4,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = { inputText = onReadClipboard() },
                                modifier = Modifier
                                    .weight(1f)
                                    .defaultMinSize(minHeight = 48.dp)
                            ) {
                                Icon(Icons.Rounded.ContentPaste, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Вставить", maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            Button(
                                onClick = {
                                    onImportInput(inputText) { ok ->
                                        if (ok) inputText = ""
                                    }
                                },
                                enabled = !importing && inputText.isNotBlank(),
                                modifier = Modifier
                                    .weight(1f)
                                    .defaultMinSize(minHeight = 48.dp)
                            ) {
                                if (importing) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(16.dp),
                                        strokeWidth = 2.dp,
                                        color = MaterialTheme.colorScheme.onPrimary
                                    )
                                } else {
                                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                }
                                Spacer(Modifier.width(6.dp))
                                Text("Импорт", maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                        SwitchRow(
                            title = "Передавать HWID устройства",
                            subtitle = "Только по HTTPS на исходный адрес подписки",
                            checked = sendHwid,
                            onCheckedChange = onToggleSendHwid
                        )
                        if (sendHwid) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .defaultMinSize(minHeight = 48.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "HWID: ${deviceHwid().take(12)}…",
                                    style = MaterialTheme.typography.bodySmall,
                                    fontFamily = FontFamily.Monospace,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                TextButton(onClick = onCopyHwid) {
                                    Text("Копировать")
                                }
                            }
                        }
                        if (!importStatus.isNullOrBlank()) {
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = importStatus,
                                style = MaterialTheme.typography.bodySmall,
                                color = if (importStatus.startsWith("Ошибка")) colors.danger else colors.success,
                                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
                            )
                        }
                    }
                }
            }
        }

        if (profiles.isNotEmpty()) {
            item {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Поиск по имени или IP", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { searchQuery = "" }) {
                                Icon(Icons.Rounded.Close, contentDescription = "Очистить поиск")
                            }
                        }
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FilterChip(
                        selected = activeFilter == 0,
                        onClick = { activeFilter = 0 },
                        label = { Text("Все (${profiles.size})", maxLines = 1) }
                    )
                    FilterChip(
                        selected = activeFilter == 1,
                        onClick = { activeFilter = 1 },
                        label = { Text("LTE", maxLines = 1) }
                    )
                    FilterChip(
                        selected = activeFilter == 2,
                        onClick = { activeFilter = 2 },
                        label = { Text("ИИ", maxLines = 1) }
                    )
                    FilterChip(
                        selected = sortByPing,
                        onClick = { sortByPing = !sortByPing },
                        label = { Text("По пингу", maxLines = 1) }
                    )
                }
                Spacer(Modifier.height(4.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (pingingAll) {
                            val label = pingProgress?.let { (done, total) -> "Стоп ($done/$total)" } ?: "Стоп"
                            OutlinedButton(
                                onClick = onCancelPing,
                                modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                            ) {
                                Icon(Icons.Rounded.Stop, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(label, maxLines = 1)
                            }
                        } else {
                            OutlinedButton(
                                onClick = { onPingAll(filteredProfiles) },
                                enabled = filteredProfiles.isNotEmpty(),
                                modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                            ) {
                                Text("Пинг", maxLines = 1)
                            }
                        }
                        if (isConnected) {
                            FilterChip(
                                selected = pingViaTunnel,
                                onClick = { onTogglePingViaTunnel(!pingViaTunnel) },
                                label = { Text("Через мост", maxLines = 1) }
                            )
                        }
                    }
                    TextButton(
                        onClick = { confirmClear = true },
                        modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                    ) {
                        Text("Очистить", color = MaterialTheme.colorScheme.error, maxLines = 1)
                    }
                }
            }
        }

        if (profiles.isEmpty()) {
            item {
                AppCard {
                    Text("Профилей пока нет", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "Вставьте ссылку подписки, URI (VLESS / VMess / Trojan / SS / Hy2) или JSON выше.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else if (filteredProfiles.isEmpty()) {
            item {
                Text(
                    "Нет совпадений. Измените запрос или фильтр.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        items(filteredProfiles, key = { it.id }) { profile ->
            val selected = profile.id == selectedProfileId
            val isBridge = profile.id == bridgeProfileId && !selected
            val pingMs = pingMap[profile.id]
            val hasPing = pingMap.containsKey(profile.id)

            AppCard(
                borderColor = when {
                    selected -> MaterialTheme.colorScheme.primary
                    isBridge -> colors.success
                    else -> null
                },
                onClick = { onSelectProfile(profile.id) }
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (selected) {
                        Icon(
                            Icons.Rounded.CheckCircle,
                            contentDescription = "Выбран как Hop 1",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                    Text(
                        text = profile.name,
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    if (selected || isBridge) {
                        Text(
                            text = if (selected) "Hop 1" else "Hop 2",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = if (selected) MaterialTheme.colorScheme.primary else colors.success,
                            maxLines = 1
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "${profile.protocol.uppercase()} · ${profile.server}:${profile.port}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (hasPing) {
                            val pColor = when {
                                pingMs == null -> colors.danger
                                pingMs < 150 -> colors.success
                                pingMs < 350 -> colors.warning
                                else -> colors.danger
                            }
                            Text(
                                text = pingMs?.let { "$it мс" } ?: "нет связи",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = pColor,
                                maxLines = 1
                            )
                        }
                    }
                    FilterChip(
                        enabled = !selected,
                        selected = isBridge,
                        onClick = { onSetBridgeProfile(profile.id) },
                        label = { Text("Мост", maxLines = 1) }
                    )
                    if (profile.rawUri.isNotBlank()) {
                        IconButton(onClick = { onCopyProfileUri(profile) }) {
                            Icon(
                                Icons.Rounded.ContentCopy,
                                contentDescription = "Копировать ссылку ${profile.name}",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                    IconButton(onClick = { onDeleteProfile(profile.id) }) {
                        Icon(
                            Icons.Rounded.Delete,
                            contentDescription = "Удалить ${profile.name}",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsTab(
    modifier: Modifier,
    settings: AppSettings,
    installedApps: List<InstalledAppInfo>?,
    appsLoading: Boolean,
    ruAppsCount: Int?,
    rootAvailable: Boolean?,
    onLoadInstalledApps: () -> Unit,
    onUpdateSettings: (AppSettings) -> Unit,
    onShowConfig: () -> Unit,
    onCopyLogs: (String) -> Unit,
    onClearLogs: () -> Unit
) {
    val colors = LocalDualHopColors.current
    val logs by ConnectionController.logs.collectAsState(initial = emptyList())
    var showAbout by rememberSaveable { mutableStateOf(false) }
    var showAppPicker by remember { mutableStateOf(false) }
    var logsExpanded by rememberSaveable { mutableStateOf(false) }

    if (showAbout) AboutDialog { showAbout = false }
    if (showAppPicker) {
        AppPickerDialog(
            apps = installedApps,
            loading = appsLoading,
            bypassRuApps = settings.bypassRuApps,
            selectedPackages = settings.excludedAppPackages,
            onTogglePackage = { pkg ->
                val next = if (pkg in settings.excludedAppPackages) {
                    settings.excludedAppPackages - pkg
                } else {
                    settings.excludedAppPackages + pkg
                }
                onUpdateSettings(settings.copy(excludedAppPackages = next))
            },
            onDismiss = { showAppPicker = false }
        )
    }

    LazyColumn(
        modifier = modifier.imePadding(),
        contentPadding = PaddingValues(top = 4.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Appearance
        item {
            AppCard {
                Text("Оформление", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(6.dp))
                ThemeMode.entries.forEach { mode ->
                    RadioRow(
                        label = mode.label,
                        selected = settings.themeMode == mode,
                        onSelect = { onUpdateSettings(settings.copy(themeMode = mode), ) }
                    )
                }
                if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
                    HorizontalDivider(
                        modifier = Modifier.padding(vertical = 6.dp),
                        color = MaterialTheme.colorScheme.outlineVariant
                    )
                    SwitchRow(
                        title = "Цвета обоев (Material You)",
                        subtitle = "Динамическая палитра Android 12+",
                        checked = settings.dynamicColor,
                        onCheckedChange = { onUpdateSettings(settings.copy(dynamicColor = it)) }
                    )
                }
            }
        }

        // Engine
        item {
            AppCard {
                Text("Способ подключения", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(2.dp))
                Text(
                    text = when (rootAvailable) {
                        true -> "APatch / Root обнаружен (uid=0)"
                        false -> "Root не выдан — доступен VpnService"
                        null -> "Доступ root не проверен"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = if (rootAvailable == true) colors.success else MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(6.dp))
                EngineMode.entries.forEach { mode ->
                    RadioRow(
                        label = mode.label,
                        selected = settings.engineMode == mode,
                        onSelect = { onUpdateSettings(settings.copy(engineMode = mode)) }
                    )
                }
            }
        }

        // Hop 2 Bridge
        item {
            AppCard {
                Text("Второй мост (Hop 2)", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(6.dp))
                BridgeMode.entries.forEach { mode ->
                    RadioRow(
                        label = mode.label,
                        selected = settings.bridgeMode == mode,
                        onSelect = { onUpdateSettings(settings.copy(bridgeMode = mode)) }
                    )
                }

                if (settings.bridgeMode == BridgeMode.SELECTED_PRESETS) {
                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        DomainPreset.entries.forEach { preset ->
                            val active = preset in settings.bridgePresets
                            FilterChip(
                                selected = active,
                                onClick = {
                                    val next = if (active) settings.bridgePresets - preset
                                    else settings.bridgePresets + preset
                                    onUpdateSettings(settings.copy(bridgePresets = next))
                                },
                                label = { Text(preset.label, maxLines = 1) }
                            )
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    var domainDraft by rememberSaveable(settings.customAiDomains) {
                        mutableStateOf(settings.customAiDomains)
                    }
                    OutlinedTextField(
                        value = domainDraft,
                        onValueChange = { domainDraft = it },
                        label = { Text("Свои домены для моста") },
                        placeholder = { Text("midjourney.com, deepseek.com") },
                        maxLines = 3,
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (domainDraft != settings.customAiDomains) {
                        Spacer(Modifier.height(8.dp))
                        Button(
                            onClick = { onUpdateSettings(settings.copy(customAiDomains = domainDraft)) },
                            modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                        ) {
                            Text("Применить домены")
                        }
                    }
                }

                HorizontalDivider(
                    modifier = Modifier.padding(vertical = 8.dp),
                    color = MaterialTheme.colorScheme.outlineVariant
                )
                SwitchRow(
                    title = "Блокировать QUIC (UDP/443) для ИИ",
                    subtitle = "Приложения будут использовать TCP вместо UDP",
                    checked = settings.blockQuicForAi,
                    onCheckedChange = { onUpdateSettings(settings.copy(blockQuicForAi = it)) }
                )
            }
        }

        // Bypass rules
        item {
            AppCard {
                Text("Исключения (в обход туннеля)", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(6.dp))
                SwitchRow(
                    title = "Исключить российские приложения",
                    subtitle = if (ruAppsCount != null) "Найдено на устройстве: $ruAppsCount"
                    else "Банки, Госуслуги, маркетплейсы, Яндекс, VK…",
                    checked = settings.bypassRuApps,
                    onCheckedChange = { onUpdateSettings(settings.copy(bypassRuApps = it)) }
                )
                HorizontalDivider(
                    modifier = Modifier.padding(vertical = 6.dp),
                    color = MaterialTheme.colorScheme.outlineVariant
                )
                SwitchRow(
                    title = "Пускать домены .ru / .рф напрямую",
                    subtitle = "Прямой DNS и выход мимо прокси",
                    checked = settings.bypassRuDomains,
                    onCheckedChange = { onUpdateSettings(settings.copy(bypassRuDomains = it)) }
                )
                Spacer(Modifier.height(10.dp))
                OutlinedButton(
                    onClick = {
                        onLoadInstalledApps()
                        showAppPicker = true
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 48.dp)
                ) {
                    Text("Выбрать приложения вручную (${settings.excludedAppPackages.size})")
                }
            }
        }

        // Maintenance & logs (inline inside parent LazyColumn — zero nested scroll!)
        item {
            AppCard {
                Text("Обслуживание", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(10.dp))
                OutlinedButton(
                    onClick = onShowConfig,
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 48.dp)
                ) {
                    Icon(Icons.Rounded.Code, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Конфигурация sing-box")
                }
                Spacer(Modifier.height(8.dp))
                SwitchRow(
                    title = "Подробный журнал",
                    subtitle = "Перезапустит активное соединение",
                    checked = settings.verboseLogs,
                    onCheckedChange = { onUpdateSettings(settings.copy(verboseLogs = it)) }
                )
                HorizontalDivider(
                    modifier = Modifier.padding(vertical = 6.dp),
                    color = MaterialTheme.colorScheme.outlineVariant
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 48.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { logsExpanded = !logsExpanded },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Журнал (${logs.size})", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                    Icon(
                        if (logsExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                        contentDescription = if (logsExpanded) "Свернуть журнал" else "Развернуть журнал",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (logsExpanded) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)
                    ) {
                        TextButton(
                            onClick = { onCopyLogs(logs.joinToString("\n")) },
                            enabled = logs.isNotEmpty()
                        ) { Text("Копировать") }
                        TextButton(
                            onClick = onClearLogs,
                            enabled = logs.isNotEmpty()
                        ) { Text("Очистить") }
                    }
                    if (logs.isEmpty()) {
                        Text(
                            "Записей пока нет",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(MaterialTheme.colorScheme.surfaceContainerLowest)
                                .padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            logs.asReversed().take(60).forEach { line ->
                                Text(
                                    text = line,
                                    fontFamily = FontFamily.Monospace,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
                HorizontalDivider(
                    modifier = Modifier.padding(vertical = 6.dp),
                    color = MaterialTheme.colorScheme.outlineVariant
                )
                TextButton(
                    onClick = { showAbout = true },
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 48.dp)
                ) {
                    Text("О приложении и обновления")
                }
            }
        }
    }
}

@Composable
private fun RadioRow(
    label: String,
    selected: Boolean,
    onSelect: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 48.dp)
            .clip(RoundedCornerShape(10.dp))
            .selectable(selected = selected, role = Role.RadioButton, onClick = onSelect)
            .padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        RadioButton(selected = selected, onClick = null)
        Spacer(Modifier.width(12.dp))
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
    }
}

@Composable
private fun SwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 48.dp)
            .clip(RoundedCornerShape(10.dp))
            .toggleable(value = checked, role = Role.Switch, onValueChange = onCheckedChange)
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = null)
    }
}

@Composable
private fun AppPickerDialog(
    apps: List<InstalledAppInfo>?,
    loading: Boolean,
    bypassRuApps: Boolean,
    selectedPackages: Set<String>,
    onTogglePackage: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = LocalDualHopColors.current
    var query by remember { mutableStateOf("") }
    val filtered = remember(apps, query) {
        val q = query.trim().lowercase()
        apps.orEmpty().filter {
            q.isEmpty() || it.label.lowercase().contains(q) || it.packageName.lowercase().contains(q)
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        title = { Text("Приложения в обход туннеля", style = MaterialTheme.typography.titleLarge) },
        text = {
            Column(modifier = Modifier.fillMaxWidth().imePadding()) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("Поиск приложения") },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                    trailingIcon = {
                        if (query.isNotEmpty()) {
                            IconButton(onClick = { query = "" }) {
                                Icon(Icons.Rounded.Close, contentDescription = "Очистить поиск")
                            }
                        }
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                when {
                    loading || apps == null -> {
                        Box(
                            modifier = Modifier.fillMaxWidth().height(200.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator()
                        }
                    }
                    filtered.isEmpty() -> {
                        Text(
                            "Ничего не найдено",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    else -> {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        LazyColumn(modifier = Modifier.fillMaxWidth().height(312.dp)) {
                            items(filtered, key = { it.packageName }) { app ->
                                val autoExcluded = bypassRuApps && app.isRussian
                                val checked = autoExcluded || app.packageName in selectedPackages
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .defaultMinSize(minHeight = 48.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .toggleable(
                                            value = checked,
                                            enabled = !autoExcluded,
                                            role = Role.Checkbox,
                                            onValueChange = { onTogglePackage(app.packageName) }
                                        )
                                        .padding(vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Checkbox(
                                        checked = checked,
                                        enabled = !autoExcluded,
                                        onCheckedChange = null
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            app.label,
                                            style = MaterialTheme.typography.bodyMedium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            app.packageName,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    if (app.isRussian) {
                                        Surface(
                                            color = colors.successContainer,
                                            shape = RoundedCornerShape(6.dp),
                                            modifier = Modifier.padding(start = 6.dp)
                                        ) {
                                            Text(
                                                "РУ",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = colors.onSuccessContainer,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Готово") }
        }
    )
}

@Composable
private fun AppCard(
    borderColor: Color? = null,
    onClick: (() -> Unit)? = null,
    content: @Composable () -> Unit
) {
    val mod = if (onClick != null) {
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).clickable(onClick = onClick)
    } else {
        Modifier.fillMaxWidth()
    }
    Card(
        modifier = mod,
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        border = borderColor?.let { BorderStroke(1.dp, it) }
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            content()
        }
    }
}

private fun formatDuration(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val h = totalSec / 3600
    val m = (totalSec % 3600) / 60
    val s = totalSec % 60
    return if (h > 0) String.format(Locale.ROOT, "%d:%02d:%02d", h, m, s)
    else String.format(Locale.ROOT, "%02d:%02d", m, s)
}

private fun formatSubscriptionMeta(sub: SavedSubscription): String {
    val parts = mutableListOf<String>()
    val used = (sub.uploadBytes ?: 0L) + (sub.downloadBytes ?: 0L)
    if (sub.totalBytes != null && sub.totalBytes > 0L) {
        parts.add("${formatBytes(used)} / ${formatBytes(sub.totalBytes)}")
    } else if (used > 0L) {
        parts.add("Использовано: ${formatBytes(used)}")
    }
    if (sub.expireEpochSec != null && sub.expireEpochSec > 0L) {
        val date = Instant.ofEpochSecond(sub.expireEpochSec)
            .atZone(ZoneId.systemDefault())
            .toLocalDate()
            .format(DateTimeFormatter.ofPattern("dd.MM.yyyy", Locale.ROOT))
        parts.add("до $date")
    }
    return parts.joinToString(" · ")
}

private fun formatBytes(bytes: Long): String {
    val gb = bytes / (1024.0 * 1024.0 * 1024.0)
    return if (gb >= 1.0) String.format(Locale.ROOT, "%.1f ГБ", gb)
    else String.format(Locale.ROOT, "%.0f МБ", bytes / (1024.0 * 1024.0))
}
