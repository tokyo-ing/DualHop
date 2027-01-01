package com.comssincy.app.data

import com.comssincy.app.model.DeviceHwidInfo
import com.comssincy.app.model.ProxyProfile
import com.comssincy.app.model.SavedSubscription
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import okhttp3.HttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.URI
import java.net.URLDecoder
import java.nio.charset.StandardCharsets
import java.util.Base64
import java.util.UUID
import java.util.concurrent.TimeUnit

object ProfileParser {
    internal const val MAX_SUBSCRIPTION_BYTES = 8L * 1024 * 1024

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        prettyPrint = false
    }

    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        // OkHttp can forward custom headers across redirects. Attach device
        // metadata only to individual network requests for the original origin.
        .addNetworkInterceptor { chain ->
            val request = chain.request()
            val original = chain.call().request()
            val info = original.tag(DeviceHwidInfo::class.java)
            val builder = request.newBuilder()
            val allowed = canSendHwid(original.url, request.url)
            buildSubscriptionHeaders(info).forEach { (key, value) ->
                if (allowed || key == "User-Agent") builder.header(key, value)
                else builder.removeHeader(key)
            }
            chain.proceed(builder.build())
        }
        .build()

    fun isPlaceholderProfile(profile: ProxyProfile): Boolean {
        return profile.server == "0.0.0.0" ||
            profile.server.isBlank() ||
            (profile.server == "127.0.0.1" && profile.port <= 1) ||
            profile.port <= 1
    }

    internal fun canSendHwid(original: HttpUrl, target: HttpUrl): Boolean =
        original.isHttps && target.isHttps && original.host == target.host && original.port == target.port

    internal fun buildSubscriptionHeaders(hwidInfo: DeviceHwidInfo?): Map<String, String> {
        val headers = linkedMapOf("User-Agent" to RoutingRepository.USER_AGENT)
        if (hwidInfo != null && hwidInfo.hwid.isNotBlank()) {
            headers["x-hwid"] = hwidInfo.hwid
            headers["x-device-os"] = hwidInfo.os
            headers["x-ver-os"] = hwidInfo.osVersion
            headers["x-device-model"] = hwidInfo.model
        }
        return headers
    }

    data class ImportResult(
        val profiles: List<ProxyProfile>,
        val subscription: SavedSubscription? = null,
        val skippedTransports: Int = 0
    )

    data class SubscriptionStats(
        val uploadBytes: Long? = null,
        val downloadBytes: Long? = null,
        val totalBytes: Long? = null,
        val expireEpochSec: Long? = null
    )

    private data class FetchedSubscription(
        val body: String,
        val userInfoHeader: String?,
        val profileTitleHeader: String?
    )

    internal fun parseSubscriptionUserInfo(header: String?): SubscriptionStats {
        if (header.isNullOrBlank()) return SubscriptionStats()
        val map = header.split(';', ',')
            .mapNotNull { part ->
                val idx = part.indexOf('=')
                if (idx <= 0) null
                else part.substring(0, idx).trim().lowercase() to part.substring(idx + 1).trim().toLongOrNull()
            }.toMap()
        return SubscriptionStats(
            uploadBytes = map["upload"],
            downloadBytes = map["download"],
            totalBytes = map["total"],
            expireEpochSec = map["expire"]
        )
    }

    internal fun parseProfileTitle(header: String?, fallbackUrl: String): String {
        val raw = header?.trim().orEmpty()
        if (raw.isNotEmpty()) {
            if (raw.startsWith("base64:", ignoreCase = true)) {
                val decoded = decodeBase64Flexible(raw.substringAfter(':').trim())?.trim()
                if (!decoded.isNullOrEmpty()) return decoded
            } else {
                return raw
            }
        }
        return fallbackUrl.toHttpUrlOrNull()?.host ?: fallbackUrl
    }

    private fun profileStableKey(profile: ProxyProfile): String =
        profile.rawUri.trim().ifEmpty {
            "${profile.protocol.lowercase()}|${profile.server.lowercase()}|${profile.port}|${profile.name}"
        }

    fun mergeProfiles(
        existing: List<ProxyProfile>,
        incoming: List<ProxyProfile>,
        subscriptionUrl: String?
    ): List<ProxyProfile> {
        if (subscriptionUrl != null) {
            val kept = existing.filterNot { it.subscriptionUrl == subscriptionUrl }
            val oldIdsByKey = LinkedHashMap<String, String>()
            // Prefer IDs from previous entries of this subscription; fall back to any
            // matching v1.2.0 profile (subscriptionUrl == null) so Hop 1/2 stay selected.
            existing.filter { it.subscriptionUrl == null }.forEach { oldIdsByKey.putIfAbsent(profileStableKey(it), it.id) }
            existing.filter { it.subscriptionUrl == subscriptionUrl }.forEach { oldIdsByKey[profileStableKey(it)] = it.id }

            val seen = HashSet<String>()
            val mergedIncoming = incoming.mapNotNull { p ->
                val tagged = p.copy(subscriptionUrl = subscriptionUrl)
                val key = profileStableKey(tagged)
                if (!seen.add(key)) return@mapNotNull null
                val reuseId = oldIdsByKey[key]
                if (reuseId != null) tagged.copy(id = reuseId) else tagged
            }
            val legacyMatchedIds = mergedIncoming.map { it.id }.toSet()
            return kept.filterNot { it.id in legacyMatchedIds } + mergedIncoming
        } else {
            val seen = existing.mapTo(HashSet()) { profileStableKey(it) }
            val fresh = incoming.filter { seen.add(profileStableKey(it)) }
            return existing + fresh
        }
    }

    suspend fun importInput(
        rawInput: String,
        hwidInfo: DeviceHwidInfo? = null
    ): Result<List<ProxyProfile>> = importDetailed(rawInput, hwidInfo).map { it.profiles }

    suspend fun importDetailed(
        rawInput: String,
        hwidInfo: DeviceHwidInfo? = null
    ): Result<ImportResult> = withContext(Dispatchers.IO) {
        runCatching {
            val trimmed = rawInput.trim()
            if (trimmed.isEmpty()) error("Пустой ввод")

            val isUrl = trimmed.startsWith("http://") || trimmed.startsWith("https://")
            val fetched = if (isUrl) fetchSubscription(trimmed, hwidInfo) else null
            val payload = fetched?.body ?: trimmed

            val rejected = RejectedTransports()
            val profiles = parsePayload(payload, rejected)
            if (profiles.none { !isPlaceholderProfile(it) } && rejected.count > 0) {
                error("Неподдерживаемый транспорт. Выберите TCP, WS, gRPC или HTTPUpgrade.")
            }
            if (profiles.isEmpty()) {
                error("Не найдено поддерживаемых профилей (vless, vmess, trojan, ss, hy2, JSON)")
            }

            val realProfiles = profiles.filterNot(::isPlaceholderProfile)
            if (realProfiles.isEmpty()) {
                val remarks = profiles.map { it.name.trim() }.filter { it.isNotEmpty() }.distinct()
                error("Ответ сервера подписки:\n${remarks.joinToString("\n")}")
            }

            if (isUrl && fetched != null) {
                val stats = parseSubscriptionUserInfo(fetched.userInfoHeader)
                val sub = SavedSubscription(
                    url = trimmed,
                    name = parseProfileTitle(fetched.profileTitleHeader, trimmed),
                    updatedAt = System.currentTimeMillis(),
                    uploadBytes = stats.uploadBytes,
                    downloadBytes = stats.downloadBytes,
                    totalBytes = stats.totalBytes,
                    expireEpochSec = stats.expireEpochSec
                )
                ImportResult(
                    profiles = realProfiles.map { it.copy(subscriptionUrl = trimmed) },
                    subscription = sub,
                    skippedTransports = rejected.count
                )
            } else {
                ImportResult(profiles = realProfiles, skippedTransports = rejected.count)
            }
        }
    }

    private fun fetchSubscription(url: String, hwidInfo: DeviceHwidInfo?): FetchedSubscription {
        val reqBuilder = Request.Builder().url(url)
        reqBuilder.tag(DeviceHwidInfo::class.java, hwidInfo)
        httpClient.newCall(reqBuilder.build()).execute().use { resp ->
            if (!resp.isSuccessful) error("HTTP ${resp.code} при загрузке подписки")
            val body = readSubscription(resp.body ?: error("Пустой ответ подписки"))
            return FetchedSubscription(
                body = body,
                userInfoHeader = resp.header("subscription-userinfo"),
                profileTitleHeader = resp.header("profile-title")
            )
        }
    }

    internal fun readSubscription(body: okhttp3.ResponseBody): String {
        // Limit the decoded stream even when Content-Length is unknown.
        require(!body.source().request(MAX_SUBSCRIPTION_BYTES + 1)) {
            "Размер подписки превышает 8 МиБ"
        }
        return body.string().trim()
    }

    private class UnsupportedTransport : IllegalArgumentException("Неподдерживаемый транспорт")

    private fun requireConvertible(network: String) {
        if (network !in setOf("", "tcp", "raw", "ws", "grpc", "httpupgrade")) {
            throw UnsupportedTransport()
        }
    }

    // One counter per import. Never put untrusted URI fragments into diagnostics.
    private class RejectedTransports {
        var count = 0
        fun parse(block: () -> ProxyProfile?): ProxyProfile? = try {
            block()
        } catch (_: UnsupportedTransport) {
            count++
            null
        }
    }

    fun parseTextOrJson(input: String): List<ProxyProfile> =
        parsePayload(input, RejectedTransports())

    private fun parsePayload(input: String, rejected: RejectedTransports): List<ProxyProfile> {
        val trimmed = input.trim()
        if (trimmed.isEmpty()) return emptyList()

        if (trimmed.startsWith("{") || trimmed.startsWith("[")) {
            return parseJsonPayload(trimmed, rejected)
        }

        val lines = extractLines(trimmed)
        val result = mutableListOf<ProxyProfile>()
        for (line in lines) {
            val clean = line.trim()
            if (clean.isEmpty()) continue
            val parsed = rejected.parse {
                when {
                    clean.startsWith("vless://", ignoreCase = true) -> parseVless(clean)
                    clean.startsWith("vmess://", ignoreCase = true) -> parseVmess(clean)
                    clean.startsWith("trojan://", ignoreCase = true) -> parseTrojan(clean)
                    clean.startsWith("ss://", ignoreCase = true) -> parseShadowsocks(clean)
                    clean.startsWith("hy2://", ignoreCase = true) ||
                        clean.startsWith("hysteria2://", ignoreCase = true) -> parseHysteria2(clean)
                    else -> null
                }
            }
            if (parsed != null) result.add(parsed)
        }
        return result
    }

    private fun extractLines(text: String): List<String> {
        val directLines = text.lines().map { it.trim() }.filter { it.isNotEmpty() }
        val looksLikeUris = directLines.any { it.contains("://") }
        if (looksLikeUris) return directLines

        val decoded = decodeBase64Flexible(text.replace("\n", "").replace("\r", "").trim())
            ?: return directLines
        return decoded.lines().map { it.trim() }.filter { it.isNotEmpty() }
    }

    private fun parseJsonPayload(rawJson: String, rejected: RejectedTransports): List<ProxyProfile> {
        val element = json.parseToJsonElement(rawJson)
        val objects = when (element) {
            is JsonObject -> listOf(element)
            is JsonArray -> element.mapNotNull { it as? JsonObject }
            else -> emptyList()
        }

        val profiles = mutableListOf<ProxyProfile>()
        for (obj in objects) {
            val parentRemarks = obj["remarks"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
            val outbounds = obj["outbounds"] as? JsonArray
            if (outbounds != null) {
                val parsedForObj = mutableListOf<Pair<JsonObject, ProxyProfile>>()
                for (ob in outbounds) {
                    val obObj = ob as? JsonObject ?: continue
                    val converted = rejected.parse { convertOutboundObject(obObj, parentRemarks) } ?: continue
                    parsedForObj.add(obObj to converted)
                }
                if (parsedForObj.size > 1 && parentRemarks != null) {
                    parsedForObj.forEachIndexed { idx, (obObj, p) ->
                        val rawTag = obObj["tag"]?.jsonPrimitive?.contentOrNull?.takeIf {
                            it.isNotBlank() && it != "proxy"
                        }
                        val sni = extractSniHint(p.singBoxOutboundJson)
                        val suffix = when {
                            rawTag != null -> rawTag
                            sni != null -> sni
                            else -> "#${idx + 1}"
                        }
                        profiles.add(p.copy(name = "$parentRemarks ($suffix)"))
                    }
                } else {
                    parsedForObj.forEach { profiles.add(it.second) }
                }
            } else {
                rejected.parse { convertOutboundObject(obj, parentRemarks) }?.let { profiles.add(it) }
            }
        }
        return profiles
    }

    private fun extractSniHint(singBoxOutboundJson: String): String? {
        return runCatching {
            val ob = json.parseToJsonElement(singBoxOutboundJson).jsonObject
            ob["tls"]?.jsonObject?.get("server_name")?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
        }.getOrNull()
    }

    private fun convertOutboundObject(ob: JsonObject, parentRemarks: String? = null): ProxyProfile? {
        val singBoxType = ob["type"]?.jsonPrimitive?.contentOrNull
        if (singBoxType != null && singBoxType !in setOf("direct", "block", "dns", "selector", "urltest")) {
            val server = ob["server"]?.jsonPrimitive?.contentOrNull ?: return null
            val port = ob["server_port"]?.jsonPrimitive?.intOrNull ?: return null
            val rawTag = ob["tag"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() && it != "proxy" }
            val name = parentRemarks ?: rawTag ?: "$singBoxType $server:$port"
            val normalized = buildJsonObject {
                ob.forEach { (k, v) -> put(k, v) }
                put("tag", "proxy")
            }
            return ProxyProfile(
                id = UUID.randomUUID().toString(),
                name = name,
                protocol = singBoxType.lowercase(),
                server = server,
                port = port,
                rawUri = "",
                singBoxOutboundJson = json.encodeToString(JsonObject.serializer(), normalized)
            )
        }

        val xrayProtocol = ob["protocol"]?.jsonPrimitive?.contentOrNull?.lowercase() ?: return null
        if (xrayProtocol in setOf("freedom", "blackhole", "dns")) return null
        return convertXrayOutbound(ob, xrayProtocol, parentRemarks)
    }

    private fun convertXrayOutbound(
        ob: JsonObject,
        protocol: String,
        parentRemarks: String? = null
    ): ProxyProfile? {
        val settings = ob["settings"] as? JsonObject ?: return null
        val stream = ob["streamSettings"] as? JsonObject
        val tag = ob["tag"]?.jsonPrimitive?.contentOrNull

        val outbound = when (protocol) {
            "vless" -> {
                val vnext = settings["vnext"]?.jsonArray?.firstOrNull()?.jsonObject ?: return null
                val server = vnext["address"]?.jsonPrimitive?.contentOrNull ?: return null
                val port = vnext["port"]?.jsonPrimitive?.intOrNull ?: return null
                val user = vnext["users"]?.jsonArray?.firstOrNull()?.jsonObject ?: return null
                val uuid = user["id"]?.jsonPrimitive?.contentOrNull ?: return null
                val flow = user["flow"]?.jsonPrimitive?.contentOrNull.orEmpty()
                buildJsonObject {
                    put("type", "vless")
                    put("tag", "proxy")
                    put("server", server)
                    put("server_port", port)
                    put("uuid", uuid)
                    if (flow.isNotEmpty()) put("flow", flow)
                    applyXrayStreamToSingBox(this, stream)
                }
            }
            "vmess" -> {
                val vnext = settings["vnext"]?.jsonArray?.firstOrNull()?.jsonObject ?: return null
                val server = vnext["address"]?.jsonPrimitive?.contentOrNull ?: return null
                val port = vnext["port"]?.jsonPrimitive?.intOrNull ?: return null
                val user = vnext["users"]?.jsonArray?.firstOrNull()?.jsonObject ?: return null
                val uuid = user["id"]?.jsonPrimitive?.contentOrNull ?: return null
                val alterId = user["alterId"]?.jsonPrimitive?.intOrNull ?: 0
                val security = user["security"]?.jsonPrimitive?.contentOrNull ?: "auto"
                buildJsonObject {
                    put("type", "vmess")
                    put("tag", "proxy")
                    put("server", server)
                    put("server_port", port)
                    put("uuid", uuid)
                    put("alter_id", alterId)
                    put("security", security)
                    applyXrayStreamToSingBox(this, stream)
                }
            }
            "trojan" -> {
                val srv = settings["servers"]?.jsonArray?.firstOrNull()?.jsonObject ?: return null
                val server = srv["address"]?.jsonPrimitive?.contentOrNull ?: return null
                val port = srv["port"]?.jsonPrimitive?.intOrNull ?: return null
                val password = srv["password"]?.jsonPrimitive?.contentOrNull ?: return null
                buildJsonObject {
                    put("type", "trojan")
                    put("tag", "proxy")
                    put("server", server)
                    put("server_port", port)
                    put("password", password)
                    applyXrayStreamToSingBox(this, stream)
                }
            }
            "shadowsocks" -> {
                val srv = settings["servers"]?.jsonArray?.firstOrNull()?.jsonObject ?: return null
                val server = srv["address"]?.jsonPrimitive?.contentOrNull ?: return null
                val port = srv["port"]?.jsonPrimitive?.intOrNull ?: return null
                val method = srv["method"]?.jsonPrimitive?.contentOrNull ?: return null
                val password = srv["password"]?.jsonPrimitive?.contentOrNull ?: return null
                buildJsonObject {
                    put("type", "shadowsocks")
                    put("tag", "proxy")
                    put("server", server)
                    put("server_port", port)
                    put("method", method)
                    put("password", password)
                }
            }
            else -> return null
        }

        val server = outbound["server"]!!.jsonPrimitive.content
        val port = outbound["server_port"]!!.jsonPrimitive.intOrNull!!
        val name = when {
            !parentRemarks.isNullOrBlank() -> parentRemarks
            !tag.isNullOrBlank() && tag != "proxy" -> tag
            else -> "${protocol.uppercase()} $server:$port"
        }
        return ProxyProfile(
            id = UUID.randomUUID().toString(),
            name = name,
            protocol = protocol,
            server = server,
            port = port,
            rawUri = "",
            singBoxOutboundJson = json.encodeToString(JsonObject.serializer(), outbound)
        )
    }

    private fun applyXrayStreamToSingBox(
        builder: kotlinx.serialization.json.JsonObjectBuilder,
        stream: JsonObject?
    ) {
        if (stream == null) return
        val security = stream["security"]?.jsonPrimitive?.contentOrNull?.lowercase().orEmpty()
        val network = stream["network"]?.jsonPrimitive?.contentOrNull?.lowercase() ?: "tcp"
        requireConvertible(network)

        if (security == "reality") {
            val rs = stream["realitySettings"] as? JsonObject
            val sni = rs?.get("serverName")?.jsonPrimitive?.contentOrNull.orEmpty()
            val fp = rs?.get("fingerprint")?.jsonPrimitive?.contentOrNull ?: "chrome"
            val pbk = rs?.get("publicKey")?.jsonPrimitive?.contentOrNull.orEmpty()
            val sid = rs?.get("shortId")?.jsonPrimitive?.contentOrNull.orEmpty()
            builder.put("tls", buildJsonObject {
                put("enabled", true)
                if (sni.isNotEmpty()) put("server_name", sni)
                put("utls", buildJsonObject {
                    put("enabled", true)
                    put("fingerprint", fp)
                })
                if (pbk.isNotEmpty()) {
                    put("reality", buildJsonObject {
                        put("enabled", true)
                        put("public_key", pbk)
                        if (sid.isNotEmpty()) put("short_id", sid)
                    })
                }
            })
        } else if (security == "tls") {
            val ts = stream["tlsSettings"] as? JsonObject
            val sni = ts?.get("serverName")?.jsonPrimitive?.contentOrNull.orEmpty()
            val fp = ts?.get("fingerprint")?.jsonPrimitive?.contentOrNull.orEmpty()
            val alpnArr = ts?.get("alpn") as? JsonArray
            val allowInsecure = ts?.get("allowInsecure")?.jsonPrimitive?.contentOrNull?.toBoolean() ?: false
            builder.put("tls", buildJsonObject {
                put("enabled", true)
                if (sni.isNotEmpty()) put("server_name", sni)
                if (allowInsecure) put("insecure", true)
                if (alpnArr != null && alpnArr.isNotEmpty()) put("alpn", alpnArr)
                if (fp.isNotEmpty()) {
                    put("utls", buildJsonObject {
                        put("enabled", true)
                        put("fingerprint", fp)
                    })
                }
            })
        }

        when (network) {
            "ws" -> {
                val ws = stream["wsSettings"] as? JsonObject
                val path = ws?.get("path")?.jsonPrimitive?.contentOrNull ?: "/"
                val headers = ws?.get("headers") as? JsonObject
                val host = headers?.get("Host")?.jsonPrimitive?.contentOrNull
                    ?: ws?.get("host")?.jsonPrimitive?.contentOrNull
                builder.put("transport", buildJsonObject {
                    put("type", "ws")
                    put("path", path)
                    if (!host.isNullOrEmpty()) {
                        put("headers", buildJsonObject { put("Host", host) })
                    }
                })
            }
            "grpc" -> {
                val grpc = stream["grpcSettings"] as? JsonObject
                val serviceName = grpc?.get("serviceName")?.jsonPrimitive?.contentOrNull.orEmpty()
                builder.put("transport", buildJsonObject {
                    put("type", "grpc")
                    if (serviceName.isNotEmpty()) put("service_name", serviceName)
                })
            }
            "httpupgrade" -> {
                val hu = stream["httpupgradeSettings"] as? JsonObject
                val path = hu?.get("path")?.jsonPrimitive?.contentOrNull ?: "/"
                val host = hu?.get("host")?.jsonPrimitive?.contentOrNull
                builder.put("transport", buildJsonObject {
                    put("type", "httpupgrade")
                    put("path", path)
                    if (!host.isNullOrEmpty()) put("host", host)
                })
            }
        }
    }

    private fun splitFragment(uriStr: String): Pair<String, String> {
        val hashIdx = uriStr.indexOf('#')
        return if (hashIdx >= 0) {
            uriStr.substring(0, hashIdx) to urlDecode(uriStr.substring(hashIdx + 1))
        } else {
            uriStr to ""
        }
    }

    fun parseVless(uriStr: String): ProxyProfile? {
        val (baseUri, rawFragment) = splitFragment(uriStr)
        val uri = runCatching { URI(baseUri) }.getOrNull() ?: return null
        val uuid = uri.userInfo?.let { urlDecode(it) }?.takeIf { it.isNotEmpty() } ?: return null
        val server = uri.host ?: return null
        val port = if (uri.port > 0) uri.port else 443
        val params = parseQuery(uri.rawQuery)
        val name = rawFragment.takeIf { it.isNotBlank() } ?: "VLESS $server:$port"

        val flow = params["flow"].orEmpty()
        val security = params["security"]?.lowercase() ?: "none"
        val type = params["type"]?.lowercase() ?: "tcp"
        requireConvertible(type)
        val sni = params["sni"] ?: params["peer"] ?: ""
        val fp = params["fp"] ?: "chrome"
        val pbk = params["pbk"].orEmpty()
        val sid = params["sid"].orEmpty()
        val alpn = params["alpn"]?.split(",")?.map { it.trim() }?.filter { it.isNotEmpty() }.orEmpty()
        val allowInsecure = params["allowInsecure"] == "1" || params["insecure"] == "1"

        val outbound = buildJsonObject {
            put("type", "vless")
            put("tag", "proxy")
            put("server", server)
            put("server_port", port)
            put("uuid", uuid)
            if (flow.isNotEmpty()) put("flow", flow)

            if (security == "reality" || security == "tls") {
                put("tls", buildJsonObject {
                    put("enabled", true)
                    if (sni.isNotEmpty()) put("server_name", sni)
                    if (allowInsecure) put("insecure", true)
                    if (alpn.isNotEmpty()) put("alpn", buildJsonArray { alpn.forEach { add(JsonPrimitive(it)) } })
                    if (fp.isNotEmpty()) {
                        put("utls", buildJsonObject {
                            put("enabled", true)
                            put("fingerprint", fp)
                        })
                    }
                    if (security == "reality" && pbk.isNotEmpty()) {
                        put("reality", buildJsonObject {
                            put("enabled", true)
                            put("public_key", pbk)
                            if (sid.isNotEmpty()) put("short_id", sid)
                        })
                    }
                })
            }

            addUriTransport(this, type, params)
        }

        return ProxyProfile(
            id = UUID.randomUUID().toString(),
            name = name,
            protocol = "vless",
            server = server,
            port = port,
            rawUri = uriStr,
            singBoxOutboundJson = json.encodeToString(JsonObject.serializer(), outbound)
        )
    }

    fun parseVmess(uriStr: String): ProxyProfile? {
        val raw = uriStr.substringAfter("://").substringBefore("#").trim()
        val decoded = decodeBase64Flexible(raw) ?: return null
        val obj = runCatching { json.parseToJsonElement(decoded).jsonObject }.getOrNull() ?: return null
        val server = obj["add"]?.jsonPrimitive?.contentOrNull ?: return null
        val port = obj["port"]?.jsonPrimitive?.contentOrNull?.toIntOrNull() ?: return null
        val uuid = obj["id"]?.jsonPrimitive?.contentOrNull ?: return null
        val aid = obj["aid"]?.jsonPrimitive?.contentOrNull?.toIntOrNull() ?: 0
        val scy = obj["scy"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotEmpty() } ?: "auto"
        val net = obj["net"]?.jsonPrimitive?.contentOrNull?.lowercase() ?: "tcp"
        requireConvertible(net)
        val tls = obj["tls"]?.jsonPrimitive?.contentOrNull?.lowercase().orEmpty()
        val sni = obj["sni"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotEmpty() }
            ?: obj["host"]?.jsonPrimitive?.contentOrNull.orEmpty()
        val host = obj["host"]?.jsonPrimitive?.contentOrNull.orEmpty()
        val path = obj["path"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotEmpty() } ?: "/"
        val fp = obj["fp"]?.jsonPrimitive?.contentOrNull.orEmpty()
        val name = obj["ps"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() } ?: "VMess $server:$port"

        val outbound = buildJsonObject {
            put("type", "vmess")
            put("tag", "proxy")
            put("server", server)
            put("server_port", port)
            put("uuid", uuid)
            put("alter_id", aid)
            put("security", scy)

            if (tls == "tls") {
                put("tls", buildJsonObject {
                    put("enabled", true)
                    if (sni.isNotEmpty()) put("server_name", sni)
                    if (fp.isNotEmpty()) {
                        put("utls", buildJsonObject {
                            put("enabled", true)
                            put("fingerprint", fp)
                        })
                    }
                })
            }

            when (net) {
                "ws" -> put("transport", buildJsonObject {
                    put("type", "ws")
                    put("path", path)
                    if (host.isNotEmpty()) put("headers", buildJsonObject { put("Host", host) })
                })
                "grpc" -> put("transport", buildJsonObject {
                    put("type", "grpc")
                    if (path.isNotEmpty()) put("service_name", path.removePrefix("/"))
                })
                "httpupgrade" -> put("transport", buildJsonObject {
                    put("type", "httpupgrade")
                    put("path", path)
                    if (host.isNotEmpty()) put("host", host)
                })
            }
        }

        return ProxyProfile(
            id = UUID.randomUUID().toString(),
            name = name,
            protocol = "vmess",
            server = server,
            port = port,
            rawUri = uriStr,
            singBoxOutboundJson = json.encodeToString(JsonObject.serializer(), outbound)
        )
    }

    fun parseTrojan(uriStr: String): ProxyProfile? {
        val (baseUri, rawFragment) = splitFragment(uriStr)
        val uri = runCatching { URI(baseUri) }.getOrNull() ?: return null
        val password = uri.userInfo?.let { urlDecode(it) }?.takeIf { it.isNotEmpty() } ?: return null
        val server = uri.host ?: return null
        val port = if (uri.port > 0) uri.port else 443
        val params = parseQuery(uri.rawQuery)
        val name = rawFragment.takeIf { it.isNotBlank() } ?: "Trojan $server:$port"
        val sni = params["sni"] ?: params["peer"] ?: server
        val fp = params["fp"].orEmpty()
        val type = params["type"]?.lowercase() ?: "tcp"
        requireConvertible(type)
        val allowInsecure = params["allowInsecure"] == "1" || params["insecure"] == "1"

        val outbound = buildJsonObject {
            put("type", "trojan")
            put("tag", "proxy")
            put("server", server)
            put("server_port", port)
            put("password", password)
            put("tls", buildJsonObject {
                put("enabled", true)
                put("server_name", sni)
                if (allowInsecure) put("insecure", true)
                if (fp.isNotEmpty()) {
                    put("utls", buildJsonObject {
                        put("enabled", true)
                        put("fingerprint", fp)
                    })
                }
            })
            addUriTransport(this, type, params)
        }

        return ProxyProfile(
            id = UUID.randomUUID().toString(),
            name = name,
            protocol = "trojan",
            server = server,
            port = port,
            rawUri = uriStr,
            singBoxOutboundJson = json.encodeToString(JsonObject.serializer(), outbound)
        )
    }

    fun parseShadowsocks(uriStr: String): ProxyProfile? {
        val (mainWithQuery, rawFragment) = splitFragment(uriStr.substringAfter("://"))
        val mainPart = mainWithQuery.substringBefore("?")

        val method: String
        val password: String
        val server: String
        val port: Int

        if (mainPart.contains("@")) {
            val userPart = mainPart.substringBefore("@")
            val hostPort = mainPart.substringAfter("@")
            val decodedUser = if (userPart.contains(":")) urlDecode(userPart) else decodeBase64Flexible(userPart) ?: return null
            if (!decodedUser.contains(":")) return null
            method = decodedUser.substringBefore(":")
            password = decodedUser.substringAfter(":")
            server = parseHost(hostPort) ?: return null
            port = parsePort(hostPort) ?: return null
        } else {
            val decoded = decodeBase64Flexible(mainPart) ?: return null
            if (!decoded.contains("@") || !decoded.contains(":")) return null
            val userPart = decoded.substringBefore("@")
            val hostPort = decoded.substringAfter("@")
            method = userPart.substringBefore(":")
            password = userPart.substringAfter(":")
            server = parseHost(hostPort) ?: return null
            port = parsePort(hostPort) ?: return null
        }

        val name = rawFragment.ifBlank { "SS $server:$port" }
        val outbound = buildJsonObject {
            put("type", "shadowsocks")
            put("tag", "proxy")
            put("server", server)
            put("server_port", port)
            put("method", method)
            put("password", password)
        }

        return ProxyProfile(
            id = UUID.randomUUID().toString(),
            name = name,
            protocol = "shadowsocks",
            server = server,
            port = port,
            rawUri = uriStr,
            singBoxOutboundJson = json.encodeToString(JsonObject.serializer(), outbound)
        )
    }

    fun parseHysteria2(uriStr: String): ProxyProfile? {
        val normalized = uriStr.replaceFirst(Regex("^hy2://", RegexOption.IGNORE_CASE), "hysteria2://")
        val (baseUri, rawFragment) = splitFragment(normalized)
        val uri = runCatching { URI(baseUri) }.getOrNull() ?: return null
        val password = uri.userInfo?.let { urlDecode(it) }?.takeIf { it.isNotEmpty() } ?: return null
        val server = uri.host ?: return null
        val port = if (uri.port > 0) uri.port else 443
        val params = parseQuery(uri.rawQuery)
        val name = rawFragment.takeIf { it.isNotBlank() } ?: "Hy2 $server:$port"
        val sni = params["sni"] ?: server
        val insecure = params["insecure"] == "1"
        val obfs = params["obfs"].orEmpty()
        val obfsPassword = params["obfs-password"].orEmpty()

        val outbound = buildJsonObject {
            put("type", "hysteria2")
            put("tag", "proxy")
            put("server", server)
            put("server_port", port)
            put("password", password)
            if (obfs.isNotEmpty()) {
                put("obfs", buildJsonObject {
                    put("type", obfs)
                    if (obfsPassword.isNotEmpty()) put("password", obfsPassword)
                })
            }
            put("tls", buildJsonObject {
                put("enabled", true)
                put("server_name", sni)
                if (insecure) put("insecure", true)
            })
        }

        return ProxyProfile(
            id = UUID.randomUUID().toString(),
            name = name,
            protocol = "hysteria2",
            server = server,
            port = port,
            rawUri = uriStr,
            singBoxOutboundJson = json.encodeToString(JsonObject.serializer(), outbound)
        )
    }

    private fun addUriTransport(
        builder: kotlinx.serialization.json.JsonObjectBuilder,
        type: String,
        params: Map<String, String>
    ) {
        when (type) {
            "ws" -> {
                val path = params["path"]?.takeIf { it.isNotEmpty() } ?: "/"
                val host = params["host"].orEmpty()
                builder.put("transport", buildJsonObject {
                    put("type", "ws")
                    put("path", path)
                    if (host.isNotEmpty()) put("headers", buildJsonObject { put("Host", host) })
                })
            }
            "grpc" -> {
                val sn = params["serviceName"].orEmpty()
                builder.put("transport", buildJsonObject {
                    put("type", "grpc")
                    if (sn.isNotEmpty()) put("service_name", sn)
                })
            }
            "httpupgrade" -> {
                val path = params["path"]?.takeIf { it.isNotEmpty() } ?: "/"
                val host = params["host"].orEmpty()
                builder.put("transport", buildJsonObject {
                    put("type", "httpupgrade")
                    put("path", path)
                    if (host.isNotEmpty()) put("host", host)
                })
            }
        }
    }

    private fun parseQuery(rawQuery: String?): Map<String, String> {
        if (rawQuery.isNullOrBlank()) return emptyMap()
        return rawQuery.split("&").mapNotNull { pair ->
            val idx = pair.indexOf('=')
            if (idx <= 0) null
            else urlDecode(pair.substring(0, idx)) to urlDecode(pair.substring(idx + 1))
        }.toMap()
    }

    private fun parseHost(hostPort: String): String? {
        return if (hostPort.startsWith("[")) {
            hostPort.substringAfter("[").substringBefore("]").takeIf { it.isNotEmpty() }
        } else {
            hostPort.substringBeforeLast(":").takeIf { it.isNotEmpty() }
        }
    }

    private fun parsePort(hostPort: String): Int? {
        val portStr = if (hostPort.startsWith("[")) {
            hostPort.substringAfter("]:", "")
        } else {
            hostPort.substringAfterLast(":", "")
        }
        return portStr.toIntOrNull()
    }

    private fun urlDecode(s: String): String =
        runCatching { URLDecoder.decode(s, StandardCharsets.UTF_8.name()) }.getOrDefault(s)

    private fun decodeBase64Flexible(input: String): String? {
        val clean = input.trim().replace("-", "+").replace("_", "/")
        val padded = when (clean.length % 4) {
            2 -> "$clean=="
            3 -> "$clean="
            else -> clean
        }
        return runCatching {
            String(Base64.getDecoder().decode(padded), StandardCharsets.UTF_8)
        }.getOrNull()
    }

    private val JsonElement.contentOrNull: String?
        get() = (this as? JsonPrimitive)?.takeIf { !it.isString || it.content != "null" }?.content
}
