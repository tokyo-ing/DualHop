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
import java.net.Proxy
import java.net.Socket

object ProfilePinger {
    suspend fun pingProfileTcp(
        profile: ProxyProfile,
        timeoutMs: Int = 2500,
        socksProxyPort: Int? = null
    ): Int? = withContext(Dispatchers.IO) {
        runCatching {
            val start = System.nanoTime()
            if (socksProxyPort != null) {
                val proxy = Proxy(Proxy.Type.SOCKS, InetSocketAddress("127.0.0.1", socksProxyPort))
                Socket(proxy).use { socket ->
                    socket.connect(InetSocketAddress.createUnresolved(profile.server, profile.port), timeoutMs)
                }
            } else {
                Socket().use { socket ->
                    socket.connect(InetSocketAddress(profile.server, profile.port), timeoutMs)
                }
            }
            ((System.nanoTime() - start) / 1_000_000L).toInt().coerceAtLeast(1)
        }.getOrNull()
    }

    suspend fun pingAll(
        profiles: List<ProxyProfile>,
        socksProxyPort: Int? = null,
        onUpdate: (Map<String, Int?>) -> Unit
    ) = coroutineScope {
        val semaphore = Semaphore(12)
        // Children resume on the caller's dispatcher. Serialize snapshots even on a pool.
        val results = mutableMapOf<String, Int?>()
        profiles.map { profile ->
            async {
                val ms = semaphore.withPermit {
                    pingProfileTcp(profile, socksProxyPort = socksProxyPort)
                }
                synchronized(results) {
                    results[profile.id] = ms
                    if (results.size % 4 == 0) onUpdate(results.toMap())
                }
            }
        }.awaitAll()
        onUpdate(results.toMap())
    }
}
