package com.comssincy.app.core

import com.comssincy.app.model.ProxyProfile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.net.InetSocketAddress
import java.net.Socket
import java.util.concurrent.ConcurrentHashMap

object ProfilePinger {
    suspend fun pingProfileTcp(profile: ProxyProfile, timeoutMs: Int = 2500): Int? =
        withContext(Dispatchers.IO) {
            runCatching {
                val start = System.nanoTime()
                Socket().use { socket ->
                    socket.connect(InetSocketAddress(profile.server, profile.port), timeoutMs)
                }
                ((System.nanoTime() - start) / 1_000_000L).toInt().coerceAtLeast(1)
            }.getOrNull()
        }

    suspend fun pingAll(
        profiles: List<ProxyProfile>,
        onUpdate: (Map<String, Int?>) -> Unit
    ) = coroutineScope {
        val semaphore = Semaphore(12)
        val results = ConcurrentHashMap<String, Int?>()
        profiles.map { profile ->
            async(Dispatchers.IO) {
                semaphore.withPermit {
                    val ms = pingProfileTcp(profile)
                    results[profile.id] = ms
                    onUpdate(results.toMap())
                }
            }
        }.awaitAll()
    }
}
