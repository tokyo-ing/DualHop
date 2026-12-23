package com.comssincy.app.ui

import androidx.compose.animation.animateColorAsState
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.List
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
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
    logs: List<String>,
    lastConfigJson: String,
    importStatus: String?,
    importing: Boolean,
    deviceHwid: String,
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
    var selectedTab by remember { mutableIntStateOf(0) }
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
                        selectedIconColor = AccentCyan,
                        selectedTextColor = AccentCyan,
                        indicatorColor = AccentCyan.copy(alpha = 0.14f),
                        unselectedIconColor = TextSecondary,
                        unselectedTextColor = TextSecondary
                    )
                )
                NavigationBarItem(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    icon = { Icon(Icons.Rounded.List, contentDescription = null) },
                    label = { Text("Профили") },
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = AccentCyan,
                        selectedTextColor = AccentCyan,
                        indicatorColor = AccentCyan.copy(alpha = 0.14f),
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
                        selectedIconColor = AccentCyan,
                        selectedTextColor = AccentCyan,
                        indicatorColor = AccentCyan.copy(alpha = 0.14f),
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
                    onToggleIncy = { onUpdateSettings(settings.copy(incyEnabled = it)) },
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
                    logs = logs,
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
                        fontSize = 11.sp,
                        color = AccentCyan
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { showConfigPreview = false }) {
                    Text("Закрыть", color = AccentCyan)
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
    val isConnecting = connectionState.status == TunnelStatus.CONNECTING

    val buttonColor by animateColorAsState(
        targetValue = when (connectionState.status) {
            TunnelStatus.CONNECTED -> AccentGreen
            TunnelStatus.CONNECTING -> AccentAmber
            TunnelStatus.ERROR -> AccentRed
            TunnelStatus.DISCONNECTED -> AccentCyan
        },
        label = "connectBtnColor"
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text("Comss AI + INCY", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
                Text("Гибридный клиент • sing-box 1.14", fontSize = 12.sp, color = TextSecondary)
            }
            ModeBadge(rootAvailable = rootAvailable, activeMode = connectionState.activeMode)
        }

        Spacer(Modifier.height(28.dp))

        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(164.dp)
                .clip(CircleShape)
                .background(buttonColor.copy(alpha = 0.12f))
                .clickable(enabled = !isConnecting, onClick = onToggleConnection)
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(124.dp)
                    .clip(CircleShape)
                    .background(buttonColor.copy(alpha = 0.22f))
            ) {
                if (isConnecting) {
                    CircularProgressIndicator(color = buttonColor, strokeWidth = 3.dp)
                } else {
                    Icon(
                        imageVector = Icons.Rounded.PowerSettingsNew,
                        contentDescription = "Подключить",
                        tint = buttonColor,
                        modifier = Modifier.size(56.dp)
                    )
                }
            }
        }

        Spacer(Modifier.height(14.dp))
        Text(
            text = when (connectionState.status) {
                TunnelStatus.CONNECTED -> "Подключено"
                TunnelStatus.CONNECTING -> "Подключение..."
                TunnelStatus.ERROR -> "Ошибка"
                TunnelStatus.DISCONNECTED -> "Отключено"
            },
            fontSize = 18.sp,
            fontWeight = FontWeight.SemiBold,
            color = buttonColor
        )
        Text(
            text = connectionState.message,
            fontSize = 12.sp,
            color = TextSecondary,
            modifier = Modifier.padding(top = 4.dp)
        )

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
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = AccentCyan)
                    } else {
                        Icon(Icons.Rounded.Refresh, contentDescription = "Обновить узлы", tint = AccentCyan)
                    }
                }
                Switch(checked = settings.comssAiEnabled, onCheckedChange = onToggleComss)
            }

            if (nodes != null && nodes.nodes.isNotEmpty()) {
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    nodes.nodes.take(3).forEach { node ->
                        val color = if (node.up) AccentGreen else AccentRed
                        val place = node.google?.place?.takeIf { it.isNotBlank() } ?: if (node.up) "online" else "down"
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(SurfaceElevated)
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = "${node.id} • $place",
                                fontSize = 11.sp,
                                color = color
                            )
                        }
                    }
                }
            } else if (!nodesError.isNullOrBlank()) {
                Spacer(Modifier.height(6.dp))
                Text("Офлайн fallback: $nodesError", fontSize = 11.sp, color = AccentAmber)
            }

            Spacer(Modifier.height(10.dp))
            OutlinedButton(
                onClick = onCheckComss,
                enabled = !checking,
                modifier = Modifier.fillMaxWidth()
            ) {
                if (checking) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = AccentCyan)
                    Spacer(Modifier.width(8.dp))
                    Text("Проверка пинга, Gemini и ChatGPT...")
                } else {
                    Text("Пинг + проверка Gemini и ChatGPT")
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
                        Text(diagnostics.error, fontSize = 11.sp, color = AccentAmber)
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
                        text = if (settings.incyEnabled) "INCY (Встроенный прокси)" else "Совместно с внешним INCY",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = TextPrimary
                    )
                    if (settings.incyEnabled && activeProfile != null) {
                        Text(
                            text = "${activeProfile.name} (${activeProfile.protocol.uppercase()})",
                            fontSize = 12.sp,
                            color = AccentCyan,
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
                                fontSize = 11.sp,
                                color = TextSecondary
                            )
                        }
                    } else if (!settings.incyEnabled) {
                        Text(
                            text = "APatch Split: Comss AI работает поверх официального приложения INCY",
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
                        "APatch Split: перехватываются только DNS (53) и узлы Comss AI. Официальный INCY (tun0) работает без конфликтов."
                    connectionState.activeMode == EngineMode.APATCH_TPROXY ->
                        "Трафик идёт через iptables TPROXY. Системный VPN-слот Android свободен."
                    else ->
                        "Трафик идёт через один общий VpnService (hev-socks5-tunnel)."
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
    deviceHwid: String,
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

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(vertical = 16.dp)
    ) {
        Text("Профили INCY", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
        Text(
            "Поддержка vless:// (Reality), vmess://, trojan://, ss://, hy2://, URL подписок и Xray/sing-box JSON",
            fontSize = 12.sp,
            color = TextSecondary,
            modifier = Modifier.padding(top = 2.dp, bottom = 12.dp)
        )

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
                    colors = ButtonDefaults.buttonColors(containerColor = AccentCyan, contentColor = BgDark)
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
                Text(importStatus, fontSize = 12.sp, color = AccentCyan)
            }
            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f).clickable(onClick = onCopyHwid)) {
                    Text("Отправлять HWID при импорте подписки", fontSize = 13.sp, color = TextPrimary)
                    Text(
                        text = if (deviceHwid.isNotBlank()) "HWID: $deviceHwid (нажми, чтобы скопировать)" else "HWID недоступен",
                        fontSize = 11.sp,
                        color = TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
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
                    label = { Text("Все (${profiles.size})", fontSize = 11.sp) }
                )
                FilterChip(
                    selected = activeFilter == 1,
                    onClick = { activeFilter = 1 },
                    label = { Text("LTE", fontSize = 11.sp) }
                )
                FilterChip(
                    selected = activeFilter == 2,
                    onClick = { activeFilter = 2 },
                    label = { Text("ИИ", fontSize = 11.sp) }
                )
                FilterChip(
                    selected = sortByPing,
                    onClick = { sortByPing = !sortByPing },
                    label = { Text("Быстрые", fontSize = 11.sp) }
                )
                TextButton(
                    onClick = { onPingAll(filteredProfiles) },
                    enabled = !pingingAll
                ) {
                    Text(if (pingingAll) "Пинг..." else "Пинг", fontSize = 11.sp, color = AccentCyan)
                }
                TextButton(onClick = onClearProfiles) {
                    Text("Очистить", fontSize = 11.sp, color = AccentRed)
                }
            }
            Spacer(Modifier.height(6.dp))
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                items(filteredProfiles, key = { it.id }) { profile ->
                    val selected = profile.id == selectedProfileId
                    val isAiChain = profile.id == aiProxyProfileId
                    val pingMs = pingMap[profile.id]
                    val hasPing = pingMap.containsKey(profile.id)
                    AppCard(
                        borderColor = when {
                            selected -> AccentCyan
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
                                    tint = AccentCyan,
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
                                        fontSize = 11.sp,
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
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = pColor
                                        )
                                    }
                                }
                            }
                            FilterChip(
                                selected = isAiChain,
                                onClick = { onSetAiProxyProfile(profile.id) },
                                label = { Text("ИИ", fontSize = 11.sp) }
                            )
                            IconButton(onClick = { onDeleteProfile(profile.id) }) {
                                Icon(Icons.Rounded.Delete, contentDescription = "Удалить", tint = TextSecondary)
                            }
                        }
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
    logs: List<String>,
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
        Text("Настройки и логи", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = TextPrimary)

        AppCard {
            Text("Режим перехвата трафика", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = TextPrimary)
            Text(
                text = when (rootAvailable) {
                    true -> "APatch / Root обнаружен (uid=0)"
                    false -> "Root не выдан — доступен VpnService"
                    null -> "Проверка root..."
                },
                fontSize = 11.sp,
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
                    Text("Заставляет браузер и приложения идти через стабильный TCP/TLS", fontSize = 11.sp, color = TextSecondary)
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
                    Text("Выкл. = ИИ идёт напрямую на SNI-прокси Comss без двойного крюка", fontSize = 11.sp, color = TextSecondary)
                }
                Switch(
                    checked = settings.routeComssViaProxy,
                    onCheckedChange = { onUpdateSettings(settings.copy(routeComssViaProxy = it)) }
                )
            }
        }

        AppCard {
            Text("Доп. домены ИИ (через запятую или строку)", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = TextPrimary)
            Spacer(Modifier.height(6.dp))
            OutlinedTextField(
                value = settings.customAiDomains,
                onValueChange = { onUpdateSettings(settings.copy(customAiDomains = it)) },
                placeholder = { Text("midjourney.com, deepseek.com") },
                maxLines = 3,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(10.dp))
            OutlinedButton(onClick = onShowConfig, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Rounded.Code, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Показать сгенерированный sing-box JSON")
            }
        }

        AppCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Журнал (${logs.size})", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = TextPrimary)
                TextButton(onClick = onClearLogs) {
                    Text("Очистить", color = AccentCyan, fontSize = 12.sp)
                }
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(180.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(BgDark)
                    .padding(8.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                Text(
                    text = if (logs.isEmpty()) "Логов пока нет." else logs.joinToString("\n"),
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.sp,
                    color = TextSecondary
                )
            }
        }
    }
}

@Composable
private fun ModeBadge(rootAvailable: Boolean?, activeMode: EngineMode?) {
    val label = when {
        activeMode == EngineMode.APATCH_TPROXY -> "TPROXY"
        activeMode == EngineMode.VPN_SERVICE -> "VPN"
        rootAvailable == true -> "APATCH OK"
        rootAvailable == false -> "VPN ONLY"
        else -> "..."
    }
    val color = when {
        activeMode == EngineMode.APATCH_TPROXY || rootAvailable == true -> AccentGreen
        activeMode == EngineMode.VPN_SERVICE -> AccentCyan
        else -> AccentAmber
    }
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(20.dp))
            .background(color.copy(alpha = 0.14f))
            .padding(horizontal = 10.dp, vertical = 5.dp)
    ) {
        Text(label, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = color)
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
        border = BorderStroke(1.dp, borderColor)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            content()
        }
    }
}
