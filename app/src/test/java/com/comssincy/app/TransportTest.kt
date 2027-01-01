package com.comssincy.app

import com.comssincy.app.data.ProfileParser
import kotlinx.coroutines.runBlocking
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Base64

class TransportTest {
    private val id = "11111111-2222-3333-4444-555555555555"
    private val base = "vless://$id@example.org:443"

    @Test
    fun unknownTypesNeverBecomeTcp() {
        for (type in listOf("xHTTP", "splithttp", "kcp", "mkcp", "unknown")) {
            assertTrue(ProfileParser.parseTextOrJson("$base?type=$type").isEmpty())
            assertTrue(ProfileParser.parseTextOrJson("trojan://fake@example.org:443?type=$type").isEmpty())
        }
    }

    @Test
    fun mixedSubscriptionCountsSkippedEntries() = runBlocking {
        val raw = "$base?type=xhttp\n$base?type=ws\n$base"
        val result = ProfileParser.importDetailed(Base64.getEncoder().encodeToString(raw.toByteArray())).getOrThrow()
        assertEquals(2, result.profiles.size)
        assertEquals(1, result.skippedTransports)
    }

    @Test
    fun unsupportedVmessExplainsFailureWithoutEchoingInput() = runBlocking {
        val vmess = """{"add":"example.org","port":443,"id":"$id","net":"mkcp"}"""
        val result = ProfileParser.importDetailed("vmess://" + Base64.getEncoder().encodeToString(vmess.toByteArray()))
        val message = result.exceptionOrNull()?.message.orEmpty()
        assertTrue(message.contains("Неподдерживаемый транспорт"))
        assertTrue(id !in message)
    }

    @Test
    fun xrayRejectsOnlyIncompatibleOutbound() = runBlocking {
        fun outbound(net: String) = """{"protocol":"vless","settings":{"vnext":[{"address":"example.org",
            "port":443,"users":[{"id":"$id"}]}]},"streamSettings":{"network":"$net"}}"""
        val raw = """{"outbounds":[${outbound("xhttp")},${outbound("grpc")}]}"""
        val result = ProfileParser.importDetailed(raw).getOrThrow()
        assertEquals(1, result.skippedTransports)
        assertTrue(result.profiles.single().singBoxOutboundJson.contains("grpc"))
    }

    @Test
    fun subscriptionLimitChecksDecodedBytes() {
        "  ok  ".toResponseBody().use { assertEquals("ok", ProfileParser.readSubscription(it)) }
        val bytes = ByteArray(ProfileParser.MAX_SUBSCRIPTION_BYTES.toInt() + 1)
        bytes.toResponseBody().use { body ->
            val failure = runCatching { ProfileParser.readSubscription(body) }.exceptionOrNull()
            assertTrue(failure is IllegalArgumentException)
        }
    }
}
