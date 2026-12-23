package com.comssincy.app

import com.comssincy.app.core.RootTProxyManager
import com.comssincy.app.core.SingBoxConfigGenerator
import com.comssincy.app.model.AppSettings
import com.comssincy.app.model.ComssNodesResponse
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
    private val sampleProfile = ProxyProfile(
        id = "1",
        name = "Test",
        protocol = "vless",
        server = "1.2.3.4",
        port = 443,
        singBoxOutboundJson = """{"type":"vless","tag":"proxy","server":"1.2.3.4","server_port":443,"uuid":"test-uuid"}"""
    )

    private val placeholderProfile = ProxyProfile(
        id = "2",
        name = "Включите HWID",
        protocol = "vless",
        server = "0.0.0.0",
        port = 1,
        singBoxOutboundJson = """{"type":"vless","tag":"proxy","server":"0.0.0.0","server_port":1,"uuid":"dummy"}"""
    )

    private val sampleNodes = ComssNodesResponse(
        nrpt = listOf("generativelanguage.googleapis.com", ".lmstudio.ai"),
        nrpt2 = listOf("antigravity.google"),
        dns = listOf("85.137.94.105", "80.74.27.193")
    )

    @Test
    fun generatesApatchTproxyWithComssAndIncy() {
        val raw = SingBoxConfigGenerator.generate(
            settings = AppSettings(comssAiEnabled = true, incyEnabled = true, blockQuicForAi = true),
            profile = sampleProfile,
            nodes = sampleNodes,
            activeMode = EngineMode.APATCH_TPROXY
        )
        assertFalse("Must never emit detour to direct", raw.contains("\"detour\": \"direct\""))

        val obj = Json.parseToJsonElement(raw).jsonObject
        val inbounds = obj["inbounds"]!!.jsonArray.map { it.jsonObject["type"]!!.jsonPrimitive.content }
        assertTrue(inbounds.contains("mixed"))
        assertTrue(inbounds.contains("tproxy"))

        val route = obj["route"]!!.jsonObject
        assertEquals(0x2000000, route["default_mark"]!!.jsonPrimitive.int)
        assertEquals("proxy", route["final"]!!.jsonPrimitive.content)

        val rulesJson = route["rules"]!!.toString()
        assertTrue(rulesJson.contains("\"action\":\"sniff\""))
        assertTrue(rulesJson.contains("\"action\":\"hijack-dns\""))
        assertTrue(rulesJson.contains("\"port\":853"))
        assertTrue(rulesJson.contains("\"action\":\"reject\""))
        assertTrue(rulesJson.contains("85.137.94.105/32"))
        assertTrue(rulesJson.contains("45.114.60.100/32"))

        val dns = obj["dns"]!!.jsonObject
        assertEquals("dns-remote", dns["final"]!!.jsonPrimitive.content)
        val dnsRules = dns["rules"]!!.toString()
        assertTrue(dnsRules.contains("dns-comss"))
        assertTrue(dnsRules.contains("chatgpt.com"))
        assertFalse("claude.ai is REFUSED by 85.137.94.105 and must not be routed to dns-comss", dnsRules.contains("claude.ai"))
        assertTrue(dnsRules.contains("ipv4_only"))
    }

    @Test
    fun generatesComssOnlySplitConfigWithDirectDnsFinal() {
        val raw = SingBoxConfigGenerator.generate(
            settings = AppSettings(comssAiEnabled = true, incyEnabled = true),
            profile = placeholderProfile,
            nodes = sampleNodes,
            activeMode = EngineMode.APATCH_TPROXY
        )
        assertFalse("Must never emit detour to direct", raw.contains("\"detour\": \"direct\""))
        assertFalse("Must not emit dns-doh blocked on LTE", raw.contains("dns.comss.one"))

        val obj = Json.parseToJsonElement(raw).jsonObject
        assertEquals("direct", obj["route"]!!.jsonObject["final"]!!.jsonPrimitive.content)
        assertEquals("dns-direct", obj["dns"]!!.jsonObject["final"]!!.jsonPrimitive.content)
        assertEquals(0x2000000, obj["route"]!!.jsonObject["default_mark"]!!.jsonPrimitive.int)
    }

    @Test
    fun generatesVpnServiceOnlyMode() {
        val raw = SingBoxConfigGenerator.generate(
            settings = AppSettings(comssAiEnabled = true, incyEnabled = false),
            profile = sampleProfile,
            nodes = sampleNodes,
            activeMode = EngineMode.VPN_SERVICE
        )
        val obj = Json.parseToJsonElement(raw).jsonObject
        val inbounds = obj["inbounds"]!!.jsonArray.map { it.jsonObject["type"]!!.jsonPrimitive.content }
        assertTrue(inbounds.contains("mixed"))
        assertFalse(inbounds.contains("tproxy"))
        assertEquals("direct", obj["route"]!!.jsonObject["final"]!!.jsonPrimitive.content)
        assertEquals("dns-direct", obj["dns"]!!.jsonObject["final"]!!.jsonPrimitive.content)
    }

    @Test
    fun generatesAiChainConfigForGeminiWithDetourAndNoUdpComssTimeout() {
        val aiNode = ProxyProfile(
            id = "ai-de",
            name = "🇩🇪Германия|🤖ИИ",
            protocol = "vless",
            server = "5.6.7.8",
            port = 443,
            singBoxOutboundJson = """{"type":"vless","tag":"proxy","server":"5.6.7.8","server_port":443,"uuid":"ai-uuid"}"""
        )
        val raw = SingBoxConfigGenerator.generate(
            settings = AppSettings(comssAiEnabled = true, incyEnabled = true, routeComssViaProxy = true),
            profile = sampleProfile,
            nodes = sampleNodes,
            activeMode = EngineMode.APATCH_TPROXY,
            aiProxyProfile = aiNode
        )
        val obj = Json.parseToJsonElement(raw).jsonObject
        val outbounds = obj["outbounds"]!!.jsonArray.associateBy { it.jsonObject["tag"]!!.jsonPrimitive.content }
        assertTrue(outbounds.containsKey("proxy"))
        assertTrue(outbounds.containsKey("ai-proxy"))
        assertEquals("proxy", outbounds["ai-proxy"]!!.jsonObject["detour"]!!.jsonPrimitive.content)

        val dnsServers = obj["dns"]!!.jsonObject["servers"]!!.jsonArray.associateBy { it.jsonObject["tag"]!!.jsonPrimitive.content }
        assertTrue(dnsServers.containsKey("dns-ai"))
        assertFalse("Must not emit UDP dns-comss over proxy when chaining AI", dnsServers.containsKey("dns-comss"))
        assertEquals("ai-proxy", dnsServers["dns-ai"]!!.jsonObject["detour"]!!.jsonPrimitive.content)
        assertEquals("ipv4_only", obj["dns"]!!.jsonObject["strategy"]!!.jsonPrimitive.content)

        val rulesJson = obj["route"]!!.jsonObject["rules"]!!.toString()
        assertTrue(rulesJson.contains("gemini.google.com"))
        assertTrue(rulesJson.contains("ai-proxy"))
    }

    @Test
    fun routeComssViaProxyWithoutChainSkipsUdpDnsComss() {
        val raw = SingBoxConfigGenerator.generate(
            settings = AppSettings(comssAiEnabled = true, incyEnabled = true, routeComssViaProxy = true),
            profile = sampleProfile,
            nodes = sampleNodes,
            activeMode = EngineMode.APATCH_TPROXY
        )
        val obj = Json.parseToJsonElement(raw).jsonObject
        val dnsServers = obj["dns"]!!.jsonObject["servers"]!!.jsonArray.associateBy { it.jsonObject["tag"]!!.jsonPrimitive.content }
        assertFalse("Must not route UDP dns-comss through proxy", dnsServers.containsKey("dns-comss"))
        assertTrue(dnsServers.containsKey("dns-remote"))
    }

    @Test
    fun iptablesSplitModeDirectInterceptsProxyIpsAfterPort53BeforeLan() {
        val script = RootTProxyManager.buildIptablesStartScript(
            tproxyPort = 12345,
            splitMode = true,
            proxyIps = listOf("85.137.94.105", "80.74.27.193"),
            excludedUids = listOf(10418, 10498),
            blockQuicForAi = true,
            interceptProxyIps = true
        )
        val prePort53Idx = script.indexOf("COMSS_INCY_PRE -p udp --dport 53")
        val preLanIdx = script.indexOf("COMSS_INCY_PRE -d 192.168.0.0/16")
        assertTrue(prePort53Idx in 0 until preLanIdx)

        val outPort53Idx = script.indexOf("COMSS_INCY_OUT -p udp --dport 53")
        val outLanIdx = script.indexOf("COMSS_INCY_OUT -d 192.168.0.0/16")
        assertTrue(outPort53Idx in 0 until outLanIdx)

        assertTrue(script.contains("COMSS_INCY_OUT -d 85.137.94.105 -p tcp -j MARK"))
        assertTrue(script.contains("COMSS_INCY_PRE -d 85.137.94.105 -p tcp -j TPROXY"))
        assertTrue(script.contains("COMSS_INCY_OUT -m owner --uid-owner 10418 -j RETURN"))
    }

    @Test
    fun iptablesSplitModeViaExternalIncySkipsProxyIpIntercept() {
        val script = RootTProxyManager.buildIptablesStartScript(
            tproxyPort = 12345,
            splitMode = true,
            proxyIps = listOf("85.137.94.105", "80.74.27.193"),
            excludedUids = listOf(10418, 10498),
            blockQuicForAi = true,
            interceptProxyIps = false
        )
        val outPort53Idx = script.indexOf("COMSS_INCY_OUT -p udp --dport 53")
        val outLanIdx = script.indexOf("COMSS_INCY_OUT -d 192.168.0.0/16")
        assertTrue(outPort53Idx in 0 until outLanIdx)

        assertFalse(script.contains("COMSS_INCY_OUT -d 85.137.94.105 -p tcp -j MARK"))
        assertFalse(script.contains("COMSS_INCY_PRE -d 85.137.94.105 -p tcp -j TPROXY"))
    }
}
