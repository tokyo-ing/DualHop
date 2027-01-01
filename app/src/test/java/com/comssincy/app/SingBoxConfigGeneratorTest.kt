package com.comssincy.app

import com.comssincy.app.core.RootTProxyManager
import com.comssincy.app.core.SingBoxConfigGenerator
import com.comssincy.app.model.AppSettings
import com.comssincy.app.model.BridgeMode
import com.comssincy.app.model.DomainPreset
import com.comssincy.app.model.EngineMode
import com.comssincy.app.model.ProxyProfile
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SingBoxConfigGeneratorTest {
    private val hop1 = ProxyProfile(
        id = "hop1",
        name = "NL | LTE",
        protocol = "vless",
        server = "1.2.3.4",
        port = 443,
        singBoxOutboundJson = """{"type":"vless","tag":"proxy","server":"1.2.3.4","server_port":443,"uuid":"u1"}"""
    )

    private val hop2 = ProxyProfile(
        id = "hop2",
        name = "DE | AI",
        protocol = "vless",
        server = "5.6.7.8",
        port = 443,
        singBoxOutboundJson = """{"type":"vless","tag":"proxy","server":"5.6.7.8","server_port":443,"uuid":"u2"}"""
    )

    private val placeholder = ProxyProfile(
        id = "ph",
        name = "Placeholder",
        protocol = "vless",
        server = "0.0.0.0",
        port = 1,
        singBoxOutboundJson = """{"type":"vless","tag":"proxy","server":"0.0.0.0","server_port":1,"uuid":"dummy"}"""
    )

    @Test
    fun generatesSelectiveBridgeWithPresetsAndCustomDomains() {
        val raw = SingBoxConfigGenerator.generate(
            settings = AppSettings(
                bridgeMode = BridgeMode.SELECTED_PRESETS,
                bridgePresets = setOf(DomainPreset.AI_GOOGLE, DomainPreset.MEDIA_SOCIAL),
                customAiDomains = "deepseek.com, .midjourney.com",
                blockQuicForAi = true
            ),
            profile = hop1,
            activeMode = EngineMode.APATCH_TPROXY,
            aiProxyProfile = hop2
        )
        assertFalse("Must never emit detour to direct", raw.contains("\"detour\": \"direct\""))

        val obj = Json.parseToJsonElement(raw).jsonObject
        val outbounds = obj["outbounds"]!!.jsonArray.associateBy { it.jsonObject["tag"]!!.jsonPrimitive.content }
        assertEquals("proxy", outbounds["ai-proxy"]!!.jsonObject["detour"]!!.jsonPrimitive.content)

        val inbounds = obj["inbounds"]!!.jsonArray.map { it.jsonObject["type"]!!.jsonPrimitive.content }
        assertTrue(inbounds.contains("mixed"))
        assertTrue(inbounds.contains("tproxy"))

        val route = obj["route"]!!.jsonObject
        assertEquals(0x2000000, route["default_mark"]!!.jsonPrimitive.int)
        assertEquals("proxy", route["final"]!!.jsonPrimitive.content)
        val routeRules = route["rules"]!!.toString()
        assertTrue(routeRules.contains("\"action\":\"sniff\""))
        assertTrue(routeRules.contains("\"action\":\"hijack-dns\""))
        assertTrue(routeRules.contains("\"port\":853"))
        assertTrue(routeRules.contains("gemini.google.com"))
        assertTrue(routeRules.contains("youtube.com"))
        assertTrue(routeRules.contains("deepseek.com"))
        assertTrue(routeRules.contains("midjourney.com"))

        val dns = obj["dns"]!!.jsonObject
        assertEquals("dns-remote", dns["final"]!!.jsonPrimitive.content)
        val dnsServers = dns["servers"]!!.jsonArray.associateBy { it.jsonObject["tag"]!!.jsonPrimitive.content }
        assertEquals("ai-proxy", dnsServers["dns-ai"]!!.jsonObject["detour"]!!.jsonPrimitive.content)
        assertFalse("Must not emit legacy dns-comss", dnsServers.containsKey("dns-comss"))
    }

    @Test
    fun generatesFullCascadeBridgeMode() {
        val raw = SingBoxConfigGenerator.generate(
            settings = AppSettings(bridgeMode = BridgeMode.ALL_TRAFFIC, blockQuicForAi = false),
            profile = hop1,
            activeMode = EngineMode.APATCH_TPROXY,
            aiProxyProfile = hop2
        )
        val obj = Json.parseToJsonElement(raw).jsonObject
        assertEquals("ai-proxy", obj["route"]!!.jsonObject["final"]!!.jsonPrimitive.content)
        assertEquals("dns-ai", obj["dns"]!!.jsonObject["final"]!!.jsonPrimitive.content)
        assertEquals(0, obj["dns"]!!.jsonObject["rules"]!!.jsonArray.size)
        val routeRules = obj["route"]!!.jsonObject["rules"]!!.toString()
        assertFalse(routeRules.contains("\"port\":443"))
    }

    @Test
    fun generatesRuDirectBypassRulesForDnsAndRoute() {
        val raw = SingBoxConfigGenerator.generate(
            settings = AppSettings(bypassRuDomains = true, bridgeMode = BridgeMode.ALL_TRAFFIC),
            profile = hop1,
            activeMode = EngineMode.VPN_SERVICE,
            aiProxyProfile = hop2
        )
        val obj = Json.parseToJsonElement(raw).jsonObject
        assertFalse("VPN_SERVICE must not set default_mark", "default_mark" in obj["route"]!!.jsonObject)
        assertEquals("ipv4_only", obj["dns"]!!.jsonObject["strategy"]!!.jsonPrimitive.content)
        assertTrue(obj["dns"]!!.jsonObject["rules"]!!.jsonArray.all { "strategy" !in it.jsonObject })
        val dnsRule = obj["dns"]!!.jsonObject["rules"]!!.jsonArray.first().jsonObject
        assertEquals("dns-direct", dnsRule["server"]!!.jsonPrimitive.content)
        val dnsSuffixes = dnsRule["domain_suffix"]!!.jsonArray.map { it.jsonPrimitive.content }
        assertTrue(dnsSuffixes.containsAll(listOf("ru", "rf", "xn--p1ai", "su")))

        val routeRules = obj["route"]!!.jsonObject["rules"]!!.jsonArray
        val ruRoute = routeRules.first { it.jsonObject["domain_suffix"] != null }.jsonObject
        assertEquals("direct", ruRoute["outbound"]!!.jsonPrimitive.content)
    }

    @Test
    fun ignoresPlaceholderProfileAndVpnOmitsTproxy() {
        val raw = SingBoxConfigGenerator.generate(
            settings = AppSettings(),
            profile = placeholder,
            activeMode = EngineMode.VPN_SERVICE
        )
        val obj = Json.parseToJsonElement(raw).jsonObject
        val inbounds = obj["inbounds"]!!.jsonArray.map { it.jsonObject["type"]!!.jsonPrimitive.content }
        assertEquals(listOf("mixed"), inbounds)
        assertEquals("direct", obj["route"]!!.jsonObject["final"]!!.jsonPrimitive.content)
        assertEquals("dns-direct", obj["dns"]!!.jsonObject["final"]!!.jsonPrimitive.content)
    }

    @Test
    fun iptablesExcludesUidsAndInterceptsDnsBeforeLan() {
        val script = RootTProxyManager.buildIptablesStartScript(
            tproxyPort = 12345,
            excludedUids = listOf(10418, 10498)
        )
        val preGuard = script.indexOf("COMSS_INCY_PRE -m mark ! --mark")
        val prePort53 = script.indexOf("COMSS_INCY_PRE -p udp --dport 53")
        val preLan = script.indexOf("COMSS_INCY_PRE -d 192.168.0.0/16")
        assertTrue(preGuard in 0 until script.indexOf("-j TPROXY"))
        assertTrue(prePort53 in 0 until preLan)

        val outPort53 = script.indexOf("COMSS_INCY_OUT -p udp --dport 53")
        val outLan = script.indexOf("COMSS_INCY_OUT -d 192.168.0.0/16")
        assertTrue(outPort53 in 0 until outLan)

        assertTrue(script.contains("COMSS_INCY_FLT -m owner --uid-owner 10418 -j RETURN"))
        assertTrue(script.contains("COMSS_INCY_OUT -m owner --uid-owner 10418 -j RETURN"))
        assertTrue(script.contains("COMSS_INCY_OUT -m owner --uid-owner 10498 -j RETURN"))
        assertFalse(script.contains("ip route flush"))
        assertFalse(script.contains("ip rule del pref"))
    }

    @Test
    fun ipv6GuardPreservesExclusionsAndHasScopedCleanup() {
        val rules = RootTProxyManager.buildIptablesStartScript(12345, listOf(10418, 10418))
        val reject = rules.indexOf("DUALHOP_V6 -d 2000::/3 -j REJECT")
        assertTrue(rules.indexOf("DUALHOP_V6 -m mark --mark") in 0 until reject)
        assertTrue(rules.indexOf("DUALHOP_V6 -m owner --uid-owner 10418 -j RETURN") in 0 until reject)
        assertTrue(rules.indexOf("-I OUTPUT 1 -j DUALHOP_V6") > reject)
        val cleanup = RootTProxyManager.ipv6Cleanup()
        assertTrue(cleanup.indexOf("-D OUTPUT -j DUALHOP_V6") in 0 until cleanup.indexOf("-F DUALHOP_V6"))
        assertTrue(cleanup.contains("-X DUALHOP_V6"))
        assertFalse(cleanup.contains("-F OUTPUT"))
    }
}
