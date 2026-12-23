package com.comssincy.app.data

import com.comssincy.app.model.AiDomainRules
import com.comssincy.app.model.ComssNodesResponse
import com.comssincy.app.model.DiagnosticsResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.InetSocketAddress
import java.net.Proxy
import java.util.concurrent.TimeUnit

object ComssRepository {
    const val NODES_URL = "https://ai.comss.one/nodes.json"
    const val DOH_HOST = "dns.comss.one"
    val FALLBACK_DNS_IPS = listOf("85.137.94.105", "80.74.27.193")
    val EXTRA_SNI_PROXY_IPS = listOf("45.114.60.100")

    // Empirically verified zones served by 85.137.94.105 without DNS REFUSED.
    val CORE_AI_SUFFIXES = listOf(
        "chatgpt.com",
        "openai.com",
        "oaistatic.com",
        "oaiusercontent.com",
        "cursor.com",
        "cursor.sh",
        "lmstudio.ai",
        "lmstudio.com",
        "anythingllm.com",
        "useanything.com"
    )

    // Full domain list routed through the AI/Gemini second-hop chain (e.g. Germany|ИИ -> GL=DE).
    // Includes google.com, googleapis.com, clients6.google.com, gstatic.com so the Gemini Android app
    // sees a consistent non-RU region across every single API call.
    val GEMINI_AND_AI_PROXY_SUFFIXES = listOf(
        "gemini.google.com",
        "bard.google.com",
        "aistudio.google.com",
        "notebooklm.google.com",
        "labs.google",
        "google.com",
        "googleapis.com",
        "gstatic.com",
        "clients6.google.com",
        "antigravity.google",
        "chatgpt.com",
        "openai.com",
        "oaistatic.com",
        "oaiusercontent.com",
        "claude.ai",
        "anthropic.com",
        "grok.com",
        "x.ai",
        "perplexity.ai",
        "copilot.microsoft.com",
        "cursor.com",
        "cursor.sh",
        "lmstudio.ai",
        "lmstudio.com",
        "anythingllm.com",
        "useanything.com"
    )

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    private val client = OkHttpClient.Builder()
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(8, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    private fun clientFor(useLocalProxy: Boolean): OkHttpClient {
        return if (useLocalProxy) {
            client.newBuilder()
                .proxy(Proxy(Proxy.Type.HTTP, InetSocketAddress("127.0.0.1", 10808)))
                .build()
        } else {
            client
        }
    }

    suspend fun fetchNodes(): Result<ComssNodesResponse> = withContext(Dispatchers.IO) {
        runCatching {
            val request = Request.Builder()
                .url(NODES_URL)
                .header("User-Agent", "ComssIncyAndroid/1.0")
                .build()
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    error("HTTP ${response.code} при загрузке nodes.json")
                }
                val body = response.body?.string() ?: error("Пустой ответ от nodes.json")
                json.decodeFromString<ComssNodesResponse>(body)
            }
        }
    }

    suspend fun runFullDiagnostics(useLocalProxy: Boolean = false): DiagnosticsResult = withContext(Dispatchers.IO) {
        val http = clientFor(useLocalProxy)
        val errors = mutableListOf<String>()

        // 1. Real tunnel HTTP ping (gstatic generate_204)
        val pingMs = runCatching {
            val start = System.nanoTime()
            val req = Request.Builder()
                .url("https://www.gstatic.com/generate_204")
                .header("User-Agent", "ComssIncyAndroid/1.0")
                .build()
            http.newCall(req).execute().use { resp ->
                if (resp.code !in 200..299) error("HTTP ${resp.code}")
            }
            (System.nanoTime() - start) / 1_000_000L
        }.onFailure { errors.add("Пинг: ${it.message}") }.getOrNull()

        // 2. Google country version via policies.google.com/terms (uses google.com, so it follows ai-proxy!)
        val googleGl = runCatching {
            val req = Request.Builder()
                .url("https://policies.google.com/terms?hl=en")
                .header("User-Agent", "Mozilla/5.0 (Linux; Android 15) AppleWebKit/537.36 Chrome/131.0.0.0 Mobile Safari/537.36")
                .build()
            http.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                val raw = Regex("Country version:</[^>]+>\\s*<[^>]+>([^<]+)<", RegexOption.IGNORE_CASE)
                    .find(body)?.groupValues?.getOrNull(1)?.trim()
                    ?: Regex("Country version:\\s*([^<\\n]{2,30})", RegexOption.IGNORE_CASE)
                        .find(body)?.groupValues?.getOrNull(1)?.trim()
                    ?: Regex("Country version:[\\s\\S]{0,120}?>([A-Z][a-z]+(?:\\s+[A-Z][a-z]+)*)<")
                        .find(body)?.groupValues?.getOrNull(1)?.trim()
                if (raw != null && raw.contains("Russia", ignoreCase = true)) "RU" else raw
            }
        }.getOrNull()

        // 3. Gemini real availability check (API region + Web app redirect check)
        val apiOk = runCatching {
            val req = Request.Builder()
                .url("https://generativelanguage.googleapis.com/v1beta/models")
                .build()
            http.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                // Missing API key returns 400/403 PERMISSION_DENIED — that's OK as long as NOT location-blocked!
                !body.contains("User location is not supported", ignoreCase = true) &&
                    (resp.code in 200..499)
            }
        }.getOrDefault(false)

        val webOk = runCatching {
            val req = Request.Builder()
                .url("https://gemini.google.com/app")
                .header("User-Agent", "Mozilla/5.0 (Linux; Android 15) AppleWebKit/537.36 Chrome/131.0.0.0 Mobile Safari/537.36")
                .build()
            http.newCall(req).execute().use { resp ->
                val finalUrl = resp.request.url.toString()
                val body = resp.body?.string().orEmpty()
                resp.isSuccessful &&
                    !finalUrl.contains("unsupported", ignoreCase = true) &&
                    !finalUrl.contains("/faq", ignoreCase = true) &&
                    !body.contains("isn't currently supported in your country", ignoreCase = true) &&
                    !body.contains("недоступен в вашей стране", ignoreCase = true) &&
                    body.contains("WIZ_global_data")
            }
        }.getOrDefault(false)

        val geminiRegionOk = apiOk && webOk && (googleGl == null || googleGl != "RU")

        // 4. ChatGPT trace
        val chatGpt = runCatching {
            val req = Request.Builder()
                .url("https://chatgpt.com/cdn-cgi/trace")
                .header("User-Agent", "ComssIncyAndroid/1.0")
                .build()
            http.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) error("HTTP ${resp.code}")
                val body = resp.body?.string().orEmpty()
                val map = body.lineSequence()
                    .mapNotNull { line ->
                        val idx = line.indexOf('=')
                        if (idx <= 0) null else line.substring(0, idx) to line.substring(idx + 1)
                    }.toMap()
                "loc=${map["loc"] ?: "?"} • ip=${map["ip"] ?: "?"} • colo=${map["colo"] ?: "?"}"
            }
        }.onFailure { errors.add("ChatGPT: ${it.message}") }.getOrNull()

        DiagnosticsResult(
            pingMs = pingMs,
            googleGl = googleGl,
            geminiOk = geminiRegionOk,
            chatGptSummary = chatGpt,
            error = if (errors.isEmpty()) null else errors.joinToString("; ")
        )
    }

    fun buildDomainRules(
        nodes: ComssNodesResponse?,
        customDomainsRaw: String
    ): AiDomainRules {
        val exact = linkedSetOf<String>()
        val suffixes = linkedSetOf<String>()

        CORE_AI_SUFFIXES.forEach { suffixes.add(it.lowercase()) }

        val dynamic = (nodes?.nrpt.orEmpty() + nodes?.nrpt2.orEmpty())
        for (entry in dynamic) {
            val cleaned = entry.trim().lowercase()
            if (cleaned.isEmpty()) continue
            if (cleaned.startsWith(".")) {
                val suffix = cleaned.removePrefix(".")
                if (suffix.isNotEmpty()) suffixes.add(suffix)
            } else {
                exact.add(cleaned)
            }
        }

        appendCustomDomains(customDomainsRaw, suffixes)
        exact.removeAll(suffixes)

        return AiDomainRules(
            domains = exact.toList().sorted(),
            domainSuffixes = suffixes.toList().sorted()
        )
    }

    fun buildAiChainDomainRules(
        nodes: ComssNodesResponse?,
        customDomainsRaw: String
    ): AiDomainRules {
        val exact = linkedSetOf<String>()
        val suffixes = linkedSetOf<String>()

        GEMINI_AND_AI_PROXY_SUFFIXES.forEach { suffixes.add(it.lowercase()) }
        val dynamic = (nodes?.nrpt.orEmpty() + nodes?.nrpt2.orEmpty())
        for (entry in dynamic) {
            val cleaned = entry.trim().lowercase()
            if (cleaned.isEmpty()) continue
            if (cleaned.startsWith(".")) {
                val s = cleaned.removePrefix(".")
                if (s.isNotEmpty()) suffixes.add(s)
            } else {
                exact.add(cleaned)
            }
        }

        appendCustomDomains(customDomainsRaw, suffixes)
        exact.removeAll(suffixes)

        return AiDomainRules(
            domains = exact.toList().sorted(),
            domainSuffixes = suffixes.toList().sorted()
        )
    }

    private fun appendCustomDomains(raw: String, suffixes: MutableSet<String>) {
        raw.split(',', '\n', ';', ' ')
            .map { it.trim().lowercase() }
            .filter { it.isNotEmpty() }
            .forEach { entry ->
                val s = entry.removePrefix(".")
                if (s.isNotEmpty()) suffixes.add(s)
            }
    }

    internal fun isIpv4(value: String): Boolean {
        val parts = value.split('.')
        return parts.size == 4 && parts.all {
            it.length in 1..3 && it.toIntOrNull() in 0..255 && it.toInt().toString() == it
        }
    }

    fun resolveDnsIps(nodes: ComssNodesResponse?): List<String> {
        val list = nodes?.dns?.map { it.trim() }?.filter(::isIpv4)?.distinct().orEmpty()
        return if (list.isNotEmpty()) list else FALLBACK_DNS_IPS
    }

    fun resolveAllProxyIps(nodes: ComssNodesResponse?): List<String> {
        return (resolveDnsIps(nodes) + EXTRA_SNI_PROXY_IPS).distinct()
    }
}
