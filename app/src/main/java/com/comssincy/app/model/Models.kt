package com.comssincy.app.model

import kotlinx.serialization.Serializable

@Serializable
enum class EngineMode(val label: String) {
    AUTO("Авто (APatch → VPN)"),
    APATCH_TPROXY("APatch Root (TPROXY)"),
    VPN_SERVICE("VpnService (без root)")
}

enum class TunnelStatus {
    DISCONNECTED,
    CONNECTING,
    CONNECTED,
    ERROR
}

data class ConnectionState(
    val status: TunnelStatus = TunnelStatus.DISCONNECTED,
    val activeMode: EngineMode? = null,
    val message: String = "Отключено"
)

@Serializable
data class ProxyProfile(
    val id: String,
    val name: String,
    val protocol: String,
    val server: String,
    val port: Int,
    val rawUri: String = "",
    val singBoxOutboundJson: String
)

@Serializable
data class ComssGoogleStatus(
    val state: String = "",
    val place: String = "",
    val at: Long = 0
)

@Serializable
data class ComssNode(
    val id: String,
    val up: Boolean = false,
    val rx: Double = 0.0,
    val tx: Double = 0.0,
    val conns: Int = 0,
    val weight: Double = 0.0,
    val google: ComssGoogleStatus? = null
)

@Serializable
data class ComssNodesResponse(
    val version: Int = 1,
    val updated: Long = 0,
    val nodes: List<ComssNode> = emptyList(),
    val nrpt: List<String> = emptyList(),
    val nrpt2: List<String> = emptyList(),
    val dns: List<String> = emptyList()
)

data class DeviceHwidInfo(
    val hwid: String,
    val os: String = "Android",
    val osVersion: String,
    val model: String
)

data class DiagnosticsResult(
    val pingMs: Long? = null,
    val googleGl: String? = null,
    val geminiOk: Boolean = false,
    val chatGptSummary: String? = null,
    val error: String? = null
)

@Serializable
data class AppSettings(
    val comssAiEnabled: Boolean = true,
    val incyEnabled: Boolean = false,
    val selectedProfileId: String? = null,
    val aiProxyProfileId: String? = null,
    val engineMode: EngineMode = EngineMode.AUTO,
    val blockQuicForAi: Boolean = true,
    val routeComssViaProxy: Boolean = false,
    val customAiDomains: String = "",
    val sendHwid: Boolean = false,
    val verboseLogs: Boolean = false
)

data class AiDomainRules(
    val domains: List<String>,
    val domainSuffixes: List<String>
)
