package com.comssincy.app

import com.comssincy.app.data.ProfileParser
import com.comssincy.app.model.DeviceHwidInfo
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Base64

class ProfileParserTest {

    @Test
    fun parseVlessRealityUri() {
        val uri = "vless://11111111-2222-3333-4444-555555555555@example.com:443" +
            "?encryption=none&flow=xtls-rprx-vision&security=reality&sni=www.microsoft.com" +
            "&fp=chrome&pbk=PUBKEY123&sid=ab12&type=tcp#NL-Reality"
        val profile = ProfileParser.parseVless(uri)
        assertNotNull(profile)
        assertEquals("NL-Reality", profile!!.name)
        assertEquals("vless", profile.protocol)
        assertEquals("example.com", profile.server)
        assertEquals(443, profile.port)
        assertFalse(ProfileParser.isPlaceholderProfile(profile))

        val ob = Json.parseToJsonElement(profile.singBoxOutboundJson).jsonObject
        assertEquals("vless", ob["type"]?.jsonPrimitive?.content)
        assertEquals("xtls-rprx-vision", ob["flow"]?.jsonPrimitive?.content)
        val reality = ob["tls"]?.jsonObject?.get("reality")?.jsonObject
        assertEquals("PUBKEY123", reality?.get("public_key")?.jsonPrimitive?.content)
        assertEquals("ab12", reality?.get("short_id")?.jsonPrimitive?.content)
    }

    @Test
    fun parseVlessWithSpacesAndEmojiFragment() {
        val uri = "vless://11111111-2222-3333-4444-555555555555@example.com:443" +
            "?encryption=none&security=tls&sni=example.com&type=tcp#🇳🇱 NL | Fast Node 1"
        val profile = ProfileParser.parseVless(uri)
        assertNotNull(profile)
        assertEquals("🇳🇱 NL | Fast Node 1", profile!!.name)
        assertEquals("example.com", profile.server)
    }

    @Test
    fun parseVmessUri() {
        val vmessJson = """{"v":"2","ps":"DE-VMess","add":"de.example.com","port":"443","id":"aaaaaaaa-bbbb-cccc-dddd-eeeeeeeeeeee","aid":"0","scy":"auto","net":"ws","host":"de.example.com","path":"/ws","tls":"tls","sni":"de.example.com"}"""
        val b64 = Base64.getEncoder().encodeToString(vmessJson.toByteArray())
        val profile = ProfileParser.parseVmess("vmess://$b64")
        assertNotNull(profile)
        assertEquals("DE-VMess", profile!!.name)
        assertEquals("vmess", profile.protocol)
        assertEquals(443, profile.port)
    }

    @Test
    fun parseTrojanUri() {
        val profile = ProfileParser.parseTrojan("trojan://secretpass@tr.example.com:443?sni=tr.example.com#Trojan FI | 1")
        assertNotNull(profile)
        assertEquals("Trojan FI | 1", profile!!.name)
        assertEquals("trojan", profile.protocol)
    }

    @Test
    fun parseShadowsocksSip002() {
        val user = Base64.getEncoder().encodeToString("aes-256-gcm:pass123".toByteArray())
        val profile = ProfileParser.parseShadowsocks("ss://$user@ss.example.com:8388#SS Node")
        assertNotNull(profile)
        assertEquals("SS Node", profile!!.name)
        assertEquals("shadowsocks", profile.protocol)
        assertEquals(8388, profile.port)
    }

    @Test
    fun parseHysteria2Uri() {
        val profile = ProfileParser.parseHysteria2("hy2://pw123@hy.example.com:443?sni=hy.example.com&insecure=1#Hy2 EU | Fast")
        assertNotNull(profile)
        assertEquals("Hy2 EU | Fast", profile!!.name)
        assertEquals("hysteria2", profile.protocol)
    }

    @Test
    fun parseXrayJsonWithRemarksAndPlaceholderDetection() {
        val xrayJson = """
            [
              {
                "remarks": "Включите HWID",
                "outbounds": [
                  {
                    "tag": "proxy",
                    "protocol": "vless",
                    "settings": {
                      "vnext": [
                        {
                          "address": "0.0.0.0",
                          "port": 1,
                          "users": [{"id": "uuid-dummy"}]
                        }
                      ]
                    }
                  },
                  {"tag": "direct", "protocol": "freedom"}
                ]
              }
            ]
        """.trimIndent()
        val list = ProfileParser.parseTextOrJson(xrayJson)
        assertEquals(1, list.size)
        val p = list.first()
        assertEquals("Включите HWID", p.name)
        assertTrue(ProfileParser.isPlaceholderProfile(p))
    }

    @Test
    fun parseXrayJsonToSingBoxOutbound() {
        val xrayJson = """
            {
              "remarks": "INCY Reality",
              "outbounds": [
                {
                  "tag": "proxy",
                  "protocol": "vless",
                  "settings": {
                    "vnext": [
                      {
                        "address": "1.2.3.4",
                        "port": 443,
                        "users": [{"id": "uuid-test", "flow": "xtls-rprx-vision"}]
                      }
                    ]
                  },
                  "streamSettings": {
                    "network": "tcp",
                    "security": "reality",
                    "realitySettings": {
                      "serverName": "dl.google.com",
                      "fingerprint": "chrome",
                      "publicKey": "PK123",
                      "shortId": "ff00"
                    }
                  }
                },
                {"tag": "direct", "protocol": "freedom"}
              ]
            }
        """.trimIndent()
        val list = ProfileParser.parseTextOrJson(xrayJson)
        assertEquals(1, list.size)
        val p = list.first()
        assertEquals("INCY Reality", p.name)
        assertFalse(ProfileParser.isPlaceholderProfile(p))
        assertTrue(p.singBoxOutboundJson.contains("\"public_key\":\"PK123\""))
        assertTrue(p.singBoxOutboundJson.contains("\"tag\":\"proxy\""))
    }

    @Test
    fun buildSubscriptionHeadersIncludesGenuineHwidAndHonestUserAgent() {
        val withHwid = ProfileParser.buildSubscriptionHeaders(
            DeviceHwidInfo(hwid = "abc123def456", os = "Android", osVersion = "17", model = "Pixel 9")
        )
        assertEquals("DualHop/2.1", withHwid["User-Agent"])
        assertEquals("abc123def456", withHwid["x-hwid"])
        assertEquals("Android", withHwid["x-device-os"])
        assertEquals("17", withHwid["x-ver-os"])
        assertEquals("Pixel 9", withHwid["x-device-model"])

        val withoutHwid = ProfileParser.buildSubscriptionHeaders(null)
        assertEquals("DualHop/2.1", withoutHwid["User-Agent"])
        assertFalse(withoutHwid.containsKey("x-hwid"))
    }

    @Test
    fun parsesSubscriptionUserInfoAndTitle() {
        val stats = ProfileParser.parseSubscriptionUserInfo(
            "upload=1024; download=2048; total=10737418240; expire=1798761600"
        )
        assertEquals(1024L, stats.uploadBytes)
        assertEquals(2048L, stats.downloadBytes)
        assertEquals(10737418240L, stats.totalBytes)
        assertEquals(1798761600L, stats.expireEpochSec)

        assertEquals("MySub", ProfileParser.parseProfileTitle("MySub", "https://example.org/sub"))
        // "Тест" in UTF-8 base64 = 0KLQtdGB0YI=
        assertEquals("Тест", ProfileParser.parseProfileTitle("base64:0KLQtdGB0YI=", "https://example.org/sub"))
        assertEquals("example.org", ProfileParser.parseProfileTitle(null, "https://example.org/sub"))
    }

    @Test
    fun mergeProfilesPreservesIdsOnRefreshAndDeduplicatesManualImport() {
        val subUrl = "https://example.org/sub"
        val manual = com.comssincy.app.model.ProxyProfile(
            id = "m1", name = "Manual", protocol = "vless", server = "9.9.9.9", port = 443,
            rawUri = "vless://u@9.9.9.9:443#Manual", singBoxOutboundJson = "{}"
        )
        val oldHop1 = com.comssincy.app.model.ProxyProfile(
            id = "id-hop1", name = "NL", protocol = "vless", server = "1.1.1.2", port = 443,
            rawUri = "vless://u@1.1.1.2:443#NL", singBoxOutboundJson = "{}", subscriptionUrl = subUrl
        )
        val legacyHop2 = com.comssincy.app.model.ProxyProfile(
            id = "id-hop2", name = "DE", protocol = "vless", server = "1.1.1.3", port = 443,
            rawUri = "vless://u@1.1.1.3:443#DE", singBoxOutboundJson = "{}", subscriptionUrl = null
        )
        val stale = com.comssincy.app.model.ProxyProfile(
            id = "id-stale", name = "Old", protocol = "vless", server = "1.1.1.4", port = 443,
            rawUri = "vless://u@1.1.1.4:443#Old", singBoxOutboundJson = "{}", subscriptionUrl = subUrl
        )

        val incoming = listOf(
            oldHop1.copy(id = "new-1"),
            legacyHop2.copy(id = "new-2"),
            com.comssincy.app.model.ProxyProfile(
                id = "new-3", name = "FI", protocol = "vless", server = "1.1.1.5", port = 443,
                rawUri = "vless://u@1.1.1.5:443#FI", singBoxOutboundJson = "{}"
            )
        )
        val refreshed = ProfileParser.mergeProfiles(listOf(manual, oldHop1, legacyHop2, stale), incoming, subUrl)
        assertEquals(4, refreshed.size)
        assertTrue(refreshed.any { it.id == "m1" })
        assertTrue(refreshed.any { it.id == "id-hop1" && it.subscriptionUrl == subUrl })
        assertTrue(refreshed.any { it.id == "id-hop2" && it.subscriptionUrl == subUrl })
        assertTrue(refreshed.none { it.id == "id-stale" })
        assertTrue(refreshed.any { it.name == "FI" && it.subscriptionUrl == subUrl })

        // Manual duplicate paste should not add duplicates
        val dupManual = ProfileParser.mergeProfiles(refreshed, listOf(manual.copy(id = "dup")), null)
        assertEquals(4, dupManual.size)
    }

    @Test
    fun filtersPlaceholdersFromMixedXrayJsonArray() {
        val mixedJson = """
            [
              {
                "remarks": "Подписка активна",
                "outbounds": [
                  {
                    "tag": "proxy",
                    "protocol": "vless",
                    "settings": { "vnext": [{ "address": "0.0.0.0", "port": 1, "users": [{ "id": "dummy" }] }] }
                  }
                ]
              },
              {
                "remarks": "NL-Fast",
                "outbounds": [
                  {
                    "tag": "proxy",
                    "protocol": "vless",
                    "settings": { "vnext": [{ "address": "9.8.7.6", "port": 443, "users": [{ "id": "real-uuid" }] }] }
                  }
                ]
              }
            ]
        """.trimIndent()
        val parsed = ProfileParser.parseTextOrJson(mixedJson)
        val real = parsed.filterNot(ProfileParser::isPlaceholderProfile)
        assertEquals(2, parsed.size)
        assertEquals(1, real.size)
        assertEquals("NL-Fast", real.first().name)
        assertEquals("9.8.7.6", real.first().server)
    }

    @Test
    fun disambiguatesMultiOutboundXrayJsonNames() {
        val multiJson = """
            {
              "remarks": "Автовыбор | LTE",
              "outbounds": [
                {
                  "tag": "proxy",
                  "protocol": "vless",
                  "settings": { "vnext": [{ "address": "1.1.1.2", "port": 443, "users": [{ "id": "u1" }] }] },
                  "streamSettings": { "security": "tls", "tlsSettings": { "serverName": "nl.example.com" } }
                },
                {
                  "tag": "proxy",
                  "protocol": "vless",
                  "settings": { "vnext": [{ "address": "1.1.1.3", "port": 443, "users": [{ "id": "u2" }] }] },
                  "streamSettings": { "security": "tls", "tlsSettings": { "serverName": "de.example.com" } }
                },
                { "tag": "direct", "protocol": "freedom" }
              ]
            }
        """.trimIndent()
        val parsed = ProfileParser.parseTextOrJson(multiJson)
        assertEquals(2, parsed.size)
        assertEquals("Автовыбор | LTE (nl.example.com)", parsed[0].name)
        assertEquals("Автовыбор | LTE (de.example.com)", parsed[1].name)
    }
}
