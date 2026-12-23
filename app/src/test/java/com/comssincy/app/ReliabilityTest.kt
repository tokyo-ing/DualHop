package com.comssincy.app

import com.comssincy.app.core.ProfilePinger
import com.comssincy.app.core.RootTProxyManager
import com.comssincy.app.core.SingBoxConfigGenerator
import com.comssincy.app.data.ComssRepository
import com.comssincy.app.data.SettingsStore
import com.comssincy.app.data.ProfileParser
import okhttp3.HttpUrl.Companion.toHttpUrl
import com.comssincy.app.model.AppSettings
import com.comssincy.app.model.ComssNodesResponse
import com.comssincy.app.model.EngineMode
import com.comssincy.app.model.ProxyProfile
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.flow.first
import com.comssincy.app.core.ConnectionController
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.*
import org.junit.Test
import java.net.ServerSocket
import java.net.InetAddress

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
            assertTrue(updates.zipWithNext().all { (a,b) -> b.keys.containsAll(a.keys) })
        }
    }

    @Test fun cacheExpiresAndHandlesClockRollback() {
        assertFalse(SettingsStore.isFresh(0, 10))
        assertFalse(SettingsStore.isFresh(20, 10))
        assertTrue(SettingsStore.isFresh(10, 3600009))
        assertFalse(SettingsStore.isFresh(10, 3600010))
    }

    @Test fun vpnDoesNotRequestRootRoutingMark() {
        val config = SingBoxConfigGenerator.generate(AppSettings(), null, null, EngineMode.VPN_SERVICE)
        assertFalse("default_mark" in Json.parseToJsonElement(config).jsonObject.getValue("route").jsonObject)
    }

    @Test fun logsAreQuietUnlessRequested() {
        for (mode in listOf(EngineMode.VPN_SERVICE, EngineMode.APATCH_TPROXY)) {
            for (verbose in listOf(false, true)) {
                val config = SingBoxConfigGenerator.generate(AppSettings(verboseLogs = verbose), null, null, mode)
                val log = Json.parseToJsonElement(config).jsonObject.getValue("log").jsonObject
                assertEquals(if (verbose) "info" else "warn", log.getValue("level").jsonPrimitive.content)
            }
        }
    }

    @Test fun nodeAddressesAreCanonicalAndDeduplicated() {
        val invalid = listOf("127.0.0.1 ;", "256.0.0.1", "01.2.3.4", "1.2.3", "host")
        val nodes = ComssNodesResponse(dns = invalid)
        assertEquals(ComssRepository.FALLBACK_DNS_IPS, ComssRepository.resolveDnsIps(nodes))
        assertEquals(listOf("1.2.3.4"), ComssRepository.resolveDnsIps(
            nodes.copy(dns = invalid + listOf(" 1.2.3.4 ", "1.2.3.4"))))
    }

    @Test(expected = IllegalArgumentException::class)
    fun invalidDestinationCannotReachRootScript() {
        RootTProxyManager.buildIptablesStartScript(1234, true, listOf("not an IP"), emptyList(), true)
    }

    @Test fun routingDoesNotClearSharedTablesOrDeleteByPriorityAlone() {
        val script = RootTProxyManager.buildIptablesStartScript(1234, true, emptyList(), emptyList(), true)
        assertFalse(script.contains("ip route flush"))
        assertFalse(script.contains("ip rule del pref"))
        assertTrue(script.contains("ip rule add fwmark"))
        val guard = script.indexOf("COMSS_INCY_PRE -m mark ! --mark")
        assertTrue(guard >= 0 && guard < script.indexOf("-j TPROXY"))
    }
}
