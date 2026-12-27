package com.comssincy.app.core

import com.comssincy.app.data.ProfileParser
import com.comssincy.app.data.RoutingRepository
import com.comssincy.app.model.AppSettings
import com.comssincy.app.model.BridgeMode
import com.comssincy.app.model.DomainPreset
import com.comssincy.app.model.EngineMode
import com.comssincy.app.model.ProxyProfile
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put

object SingBoxConfigGenerator {
    const val MIXED_PORT = 10808
    const val TPROXY_PORT = 12345

    // Android netd uses bits 0..19 (0x000fffff) for network routing.
    // Use high bits to avoid ENETUNREACH collisions with Android routing tables.
    const val ROUTING_MARK = 0x2000000 // 33554432
    const val TPROXY_MARK = 0x1000000  // 16777216

    private val prettyJson = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
    }

    fun generate(
        settings: AppSettings,
        profile: ProxyProfile?,
        activeMode: EngineMode,
        aiProxyProfile: ProxyProfile? = null
    ): String {
        val useProxy = profile != null && !ProfileParser.isPlaceholderProfile(profile)
        val useBridge = useProxy &&
            aiProxyProfile != null &&
            aiProxyProfile.id != profile!!.id &&
            !ProfileParser.isPlaceholderProfile(aiProxyProfile)
        val bridgeAllTraffic = useBridge && settings.bridgeMode == BridgeMode.ALL_TRAFFIC
        val bridgeRules = RoutingRepository.buildBridgeDomainRules(settings.bridgePresets, settings.customAiDomains)
        val hasBridgeDomains = bridgeRules.domains.isNotEmpty() || bridgeRules.domainSuffixes.isNotEmpty()
        val quicRules = if (hasBridgeDomains) bridgeRules
            else RoutingRepository.buildBridgeDomainRules(setOf(DomainPreset.AI_GOOGLE), "")

        val config = buildJsonObject {
            put("log", buildJsonObject {
                put("level", if (settings.verboseLogs) "info" else "warn")
                put("timestamp", true)
            })

            put("dns", buildJsonObject {
                put("servers", buildJsonArray {
                    // Never emit "detour": "direct" — sing-box 1.14 rejects detour to an empty direct outbound.
                    // 77.88.8.8 stays reachable on restricted LTE carriers.
                    add(buildJsonObject {
                        put("tag", "dns-direct")
                        put("type", "udp")
                        put("server", "77.88.8.8")
                    })
                    if (useProxy) {
                        add(buildJsonObject {
                            put("tag", "dns-remote")
                            put("type", "https")
                            put("server", "1.1.1.1")
                            put("path", "/dns-query")
                            put("detour", "proxy")
                        })
                    }
                    if (useBridge) {
                        add(buildJsonObject {
                            put("tag", "dns-ai")
                            put("type", "https")
                            put("server", "1.1.1.1")
                            put("path", "/dns-query")
                            put("detour", "ai-proxy")
                        })
                    }
                })

                put("rules", buildJsonArray {
                    if (settings.bypassRuDomains) {
                        add(buildJsonObject {
                            put("domain_suffix", buildJsonArray {
                                RoutingRepository.RU_DIRECT_SUFFIXES.forEach { add(JsonPrimitive(it)) }
                            })
                            put("server", "dns-direct")
                            put("strategy", "ipv4_only")
                        })
                    }
                    if (useBridge && !bridgeAllTraffic && hasBridgeDomains) {
                        add(buildJsonObject {
                            if (bridgeRules.domains.isNotEmpty()) {
                                put("domain", buildJsonArray {
                                    bridgeRules.domains.forEach { add(JsonPrimitive(it)) }
                                })
                            }
                            if (bridgeRules.domainSuffixes.isNotEmpty()) {
                                put("domain_suffix", buildJsonArray {
                                    bridgeRules.domainSuffixes.forEach { add(JsonPrimitive(it)) }
                                })
                            }
                            put("server", "dns-ai")
                            put("strategy", "ipv4_only")
                        })
                    }
                })

                put("strategy", "ipv4_only")
                put("final", when {
                    bridgeAllTraffic -> "dns-ai"
                    useProxy -> "dns-remote"
                    else -> "dns-direct"
                })
            })

            put("inbounds", buildJsonArray {
                add(buildJsonObject {
                    put("type", "mixed")
                    put("tag", "mixed-in")
                    put("listen", "127.0.0.1")
                    put("listen_port", MIXED_PORT)
                })
                if (activeMode == EngineMode.APATCH_TPROXY) {
                    add(buildJsonObject {
                        put("type", "tproxy")
                        put("tag", "tproxy-in")
                        put("listen", "::")
                        put("listen_port", TPROXY_PORT)
                    })
                }
            })

            put("outbounds", buildJsonArray {
                if (useProxy) {
                    val parsedOutbound = Json.parseToJsonElement(profile!!.singBoxOutboundJson).jsonObject
                    val withProxyTag = buildJsonObject {
                        parsedOutbound.forEach { (k, v) -> put(k, v) }
                        put("tag", "proxy")
                    }
                    add(withProxyTag)
                }
                if (useBridge) {
                    val parsedAi = Json.parseToJsonElement(aiProxyProfile!!.singBoxOutboundJson).jsonObject
                    val withChain = buildJsonObject {
                        parsedAi.forEach { (k, v) -> put(k, v) }
                        put("tag", "ai-proxy")
                        put("detour", "proxy")
                    }
                    add(withChain)
                }
                add(buildJsonObject {
                    put("type", "direct")
                    put("tag", "direct")
                })
            })

            put("route", buildJsonObject {
                // VpnService excludes our UID via Builder, and runs without root.
                if (activeMode == EngineMode.APATCH_TPROXY) put("default_mark", ROUTING_MARK)
                put("default_domain_resolver", "dns-direct")
                put("rules", buildJsonArray {
                    add(buildJsonObject { put("action", "sniff") })
                    add(buildJsonObject {
                        put("protocol", "dns")
                        put("action", "hijack-dns")
                    })
                    add(buildJsonObject {
                        put("port", 853)
                        put("action", "reject")
                    })
                    add(buildJsonObject {
                        put("ip_is_private", true)
                        put("outbound", "direct")
                    })

                    if (settings.bypassRuDomains) {
                        add(buildJsonObject {
                            put("domain_suffix", buildJsonArray {
                                RoutingRepository.RU_DIRECT_SUFFIXES.forEach { add(JsonPrimitive(it)) }
                            })
                            put("outbound", "direct")
                        })
                    }

                    if (useProxy && settings.blockQuicForAi &&
                        (quicRules.domains.isNotEmpty() || quicRules.domainSuffixes.isNotEmpty())
                    ) {
                        add(buildJsonObject {
                            put("network", "udp")
                            put("port", 443)
                            if (quicRules.domains.isNotEmpty()) {
                                put("domain", buildJsonArray {
                                    quicRules.domains.forEach { add(JsonPrimitive(it)) }
                                })
                            }
                            if (quicRules.domainSuffixes.isNotEmpty()) {
                                put("domain_suffix", buildJsonArray {
                                    quicRules.domainSuffixes.forEach { add(JsonPrimitive(it)) }
                                })
                            }
                            put("action", "reject")
                        })
                    }

                    if (useBridge && !bridgeAllTraffic && hasBridgeDomains) {
                        add(buildJsonObject {
                            if (bridgeRules.domains.isNotEmpty()) {
                                put("domain", buildJsonArray {
                                    bridgeRules.domains.forEach { add(JsonPrimitive(it)) }
                                })
                            }
                            if (bridgeRules.domainSuffixes.isNotEmpty()) {
                                put("domain_suffix", buildJsonArray {
                                    bridgeRules.domainSuffixes.forEach { add(JsonPrimitive(it)) }
                                })
                            }
                            put("outbound", "ai-proxy")
                        })
                    }
                })
                put("final", when {
                    bridgeAllTraffic -> "ai-proxy"
                    useProxy -> "proxy"
                    else -> "direct"
                })
            })
        }

        return prettyJson.encodeToString(JsonObject.serializer(), config)
    }
}
