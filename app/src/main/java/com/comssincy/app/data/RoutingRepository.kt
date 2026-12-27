package com.comssincy.app.data

import android.content.Context
import android.content.Intent
import com.comssincy.app.model.AiDomainRules
import com.comssincy.app.model.AppSettings
import com.comssincy.app.model.DiagnosticsResult
import com.comssincy.app.model.DomainPreset
import com.comssincy.app.model.InstalledAppInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.InetSocketAddress
import java.net.Proxy
import java.util.concurrent.TimeUnit

object RoutingRepository {
    const val USER_AGENT = "DualHop/2.1"

    val AI_GOOGLE_SUFFIXES = listOf(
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

    val MEDIA_SOCIAL_SUFFIXES = listOf(
        "youtube.com",
        "youtu.be",
        "googlevideo.com",
        "ytimg.com",
        "ggpht.com",
        "instagram.com",
        "cdninstagram.com",
        "facebook.com",
        "fbcdn.net",
        "x.com",
        "twitter.com",
        "twimg.com",
        "discord.com",
        "discord.gg",
        "discordapp.com",
        "discordapp.net",
        "spotify.com",
        "scdn.co",
        "tiktok.com"
    )

    val RU_DIRECT_SUFFIXES = listOf("ru", "rf", "xn--p1ai", "su")

    // Curated non-"ru." package prefixes/IDs for major Russian banks, marketplaces, and services.
    private val RU_PACKAGE_PREFIXES = listOf(
        "com.idamob.tinkoff.",
        "com.tinkoff.",
        "com.wildberries.",
        "com.yandex.",
        "com.vkontakte.",
        "com.vk.",
        "com.avito.",
        "com.octopod.russianpost",
        "logo.com.mbanking",
        "com.lamoda.",
        "com.cdek.",
        "com.appload.mcdonalds",
        "com.sberbank.",
        "com.sberdevices.",
        "com.gazprombank.",
        "com.alfabank.",
        "com.ozon.",
        "com.gis2.",
        "com.dublgis.",
        "com.mailru.",
        "com.my.mail",
        "com.deliveryclub",
        "com.utair.",
        "com.pobeda.",
        "com.magnit.",
        "com.x5.",
        "com.dns.",
        "com.mvideo.",
        "com.citilink.",
        "com.hh.",
        "com.litres.",
        "com.ivi.",
        "com.okko.",
        "com.kinopoisk",
        "com.rutube.",
        "com.gosuslugi.",
        "com.mts.",
        "com.megafon.",
        "com.beeline.",
        "com.tele2.",
        "com.yota.",
        "com.rt.",
        "com.raiffeisen."
    )

    private val countryRegex = Regex(
        "Country version:(?:\\s*</[^>]+>)*\\s*(?:<[^>]+>)*\\s*([A-Za-z][A-Za-z\\s\\-]{1,39})",
        RegexOption.IGNORE_CASE
    )

    private val client = OkHttpClient.Builder()
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(8, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    private fun clientFor(useLocalProxy: Boolean): OkHttpClient = if (useLocalProxy) {
        client.newBuilder()
            .proxy(Proxy(Proxy.Type.HTTP, InetSocketAddress("127.0.0.1", 10808)))
            .build()
    } else {
        client
    }

    fun buildBridgeDomainRules(
        presets: Set<DomainPreset>,
        customDomainsRaw: String
    ): AiDomainRules {
        val suffixes = linkedSetOf<String>()
        if (DomainPreset.AI_GOOGLE in presets) {
            AI_GOOGLE_SUFFIXES.forEach { suffixes.add(it.lowercase()) }
        }
        if (DomainPreset.MEDIA_SOCIAL in presets) {
            MEDIA_SOCIAL_SUFFIXES.forEach { suffixes.add(it.lowercase()) }
        }
        customDomainsRaw.split(',', '\n', ';', ' ')
            .map { it.trim().lowercase().removePrefix(".") }
            .filter { it.isNotEmpty() }
            .forEach { suffixes.add(it) }

        return AiDomainRules(
            domains = emptyList(),
            domainSuffixes = suffixes.toList().sorted()
        )
    }

    fun isRussianApp(packageName: String): Boolean {
        val pkg = packageName.trim().lowercase()
        if (pkg.isEmpty() || pkg == "com.comssincy.app") return false
        if (pkg.startsWith("ru.")) return true
        return RU_PACKAGE_PREFIXES.any { prefix ->
            if (prefix.endsWith(".")) pkg.startsWith(prefix) else pkg == prefix || pkg.startsWith("$prefix.")
        }
    }

    fun loadInstalledApps(context: Context): List<InstalledAppInfo> {
        val pm = context.packageManager
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        @Suppress("DEPRECATION")
        val resolved = pm.queryIntentActivities(intent, 0)
        return resolved
            .mapNotNull { it.activityInfo?.applicationInfo }
            .distinctBy { it.packageName }
            .filter { it.packageName != context.packageName }
            .map { info ->
                InstalledAppInfo(
                    packageName = info.packageName,
                    label = runCatching { pm.getApplicationLabel(info).toString() }
                        .getOrDefault(info.packageName),
                    uid = info.uid,
                    isRussian = isRussianApp(info.packageName)
                )
            }
            .sortedBy { it.label.lowercase() }
    }

    fun resolveExcludedPackages(context: Context, settings: AppSettings): Set<String> {
        val result = linkedSetOf<String>()
        result.addAll(settings.excludedAppPackages)
        if (settings.bypassRuApps) {
            loadInstalledApps(context).filter { it.isRussian }.forEach { result.add(it.packageName) }
        }
        result.remove(context.packageName)
        return result
    }

    fun resolveExcludedUids(context: Context, packages: Set<String>): List<Int> {
        val pm = context.packageManager
        return packages.mapNotNull { pkg ->
            runCatching {
                @Suppress("DEPRECATION")
                pm.getApplicationInfo(pkg, 0).uid
            }.getOrNull()
        }.distinct().sorted()
    }

    fun parseGoogleCountry(html: String): String? {
        val raw = countryRegex.find(html)?.groupValues?.getOrNull(1)
            ?.substringBefore('<')
            ?.substringBefore('\n')
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
            ?: return null
        return if (raw.contains("Russia", ignoreCase = true)) "RU" else raw
    }

    suspend fun runFullDiagnostics(useLocalProxy: Boolean = false): DiagnosticsResult = withContext(Dispatchers.IO) {
        val http = clientFor(useLocalProxy)
        val errors = mutableListOf<String>()

        val pingMs = runCatching {
            val start = System.nanoTime()
            val req = Request.Builder()
                .url("https://www.gstatic.com/generate_204")
                .header("User-Agent", USER_AGENT)
                .build()
            http.newCall(req).execute().use { resp ->
                if (resp.code !in 200..299) error("HTTP ${resp.code}")
            }
            (System.nanoTime() - start) / 1_000_000L
        }.onFailure { errors.add("Пинг: ${it.message}") }.getOrNull()

        val googleGl = runCatching {
            val req = Request.Builder()
                .url("https://policies.google.com/terms?hl=en")
                .header("User-Agent", "Mozilla/5.0 (Linux; Android 15) AppleWebKit/537.36 Chrome/131.0.0.0 Mobile Safari/537.36")
                .build()
            http.newCall(req).execute().use { resp ->
                parseGoogleCountry(resp.body?.string().orEmpty())
            }
        }.getOrNull()

        val apiOk = runCatching {
            val req = Request.Builder()
                .url("https://generativelanguage.googleapis.com/v1beta/models")
                .build()
            http.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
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

        val chatGpt = runCatching {
            val req = Request.Builder()
                .url("https://chatgpt.com/cdn-cgi/trace")
                .header("User-Agent", USER_AGENT)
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
}
