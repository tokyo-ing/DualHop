package com.comssincy.app.core

import com.comssincy.app.data.ComssRepository
import com.comssincy.app.data.ProfileParser
import com.comssincy.app.model.AppSettings
import com.comssincy.app.model.ComssNodesResponse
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
        nodes: ComssNodesResponse?,
        activeMode: EngineMode,
        aiProxyProfile: ProxyProfile? = null
    ): String {
        val useProxy = settings.incyEnabled && profile != null && !ProfileParser.isPlaceholderProfile(profile)
        val useAiChain = useProxy &&
            aiProxyProfile != null &&
            aiProxyProfile.id != profile!!.id &&
            !ProfileParser.isPlaceholderProfile(aiProxyProfile)
        val comssEnabled = settings.comssAiEnabled
        val dnsIps = ComssRepository.resolveDnsIps(nodes)
        val allProxyIps = ComssRepository.resolveAllProxyIps(nodes)
        val aiRules = ComssRepository.buildDomainRules(nodes, settings.customAiDomains)
        val aiChainRules = ComssRepository.buildAiChainDomainRules(nodes, settings.customAiDomains)
        val useDirectComssDns = comssEnabled && !useAiChain && !(useProxy && settings.routeComssViaProxy)

        val config = buildJsonObject {
            put("log", buildJsonObject {
                put("level", if (settings.verboseLogs) "info" else "warn")
                put("timestamp", true)
            })

            put("dns", buildJsonObject {
                put("servers", buildJsonArray {
                    // Never emit "detour": "direct" — sing-box 1.14 rejects detour to an empty direct outbound.
                    // Use 77.88.8.8 (Yandex DNS) as dns-direct because it stays reachable on restricted LTE carriers.
                    add(buildJsonObject {
                        put("tag", "dns-direct")
                        put("type", "udp")
                        put("server", "77.88.8.8")
                    })
                    if (useDirectComssDns) {
                        add(buildJsonObject {
                            put("tag", "dns-comss")
                            put("type", "udp")
                            put("server", dnsIps.first())
                        })
                    }
                    if (useProxy) {
                        add(buildJsonObject {
                            put("tag", "dns-remote")
                            put("type", "https")
                            put("server", "1.1.1.1")
                            put("path", "/dns-query")
                            put("detour", "proxy")
                        })
                    }
                    if (useAiChain) {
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
                    if (useAiChain) {
                        add(buildJsonObject {
                            if (aiChainRules.domains.isNotEmpty()) {
                                put("domain", buildJsonArray {
                                    aiChainRules.domains.forEach { add(JsonPrimitive(it)) }
                                })
                            }
                            if (aiChainRules.domainSuffixes.isNotEmpty()) {
                                put("domain_suffix", buildJsonArray {
                                    aiChainRules.domainSuffixes.forEach { add(JsonPrimitive(it)) }
                                })
                            }
                            put("server", "dns-ai")
                            put("strategy", "ipv4_only")
                        })
                    } else if (useDirectComssDns) {
                        add(buildJsonObject {
                            if (aiRules.domains.isNotEmpty()) {
                                put("domain", buildJsonArray {
                                    aiRules.domains.forEach { add(JsonPrimitive(it)) }
                                })
                            }
                            if (aiRules.domainSuffixes.isNotEmpty()) {
                                put("domain_suffix", buildJsonArray {
                                    aiRules.domainSuffixes.forEach { add(JsonPrimitive(it)) }
                                })
                            }
                            put("server", "dns-comss")
                            put("strategy", "ipv4_only")
                        })
                    }
                })

                put("strategy", "ipv4_only")
                put("final", if (useProxy) "dns-remote" else "dns-direct")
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
                if (useAiChain) {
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

                    if ((comssEnabled || useAiChain) && settings.blockQuicForAi) {
                        val quicRules = if (useAiChain) aiChainRules else aiRules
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

                    if (useAiChain) {
                        add(buildJsonObject {
                            if (aiChainRules.domains.isNotEmpty()) {
                                put("domain", buildJsonArray {
                                    aiChainRules.domains.forEach { add(JsonPrimitive(it)) }
                                })
                            }
                            if (aiChainRules.domainSuffixes.isNotEmpty()) {
                                put("domain_suffix", buildJsonArray {
                                    aiChainRules.domainSuffixes.forEach { add(JsonPrimitive(it)) }
                                })
                            }
                            put("outbound", "ai-proxy")
                        })
                    } else if (useDirectComssDns) {
                        add(buildJsonObject {
                            if (aiRules.domains.isNotEmpty()) {
                                put("domain", buildJsonArray {
                                    aiRules.domains.forEach { add(JsonPrimitive(it)) }
                                })
                            }
                            if (aiRules.domainSuffixes.isNotEmpty()) {
                                put("domain_suffix", buildJsonArray {
                                    aiRules.domainSuffixes.forEach { add(JsonPrimitive(it)) }
                                })
                            }
                            put("action", "resolve")
                            put("server", "dns-comss")
                            put("strategy", "ipv4_only")
                        })
                        add(buildJsonObject {
                            if (aiRules.domains.isNotEmpty()) {
                                put("domain", buildJsonArray {
                                    aiRules.domains.forEach { add(JsonPrimitive(it)) }
                                })
                            }
                            if (aiRules.domainSuffixes.isNotEmpty()) {
                                put("domain_suffix", buildJsonArray {
                                    aiRules.domainSuffixes.forEach { add(JsonPrimitive(it)) }
                                })
                            }
                            put("outbound", "direct")
                        })
                        if (allProxyIps.isNotEmpty()) {
                            add(buildJsonObject {
                                put("ip_cidr", buildJsonArray {
                                    allProxyIps.forEach { ip ->
                                        add(JsonPrimitive(if (ip.contains("/")) ip else "$ip/32"))
                                    }
                                })
                                put("outbound", "direct")
                            })
                        }
                    }
                })
                put("final", if (useProxy) "proxy" else "direct")
            })
        }

        return prettyJson.encodeToString(JsonObject.serializer(), config)
    }
}
