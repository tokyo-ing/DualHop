package com.comssincy.app.ui

import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.saveable.rememberSaveable
import com.comssincy.app.core.ConnectionController
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.automirrored.rounded.List
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.FilterChip
import androidx.compose.material3.IconButton
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.comssincy.app.data.ComssRepository
import com.comssincy.app.model.AppSettings
import com.comssincy.app.model.ComssNodesResponse
import com.comssincy.app.model.ConnectionState
import com.comssincy.app.model.DiagnosticsResult
import com.comssincy.app.model.EngineMode
import com.comssincy.app.model.ProxyProfile
import com.comssincy.app.model.TunnelStatus

@Composable
fun ComssIncyApp(
    connectionState: ConnectionState,
    settings: AppSettings,
    profiles: List<ProxyProfile>,
    nodes: ComssNodesResponse?,
    nodesLoading: Boolean,
    nodesError: String?,
    diagnostics: DiagnosticsResult?,
    checking: Boolean,
    pingMap: Map<String, Int?>,
    pingingAll: Boolean,
    rootAvailable: Boolean?,
    lastConfigJson: String,
    importStatus: String?,
    importing: Boolean,
    deviceHwid: () -> String,
    onCopyHwid: () -> Unit,
    onToggleConnection: () -> Unit,
    onUpdateSettings: (AppSettings) -> Unit,
    onRefreshNodes: () -> Unit,
    onCheckComss: () -> Unit,
    onPingAllProfiles: (List<ProxyProfile>) -> Unit,
    onSetAiProxyProfile: (String) -> Unit,
    onImportInput: (String) -> Unit,
    onReadClipboard: () -> String,
    onSelectProfile: (String) -> Unit,
    onDeleteProfile: (String) -> Unit,
    onClearProfiles: () -> Unit,
    onClearLogs: () -> Unit
) {
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    var showConfigPreview by remember { mutableStateOf(false) }

    val activeProfile = profiles.firstOrNull { it.id == settings.selectedProfileId }
    val aiProxyProfile = profiles.firstOrNull { it.id == settings.aiProxyProfileId }

    Scaffold(
        containerColor = BgDark,
        bottomBar = {
            NavigationBar(containerColor = SurfaceDark, tonalElevation = 0.dp) {
                NavigationBarItem(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    icon = { Icon(Icons.Rounded.Home, contentDescription = null) },
                    label = { Text("Главная") },
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = Accent,
                        selectedTextColor = Accent,
                        indicatorColor = Accent.copy(alpha = 0.14f),
                        unselectedIconColor = TextSecondary,
                        unselectedTextColor = TextSecondary
                    )
                )
                NavigationBarItem(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    icon = { Icon(Icons.AutoMirrored.Rounded.List, contentDescription = null) },
                    label = { Text("Профили") },
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = Accent,
                        selectedTextColor = Accent,
                        indicatorColor = Accent.copy(alpha = 0.14f),
                        unselectedIconColor = TextSecondary,
                        unselectedTextColor = TextSecondary
                    )
                )
                NavigationBarItem(
                    selected = selectedTab == 2,
                    onClick = { selectedTab = 2 },
                    icon = { Icon(Icons.Rounded.Settings, contentDescription = null) },
                    label = { Text("Настройки") },
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = Accent,
                        selectedTextColor = Accent,
                        indicatorColor = Accent.copy(alpha = 0.14f),
                        unselectedIconColor = TextSecondary,
                        unselectedTextColor = TextSecondary
                    )
                )
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 16.dp)
        ) {
            when (selectedTab) {
                0 -> HomeTab(
                    connectionState = connectionState,
                    settings = settings,
                    activeProfile = activeProfile,
                    aiProxyProfile = aiProxyProfile,
                    nodes = nodes,
                    nodesLoading = nodesLoading,
                    nodesError = nodesError,
                    diagnostics = diagnostics,
                    checking = checking,
                    rootAvailable = rootAvailable,
                    onToggleConnection = onToggleConnection,
                    onToggleComss = { onUpdateSettings(settings.copy(comssAiEnabled = it)) },
                    onToggleIncy = {
                        if (it && activeProfile == null) selectedTab = 1
                        else onUpdateSettings(settings.copy(incyEnabled = it))
                    },
                    onRefreshNodes = onRefreshNodes,
                    onCheckComss = onCheckComss,
                    onOpenProfiles = { selectedTab = 1 }
                )
                1 -> ProfilesTab(
                    profiles = profiles,
                    selectedProfileId = settings.selectedProfileId,
                    aiProxyProfileId = settings.aiProxyProfileId,
                    pingMap = pingMap,
                    pingingAll = pingingAll,
                    sendHwid = settings.sendHwid,
                    deviceHwid = deviceHwid,
                    importing = importing,
                    importStatus = importStatus,
                    onToggleSendHwid = { onUpdateSettings(settings.copy(sendHwid = it)) },
                    onCopyHwid = onCopyHwid,
                    onImportInput = onImportInput,
                    onReadClipboard = onReadClipboard,
                    onPingAll = onPingAllProfiles,
                    onSelectProfile = onSelectProfile,
                    onSetAiProxyProfile = onSetAiProxyProfile,
                    onDeleteProfile = onDeleteProfile,
                    onClearProfiles = onClearProfiles
                )
                2 -> SettingsTab(
                    settings = settings,
                    rootAvailable = rootAvailable,
                    onUpdateSettings = onUpdateSettings,
                    onShowConfig = { showConfigPreview = true },
                    onClearLogs = onClearLogs
                )
            }
        }
    }

    if (showConfigPreview) {
        AlertDialog(
            onDismissRequest = { showConfigPreview = false },
            containerColor = SurfaceDark,
            title = { Text("Конфиг sing-box JSON", color = TextPrimary) },
            text = {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(360.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(BgDark)
                        .padding(10.dp)
                        .verticalScroll(rememberScrollState())
                        .horizontalScroll(rememberScrollState())
                ) {
                    Text(
                        text = lastConfigJson.ifBlank { "Нажмите «Подключить», чтобы сгенерировать конфиг." },
                        fontFamily = FontFamily.Monospace,
                        fontSize = 13.sp,
                        color = Accent
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { showConfigPreview = false }) {
                    Text("Закрыть", color = Accent)
                }
            }
        )
    }
}

@Composable
private fun HomeTab(
    connectionState: ConnectionState,
    settings: AppSettings,
    activeProfile: ProxyProfile?,
    aiProxyProfile: ProxyProfile?,
    nodes: ComssNodesResponse?,
    nodesLoading: Boolean,
    nodesError: String?,
    diagnostics: DiagnosticsResult?,
    checking: Boolean,
    rootAvailable: Boolean?,
    onToggleConnection: () -> Unit,
    onToggleComss: (Boolean) -> Unit,
    onToggleIncy: (Boolean) -> Unit,
    onRefreshNodes: () -> Unit,
    onCheckComss: () -> Unit,
    onOpenProfiles: () -> Unit
) {
    val isConnected = connectionState.status == TunnelStatus.CONNECTED
    val retryStop = connectionState.status == TunnelStatus.ERROR && connectionState.activeMode != null
    val isConnecting = connectionState.status == TunnelStatus.CONNECTING

    Column(
        modifier = Modifier.fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(vertical = 20.dp)
    ) {
        Text("DualHop", fontSize = 21.sp, fontWeight = FontWeight.SemiBold, color = TextPrimary)
        Spacer(Modifier.height(32.dp))
        Text(
            text = when (connectionState.status) {
                TunnelStatus.CONNECTED -> "Подключено"
                TunnelStatus.CONNECTING -> "Подключение…"
                TunnelStatus.ERROR -> "Ошибка подключения"
                TunnelStatus.DISCONNECTED -> "Отключено"
            },
            fontSize = 30.sp,
            lineHeight = 36.sp,
            color = if (connectionState.status == TunnelStatus.ERROR) AccentRed else TextPrimary
        )
        val mode = when (connectionState.activeMode ?: settings.engineMode) {
            EngineMode.APATCH_TPROXY -> "APatch · TPROXY"
            EngineMode.VPN_SERVICE -> "Android VPN"
            EngineMode.AUTO -> when (rootAvailable) {
                true -> "Авто · APatch"
                false -> "Авто · Android VPN"
                null -> "Автоматический выбор"
            }
        }
        Text(
            text = when {
                isConnected -> mode
                connectionState.message == "Отключено" -> mode
                else -> connectionState.message
            },
            fontSize = 14.sp,
            color = TextSecondary,
            modifier = Modifier.padding(top = 6.dp, bottom = 18.dp)
        )
        Button(
            onClick = onToggleConnection,
            enabled = !isConnecting && (retryStop || isConnected || settings.comssAiEnabled || settings.incyEnabled),
            shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = if (isConnected) SurfaceElevated else Accent,
                contentColor = if (isConnected) TextPrimary else BgDark
            ),
            modifier = Modifier.fillMaxWidth()
        ) {
            if (isConnecting) {
                CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
            } else {
                Icon(Icons.Rounded.PowerSettingsNew, contentDescription = null, modifier = Modifier.size(20.dp))
            }
            Spacer(Modifier.width(10.dp))
            Text(
                when {
                    isConnecting -> "Подождите…"
                    retryStop -> "Повторить остановку"
                    isConnected -> "Отключить"
                    else -> "Подключить"
                },
                modifier = Modifier.padding(vertical = 7.dp),
                fontSize = 16.sp
            )
        }
        if (!settings.comssAiEnabled && !settings.incyEnabled) {
            Text("Включите Comss AI или выберите профиль INCY.", color = TextSecondary, fontSize = 14.sp)
        }
        Spacer(Modifier.height(24.dp))

        // Comss AI Card
        AppCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Comss AI (Smart DNS)", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = TextPrimary)
                    val dnsIps = ComssRepository.resolveDnsIps(nodes)
                    Text(
                        text = "DNS: ${dnsIps.joinToString(", ")}",
                        fontSize = 12.sp,
                        color = TextSecondary
                    )
                }
                IconButton(onClick = onRefreshNodes, enabled = !nodesLoading) {
                    if (nodesLoading) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = Accent)
                    } else {
                        Icon(Icons.Rounded.Refresh, contentDescription = "Обновить узлы", tint = Accent)
                    }
                }
                Switch(checked = settings.comssAiEnabled, onCheckedChange = onToggleComss)
            }

            if (nodes != null && nodes.nodes.isNotEmpty()) {
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    nodes.nodes.take(3).forEach { node ->
                        val color = if (node.up) AccentGreen else AccentRed
                        val place = node.google?.place?.takeIf { it.isNotBlank() } ?: if (node.up) "доступен" else "нет связи"
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(SurfaceElevated)
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = "${node.id} • $place",
                                fontSize = 13.sp,
                                color = color
                            )
                        }
                    }
                }
            }
            if (!nodesError.isNullOrBlank()) {
                Spacer(Modifier.height(6.dp))
                Text("Не удалось обновить узлы. $nodesError", fontSize = 13.sp, color = AccentAmber)
            }

            Spacer(Modifier.height(10.dp))
            OutlinedButton(
                onClick = onCheckComss,
                enabled = !checking,
                modifier = Modifier.fillMaxWidth()
            ) {
                if (checking) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = Accent)
                    Spacer(Modifier.width(8.dp))
                    Text("Проверка пинга, Gemini и ChatGPT...")
                } else {
                    Text("Проверить связь с Gemini и ChatGPT")
                }
            }
            if (diagnostics != null) {
                Spacer(Modifier.height(8.dp))
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    val pingText = diagnostics.pingMs?.let { "$it мс" } ?: "таймаут"
                    val pingColor = when {
                        diagnostics.pingMs == null -> AccentRed
                        diagnostics.pingMs < 250 -> AccentGreen
                        else -> AccentAmber
                    }
                    Text("Пинг (Google 204): $pingText", fontSize = 12.sp, color = pingColor)

                    val gl = diagnostics.googleGl ?: "?"
                    val geminiText = when {
                        diagnostics.geminiOk -> "Gemini / Google: $gl (Доступен)"
                        gl == "RU" -> "Gemini / Google: RU (Заблокирован по региону — выбери узел ИИ!)"
                        else -> "Gemini / Google: $gl (Недоступен)"
                    }
                    Text(
                        text = geminiText,
                        fontSize = 12.sp,
                        color = if (diagnostics.geminiOk) AccentGreen else AccentRed
                    )

                    if (!diagnostics.chatGptSummary.isNullOrBlank()) {
                        Text(
                            text = "ChatGPT: ${diagnostics.chatGptSummary}",
                            fontSize = 12.sp,
                            color = if (diagnostics.chatGptSummary.contains("loc=RU")) AccentAmber else AccentGreen
                        )
                    }
                    if (!diagnostics.error.isNullOrBlank()) {
                        Text(diagnostics.error, fontSize = 13.sp, color = AccentAmber)
                    }
                }
            }
        }

        Spacer(Modifier.height(12.dp))

        // INCY Card
        AppCard(onClick = onOpenProfiles) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Профиль INCY",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = TextPrimary
                    )
                    if (settings.incyEnabled && activeProfile != null) {
                        Text(
                            text = "${activeProfile.name} (${activeProfile.protocol.uppercase()})",
                            fontSize = 12.sp,
                            color = Accent,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (aiProxyProfile != null && aiProxyProfile.id != activeProfile.id) {
                            Text(
                                text = "Цепочка ИИ/Gemini → ${aiProxyProfile.name.trim()}",
                                fontSize = 12.sp,
                                color = AccentGreen,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        } else {
                            Text(
                                text = "${activeProfile.server}:${activeProfile.port}",
                                fontSize = 13.sp,
                                color = TextSecondary
                            )
                        }
                    } else if (!settings.incyEnabled) {
                        Text(
                            text = "Встроенный прокси выключен. Выбрать профиль",
                            fontSize = 12.sp,
                            color = AccentGreen
                        )
                    } else {
                        Text("Профиль не выбран — нажмите, чтобы добавить", fontSize = 12.sp, color = AccentAmber)
                    }
                }
                Switch(checked = settings.incyEnabled, onCheckedChange = onToggleIncy)
            }
        }

        if (isConnected) {
            Spacer(Modifier.height(12.dp))
            Text(
                text = when {
                    connectionState.activeMode == EngineMode.APATCH_TPROXY && !settings.incyEnabled ->
                        "Выборочный режим APatch. Можно использовать внешний VPN."
                    connectionState.activeMode == EngineMode.APATCH_TPROXY ->
                        "Трафик идёт через iptables TPROXY. Системный VPN-слот Android свободен."
                    else ->
                        "DualHop использует системный VPN Android."
                },
                fontSize = 12.sp,
                color = TextSecondary
            )
        }
    }
}

@Composable
private fun ProfilesTab(
    profiles: List<ProxyProfile>,
    selectedProfileId: String?,
    aiProxyProfileId: String?,
    pingMap: Map<String, Int?>,
    pingingAll: Boolean,
    sendHwid: Boolean,
    deviceHwid: () -> String,
    importing: Boolean,
    importStatus: String?,
    onToggleSendHwid: (Boolean) -> Unit,
    onCopyHwid: () -> Unit,
    onImportInput: (String) -> Unit,
    onReadClipboard: () -> String,
    onPingAll: (List<ProxyProfile>) -> Unit,
    onSelectProfile: (String) -> Unit,
    onSetAiProxyProfile: (String) -> Unit,
    onDeleteProfile: (String) -> Unit,
    onClearProfiles: () -> Unit
) {
    var inputText by remember { mutableStateOf("") }
    var searchQuery by remember { mutableStateOf("") }
    var activeFilter by remember { mutableIntStateOf(0) } // 0=Все, 1=LTE, 2=ИИ
    var sortByPing by remember { mutableStateOf(false) }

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
        if (sortByPing) {
            base.sortedBy { pingMap[it.id] ?: Int.MAX_VALUE }
        } else {
            base
        }
    }

    var confirmClear by remember { mutableStateOf(false) }
    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text("Удалить все профили?") },
            text = { Text("Чтобы восстановить профили, потребуется повторный импорт.") },
            confirmButton = {
                TextButton(onClick = { confirmClear = false; onClearProfiles() }) {
                    Text("Удалить все", color = AccentRed)
                }
            },
            dismissButton = { TextButton(onClick = { confirmClear = false }) { Text("Отмена") } }
        )
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item {
            Text("Профили", fontSize = 22.sp, fontWeight = FontWeight.SemiBold, color = TextPrimary)
            Text("Выберите основной сервер. Для второго узла нажмите «ИИ».",
                fontSize = 14.sp, color = TextSecondary, modifier = Modifier.padding(vertical = 8.dp))
        }
        item {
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
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.ContentPaste, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Вставить")
                    }
                    Button(
                        onClick = {
                            onImportInput(inputText)
                            inputText = ""
                        },
                        enabled = !importing && inputText.isNotBlank(),
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColors(containerColor = Accent, contentColor = BgDark)
                    ) {
                        if (importing) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = BgDark)
                        } else {
                            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Импорт")
                        }
                    }
                }
                if (!importStatus.isNullOrBlank()) {
                    Spacer(Modifier.height(8.dp))
                    Text(importStatus, fontSize = 12.sp, color = Accent)
                }
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Отправлять HWID серверу подписки", fontSize = 14.sp, color = TextPrimary)
                        Text("Только по HTTPS. Сервер получит идентификатор, модель и версию Android.",
                            fontSize = 13.sp, color = TextSecondary)
                        TextButton(onClick = onCopyHwid) {
                            Text(if (sendHwid) "Копировать HWID · ${deviceHwid()}" else "Копировать HWID")
                        }
                    }
                    Switch(checked = sendHwid, onCheckedChange = onToggleSendHwid)
                }
            }

            Spacer(Modifier.height(12.dp))

            if (profiles.isEmpty()) {
                Box(modifier = Modifier.fillMaxWidth().padding(top = 32.dp), contentAlignment = Alignment.Center) {
                    Text("Нет сохранённых профилей", color = TextSecondary)
                }
            } else {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Поиск: LTE, NL, DE...") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FilterChip(
                        selected = activeFilter == 0,
                        onClick = { activeFilter = 0 },
                        label = { Text("Все (${profiles.size})", fontSize = 13.sp) }
                    )
                    FilterChip(
                        selected = activeFilter == 1,
                        onClick = { activeFilter = 1 },
                        label = { Text("LTE", fontSize = 13.sp) }
                    )
                    FilterChip(
                        selected = activeFilter == 2,
                        onClick = { activeFilter = 2 },
                        label = { Text("ИИ", fontSize = 13.sp) }
                    )
                    FilterChip(
                        selected = sortByPing,
                        onClick = { sortByPing = !sortByPing },
                        label = { Text("Быстрые", fontSize = 13.sp) }
                    )
                    TextButton(
                        onClick = { onPingAll(filteredProfiles) },
                        enabled = !pingingAll
                    ) {
                        Text(if (pingingAll) "Пинг..." else "Пинг", fontSize = 13.sp, color = Accent)
                    }
                    TextButton(onClick = { confirmClear = true }) {
                        Text("Очистить", fontSize = 13.sp, color = AccentRed)
                    }
                }
                Spacer(Modifier.height(6.dp))
            }
        }
        if (profiles.isNotEmpty() && filteredProfiles.isEmpty()) {
            item { Text("Нет совпадений. Измените запрос или фильтр.", color = TextSecondary) }
        }
        items(filteredProfiles, key = { it.id }) { profile ->
            val selected = profile.id == selectedProfileId
            val isAiChain = profile.id == aiProxyProfileId
            val pingMs = pingMap[profile.id]
            val hasPing = pingMap.containsKey(profile.id)
            AppCard(
                borderColor = when {
                    selected -> Accent
                    isAiChain -> AccentGreen
                    else -> BorderSubtle
                },
                onClick = { onSelectProfile(profile.id) }
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (selected) {
                        Icon(
                            Icons.Rounded.CheckCircle,
                            contentDescription = null,
                            tint = Accent,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            profile.name,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                "${profile.protocol.uppercase()} • ${profile.server}:${profile.port}",
                                fontSize = 13.sp,
                                color = TextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            if (hasPing) {
                                val pColor = when {
                                    pingMs == null -> AccentRed
                                    pingMs < 150 -> AccentGreen
                                    pingMs < 350 -> AccentAmber
                                    else -> AccentRed
                                }
                                Text(
                                    text = pingMs?.let { "${it}ms" } ?: "—",
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = pColor
                                )
                            }
                        }
                    }
                    FilterChip(
                        enabled = !selected,
                        selected = isAiChain,
                        onClick = { onSetAiProxyProfile(profile.id) },
                        label = { Text("ИИ", fontSize = 13.sp) }
                    )
                    IconButton(onClick = { onDeleteProfile(profile.id) }) {
                        Icon(Icons.Rounded.Delete, contentDescription = "Удалить ${profile.name}", tint = TextSecondary)
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsTab(
    settings: AppSettings,
    rootAvailable: Boolean?,
    onUpdateSettings: (AppSettings) -> Unit,
    onShowConfig: () -> Unit,
    onClearLogs: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        var about by rememberSaveable { mutableStateOf(false) }
        if (about) AboutDialog { about = false }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("Настройки", modifier = Modifier.weight(1f), fontSize = 20.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
            TextButton(onClick = { about = true }) { Text("О приложении") }
        }

        AppCard {
            Text("Способ подключения", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = TextPrimary)
            Text(
                text = when (rootAvailable) {
                    true -> "APatch / Root обнаружен (uid=0)"
                    false -> "Root не выдан — доступен VpnService"
                    null -> "Доступ root не проверен"
                },
                fontSize = 13.sp,
                color = if (rootAvailable == true) AccentGreen else TextSecondary
            )
            Spacer(Modifier.height(6.dp))
            EngineMode.entries.forEach { mode ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onUpdateSettings(settings.copy(engineMode = mode)) }
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RadioButton(
                        selected = settings.engineMode == mode,
                        onClick = { onUpdateSettings(settings.copy(engineMode = mode)) }
                    )
                    Text(mode.label, fontSize = 13.sp, color = TextPrimary)
                }
            }
        }

        AppCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Блокировать QUIC (UDP/443) для ИИ", fontSize = 14.sp, color = TextPrimary)
                    Text("Приложения смогут использовать TCP вместо QUIC", fontSize = 13.sp, color = TextSecondary)
                }
                Switch(
                    checked = settings.blockQuicForAi,
                    onCheckedChange = { onUpdateSettings(settings.copy(blockQuicForAi = it)) }
                )
            }
            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Пускать Comss через INCY", fontSize = 14.sp, color = TextPrimary)
                    Text("Если выключено, подключение к узлам Comss идёт напрямую", fontSize = 13.sp, color = TextSecondary)
                }
                Switch(
                    checked = settings.routeComssViaProxy,
                    onCheckedChange = { onUpdateSettings(settings.copy(routeComssViaProxy = it)) }
                )
            }
        }

        AppCard {
            var domainDraft by rememberSaveable(settings.customAiDomains) {
                mutableStateOf(settings.customAiDomains)
            }
            Text("Домены ИИ через запятую или с новой строки", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = TextPrimary)
            Spacer(Modifier.height(6.dp))
            OutlinedTextField(
                value = domainDraft,
                onValueChange = { domainDraft = it },
                placeholder = { Text("midjourney.com, deepseek.com") },
                maxLines = 3,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(10.dp))
            if (domainDraft != settings.customAiDomains) {
                Button(onClick = { onUpdateSettings(settings.copy(customAiDomains = domainDraft)) }) {
                    Text("Применить домены")
                }
            }
            OutlinedButton(onClick = onShowConfig, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Rounded.Code, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Конфигурация sing-box")
            }
        }

        AppCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Подробный журнал", color = TextPrimary)
                    Text("Для диагностики. Изменение перезапустит активное соединение.",
                        fontSize = 13.sp, color = TextSecondary)
                }
                Switch(checked = settings.verboseLogs,
                    onCheckedChange = { onUpdateSettings(settings.copy(verboseLogs = it)) })
            }
            LogView(onClearLogs)
        }
    }
}

@Composable
private fun LogView(onClearLogs: () -> Unit) {
    val logs by ConnectionController.logs.collectAsState(initial = emptyList())
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically) {
        Text("Журнал (${logs.size})", color = TextPrimary)
        TextButton(onClick = onClearLogs) { Text("Очистить") }
    }
    LazyColumn(Modifier.fillMaxWidth().height(200.dp).background(BgDark).padding(8.dp)) {
        if (logs.isEmpty()) item { Text("Записей пока нет", color = TextSecondary) }
        items(logs.asReversed()) { line ->
            Text(line, fontFamily = FontFamily.Monospace, fontSize = 12.sp,
                lineHeight = 16.sp, color = TextSecondary)
        }
    }
}

@Composable
private fun AppCard(
    borderColor: Color = BorderSubtle,
    onClick: (() -> Unit)? = null,
    content: @Composable () -> Unit
) {
    val mod = if (onClick != null) {
        Modifier.fillMaxWidth().clickable(onClick = onClick)
    } else {
        Modifier.fillMaxWidth()
    }
    Card(
        modifier = mod,
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = SurfaceDark),
        border = if (borderColor == BorderSubtle) null else BorderStroke(1.dp, borderColor)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            content()
        }
    }
}
