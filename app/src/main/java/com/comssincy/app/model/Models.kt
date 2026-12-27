package com.comssincy.app.model

import androidx.compose.runtime.Immutable
import kotlinx.serialization.Serializable

@Serializable
enum class EngineMode(val label: String) {
    AUTO("Авто (APatch → VPN)"),
    APATCH_TPROXY("APatch Root (TPROXY)"),
    VPN_SERVICE("VpnService (без root)")
}

@Serializable
enum class BridgeMode(val label: String) {
    SELECTED_PRESETS("Выборочно (по правилам)"),
    ALL_TRAFFIC("Весь трафик (каскад)")
}

@Serializable
enum class DomainPreset(val label: String) {
    AI_GOOGLE("ИИ и Google"),
    MEDIA_SOCIAL("YouTube и соцсети")
}

@Serializable
enum class ThemeMode(val label: String) {
    SYSTEM("Как в системе"),
    DARK("Тёмная"),
    LIGHT("Светлая")
}

enum class TunnelStatus {
    DISCONNECTED,
    CONNECTING,
    CONNECTED,
    ERROR
}

@Immutable
data class ConnectionState(
    val status: TunnelStatus = TunnelStatus.DISCONNECTED,
    val activeMode: EngineMode? = null,
    val message: String = "Отключено",
    val connectedSinceEpochMs: Long? = null
)

@Immutable
@Serializable
data class ProxyProfile(
    val id: String,
    val name: String,
    val protocol: String,
    val server: String,
    val port: Int,
    val rawUri: String = "",
    val singBoxOutboundJson: String,
    val subscriptionUrl: String? = null
)

@Immutable
@Serializable
data class SavedSubscription(
    val url: String,
    val name: String = "",
    val updatedAt: Long = 0L,
    val uploadBytes: Long? = null,
    val downloadBytes: Long? = null,
    val totalBytes: Long? = null,
    val expireEpochSec: Long? = null
)

@Immutable
data class InstalledAppInfo(
    val packageName: String,
    val label: String,
    val uid: Int,
    val isRussian: Boolean
)

@Immutable
data class DeviceHwidInfo(
    val hwid: String,
    val os: String = "Android",
    val osVersion: String,
    val model: String
)

@Immutable
data class DiagnosticsResult(
    val pingMs: Long? = null,
    val googleGl: String? = null,
    val geminiOk: Boolean = false,
    val chatGptSummary: String? = null,
    val error: String? = null
)

@Immutable
@Serializable
data class AppSettings(
    val selectedProfileId: String? = null,
    val aiProxyProfileId: String? = null,
    val engineMode: EngineMode = EngineMode.AUTO,
    val bridgeMode: BridgeMode = BridgeMode.SELECTED_PRESETS,
    val bridgePresets: Set<DomainPreset> = setOf(DomainPreset.AI_GOOGLE),
    val blockQuicForAi: Boolean = true,
    val bypassRuApps: Boolean = false,
    val bypassRuDomains: Boolean = false,
    val excludedAppPackages: Set<String> = emptySet(),
    val customAiDomains: String = "",
    val sendHwid: Boolean = false,
    val verboseLogs: Boolean = false,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val dynamicColor: Boolean = false
)

@Immutable
data class AiDomainRules(
    val domains: List<String>,
    val domainSuffixes: List<String>
)
