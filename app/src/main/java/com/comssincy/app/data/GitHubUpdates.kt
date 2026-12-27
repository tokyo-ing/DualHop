package com.comssincy.app.data

import android.content.Context
import android.content.pm.PackageManager
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.File
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

internal object GitHubUpdates {
    const val REPO = "tokyo-ing/DualHop"
    const val WEB = "https://github.com/$REPO"
    private const val API = "https://api.github.com/repos/$REPO"
    private const val MAX_BYTES = 250L * 1024 * 1024
    private val client = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .followSslRedirects(false)
        .build()

    @Serializable
    internal data class Asset(val id: Long, val name: String, val size: Long, val digest: String? = null)

    @Serializable
    private data class Release(val tag_name: String, val draft: Boolean, val prerelease: Boolean, val assets: List<Asset>)

    data class Update(val version: String, val asset: Asset)

    private val json = Json { ignoreUnknownKeys = true }

    private fun versionParts(version: String): List<Int> {
        require(version.matches(Regex("""[0-9]{1,8}\.[0-9]{1,8}\.[0-9]{1,8}"""))) { "Неподдерживаемая версия" }
        return version.split('.').map(String::toInt)
    }

    fun parse(body: String, installed: String): Update? {
        val release = json.decodeFromString<Release>(body)
        require(!release.draft && !release.prerelease) { "Ожидается стабильный релиз" }
        val version = release.tag_name.removePrefix("v")
        val diff = versionParts(version).zip(versionParts(installed)).firstOrNull { it.first != it.second }
        if (diff == null || diff.first < diff.second) return null
        val asset = release.assets.singleOrNull { it.name == "DualHop-v$version-arm64-release.apk" }
            ?: release.assets.singleOrNull { it.name == "DualHop-v$version-arm64-debug.apk" }
            ?: error("В релизе нет подходящего APK для ARM64")
        require(asset.id > 0 && asset.size in 1..MAX_BYTES &&
            asset.digest?.matches(Regex("sha256:[a-f0-9]{64}")) == true) { "Нет проверенных данных о файле" }
        return Update(version, asset)
    }

    private fun request(url: String, accept: String): Response {
        val req = Request.Builder().url(url).header("Accept", accept).build()
        val response = client.newCall(req).execute()
        if (response.isSuccessful) return response
        response.close()
        error(when (response.code) {
            404 -> "GitHub не нашёл публичный релиз. Проверьте доступ к репозиторию."
            403, 429 -> "GitHub ограничил запросы. Повторите позже."
            else -> "Ответ GitHub: ${response.code}"
        })
    }

    fun check(installed: String): Update? =
        request("$API/releases/latest", "application/vnd.github+json").use {
            parse(requireNotNull(it.body).string(), installed)
        }

    suspend fun download(context: Context, update: Update, progress: (Int) -> Unit): File {
        val folder = File(context.cacheDir, "updates")
        check(folder.mkdirs() || folder.isDirectory)
        val temp = File.createTempFile("download-", ".part", folder)
        val target = File(folder, "DualHop.apk")
        try {
            request("$API/releases/assets/${update.asset.id}", "application/octet-stream").use { response ->
                val body = requireNotNull(response.body)
                temp.outputStream().buffered().use { output ->
                    val buffer = ByteArray(64 * 1024)
                    val input = body.byteStream()
                    var total = 0L
                    var last = -1
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val count = input.read(buffer)
                        if (count < 0) break
                        total += count
                        check(total <= update.asset.size) { "Превышен размер файла" }
                        output.write(buffer, 0, count)
                        val done = (total * 100 / update.asset.size).toInt()
                        if (done != last) progress(done)
                        last = done
                    }
                }
            }
            currentCoroutineContext().ensureActive()
            validate(context, temp, update)
            currentCoroutineContext().ensureActive()
            check(temp.renameTo(target)) { "Не удалось сохранить обновление" }
            return target
        } finally {
            temp.delete()
        }
    }

    fun verifyDigest(file: File, asset: Asset) {
        check(file.length() == asset.size) { "Файл скачан не полностью" }
        val sha = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val bytes = ByteArray(65536)
            while (true) {
                val n = input.read(bytes)
                if (n < 0) break
                sha.update(bytes, 0, n)
            }
        }
        check("sha256:" + sha.digest().joinToString("") { "%02x".format(it) } == asset.digest) {
            "Контрольная сумма APK не совпала"
        }
    }

    @Suppress("DEPRECATION")
    fun validate(context: Context, file: File, update: Update) {
        verifyDigest(file, update.asset)
        val pm = context.packageManager
        val flags = PackageManager.GET_SIGNING_CERTIFICATES
        val current = pm.getPackageInfo(context.packageName, flags)
        val apk = pm.getPackageArchiveInfo(file.absolutePath, flags) ?: error("Не удалось прочитать APK")
        check(apk.packageName == current.packageName && apk.versionName == update.version &&
            apk.longVersionCode > current.longVersionCode) { "Неверный пакет или версия приложения" }
        val installed = current.signingInfo?.apkContentsSigners.orEmpty().toSet()
        check(installed.isNotEmpty() && installed == apk.signingInfo?.apkContentsSigners.orEmpty().toSet()) {
            "Подпись отличается. Установка отменена. Не удаляйте DualHop, чтобы сохранить профили."
        }
    }
}
