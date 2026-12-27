package com.comssincy.app

import com.comssincy.app.core.ConnectionController
import com.comssincy.app.core.ProfilePinger
import com.comssincy.app.core.RootTProxyManager
import com.comssincy.app.core.SingBoxConfigGenerator
import com.comssincy.app.data.ProfileParser
import com.comssincy.app.data.RoutingRepository
import com.comssincy.app.model.AppSettings
import com.comssincy.app.model.EngineMode
import com.comssincy.app.model.ProxyProfile
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.InetAddress
import java.net.ServerSocket
import kotlin.concurrent.thread

class ReliabilityTest {
    @Test fun logSnapshotsAreBoundedAndIndependent() = runBlocking {
        ConnectionController.clearLogs()
        repeat(300) { ConnectionController.appendLog("line-$it") }
        val snapshot = ConnectionController.logs.first()
        assertEquals(250, snapshot.size)
        assertTrue(snapshot.first().endsWith("line-50"))
        ConnectionController.clearLogs()
        assertTrue(ConnectionController.logs.first().isEmpty())
        assertTrue(snapshot.last().endsWith("line-299"))
    }

    @Test fun identifierIsOptInAndLimitedToSameHttpsOrigin() {
        assertFalse(AppSettings().sendHwid)
        val url = "https://example.org/sub".toHttpUrl()
        assertTrue(ProfileParser.canSendHwid(url, "https://example.org/next".toHttpUrl()))
        assertFalse(ProfileParser.canSendHwid(url, "https://other.example.org/sub".toHttpUrl()))
        assertFalse(ProfileParser.canSendHwid(url, "https://example.org:8443/sub".toHttpUrl()))
        assertFalse(ProfileParser.canSendHwid(url, "http://example.org/sub".toHttpUrl()))
        val plain = "http://example.org/sub".toHttpUrl()
        assertFalse(ProfileParser.canSendHwid(plain, plain))
    }

    @Test fun failedPingsRemainInFinalSnapshot() = runBlocking {
        ServerSocket(0, 4, InetAddress.getByName("127.0.0.1")).use { server ->
            val good = ProxyProfile("ok", "local", "test", "127.0.0.1", server.localPort, singBoxOutboundJson = "{}")
            val profiles = (1..9).map { good.copy(id = it.toString(), port = -1) } + good
            val updates = mutableListOf<Map<String, Int?>>()
            ProfilePinger.pingAll(profiles) { updates.add(it) }
            assertEquals(profiles.map { it.id }.toSet(), updates.last().keys)
            assertNotNull(updates.last()["ok"])
            assertNull(updates.last()["1"])
            assertTrue(updates.zipWithNext().all { (a, b) -> b.keys.containsAll(a.keys) })
        }
    }

    @Test fun chainedSocks5PingSucceedsThroughLocalProxyStub() = runBlocking {
        ServerSocket(0, 1, InetAddress.getByName("127.0.0.1")).use { socks ->
            val worker = thread(isDaemon = true) {
                socks.accept().use { client ->
                    val input = client.getInputStream()
                    val output = client.getOutputStream()
                    // Greeting: VER=5, NMETHODS, METHODS
                    val ver = input.read()
                    val nMethods = input.read()
                    if (ver == 5 && nMethods > 0) input.readNBytes(nMethods)
                    output.write(byteArrayOf(5, 0))
                    output.flush()
                    // CONNECT request (ATYP=3 domain)
                    input.readNBytes(4)
                    val hostLen = input.read()
                    input.readNBytes(hostLen + 2)
                    // Reply: succeeded, IPv4 0.0.0.0:0
                    output.write(byteArrayOf(5, 0, 0, 1, 0, 0, 0, 0, 0, 0))
                    output.flush()
                }
            }
            val target = ProxyProfile("t", "Remote", "vless", "example.invalid", 443, singBoxOutboundJson = "{}")
            val ms = ProfilePinger.pingProfileTcp(target, timeoutMs = 2000, socksProxyPort = socks.localPort)
            worker.join(2000)
            assertNotNull(ms)
        }
    }

    @Test fun vpnDoesNotRequestRootRoutingMark() {
        val config = SingBoxConfigGenerator.generate(AppSettings(), null, EngineMode.VPN_SERVICE)
        assertFalse("default_mark" in Json.parseToJsonElement(config).jsonObject.getValue("route").jsonObject)
    }

    @Test fun logsAreQuietUnlessRequested() {
        for (mode in listOf(EngineMode.VPN_SERVICE, EngineMode.APATCH_TPROXY)) {
            for (verbose in listOf(false, true)) {
                val config = SingBoxConfigGenerator.generate(AppSettings(verboseLogs = verbose), null, mode)
                val log = Json.parseToJsonElement(config).jsonObject.getValue("log").jsonObject
                assertEquals(if (verbose) "info" else "warn", log.getValue("level").jsonPrimitive.content)
            }
        }
    }

    @Test fun parsesGoogleCountryFromLiveTermsMarkup() {
        val ruHtml = """<a role="button">Country version:</a> Russia</p>"""
        val deHtml = """<a role="button">Country version:</a> Germany</p>"""
        val wrappedHtml = """<span>Country version:</span> <span>United Kingdom</span>"""
        assertEquals("RU", RoutingRepository.parseGoogleCountry(ruHtml))
        assertEquals("Germany", RoutingRepository.parseGoogleCountry(deHtml))
        assertEquals("United Kingdom", RoutingRepository.parseGoogleCountry(wrappedHtml))
        assertNull(RoutingRepository.parseGoogleCountry("<html>no country here</html>"))
    }

    @Test fun identifiesRussianAppsCorrectlyAndExcludesSelf() {
        assertTrue(RoutingRepository.isRussianApp("ru.sberbankmobile"))
        assertTrue(RoutingRepository.isRussianApp("ru.gosuslugi.android"))
        assertTrue(RoutingRepository.isRussianApp("com.idamob.tinkoff.android"))
        assertTrue(RoutingRepository.isRussianApp("com.yandex.browser"))
        assertTrue(RoutingRepository.isRussianApp("com.vkontakte.android"))
        assertFalse(RoutingRepository.isRussianApp("com.google.android.apps.bard"))
        assertFalse(RoutingRepository.isRussianApp("com.openai.chatgpt"))
        assertFalse(RoutingRepository.isRussianApp("com.comssincy.app"))
    }

    private val compatJson = Json { ignoreUnknownKeys = true }

    @Test fun legacySettingsJsonDecodesWithSafeDefaults() {
        val legacy = """{"comssAiEnabled":true,"incyEnabled":true,"routeComssViaProxy":false,"selectedProfileId":"p1"}"""
        val decoded = compatJson.decodeFromString(AppSettings.serializer(), legacy)
        assertEquals("p1", decoded.selectedProfileId)
        assertEquals(com.comssincy.app.model.ThemeMode.SYSTEM, decoded.themeMode)
        assertFalse(decoded.dynamicColor)
        assertFalse(decoded.sendHwid)
    }

    @Test fun routingDoesNotClearSharedTablesOrDeleteByPriorityAlone() {
        val script = RootTProxyManager.buildIptablesStartScript(1234, emptyList())
        assertFalse(script.contains("ip route flush"))
        assertFalse(script.contains("ip rule del pref"))
        assertTrue(script.contains("ip rule add fwmark"))
        val guard = script.indexOf("COMSS_INCY_PRE -m mark ! --mark")
        assertTrue(guard >= 0 && guard < script.indexOf("-j TPROXY"))
    }
}
