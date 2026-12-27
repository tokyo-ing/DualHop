package com.comssincy.app.ui

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.comssincy.app.BuildConfig
import com.comssincy.app.data.GitHubUpdates
import kotlinx.coroutines.*
import java.io.File

@Composable
internal fun AboutDialog(onClose: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var update by remember { mutableStateOf<GitHubUpdates.Update?>(null) }
    var apk by remember { mutableStateOf<File?>(null) }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }
    var progress by remember { mutableIntStateOf(-1) }

    fun runAction(block: suspend () -> Unit) {
        if (busy) return
        busy = true
        scope.launch {
            try {
                block()
            } catch (e: CancellationException) {
                throw e
            } catch (e: java.io.IOException) {
                message = "Ошибка загрузки. Проверьте сеть и свободное место."
            } catch (e: Exception) {
                message = e.message ?: "Не удалось выполнить действие"
            } finally {
                busy = false
                progress = -1
            }
        }
    }

    fun install(file: File) {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.updates", file)
        context.startActivity(Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        })
        message = "Подтвердите обновление в установщике Android."
    }

    val permission = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        val file = apk ?: return@rememberLauncherForActivityResult
        val release = update ?: return@rememberLauncherForActivityResult
        runAction {
            if (context.packageManager.canRequestPackageInstalls()) {
                withContext(Dispatchers.IO) { GitHubUpdates.validate(context, file, release) }
                install(file)
            } else message = "Разрешение не выдано. APK сохранён, можно повторить установку."
        }
    }

    AlertDialog(
        onDismissRequest = onClose,
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        title = { Text("О приложении", style = MaterialTheme.typography.titleLarge) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("DualHop ${BuildConfig.VERSION_NAME}", style = MaterialTheme.typography.titleMedium)
                Text(
                    "Клиент для Android с 2-хоповым мостом, обходом приложений и режимами APatch и VPN. Автор — tokyo-ing.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    "sing-box 1.14.10 · hev-socks5-tunnel 2.21.0",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Text(
                    "Обновление устанавливается поверх DualHop. Удалять приложение и вводить ключи заново не нужно.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (message.isNotEmpty()) Text(message, color = MaterialTheme.colorScheme.onSurface)
                if (busy && progress >= 0) {
                    LinearProgressIndicator(progress = { progress / 100f }, modifier = Modifier.fillMaxWidth())
                    Text("$progress %")
                }
                Button(
                    modifier = Modifier.fillMaxWidth(),
                    enabled = !busy,
                    onClick = {
                        runAction {
                            val release = update
                            if (release == null) {
                                message = "Проверяем GitHub…"
                                update = withContext(Dispatchers.IO) { GitHubUpdates.check(BuildConfig.VERSION_NAME) }
                                message = update?.let { "Доступна версия ${it.version} · ${it.asset.size / 1048576} МБ" }
                                    ?: "Установлена последняя версия."
                            } else {
                                val existing = apk?.takeIf { it.isFile }
                                message = "Загружаем и проверяем APK…"
                                val file = withContext(Dispatchers.IO) {
                                    if (existing != null) {
                                        GitHubUpdates.validate(context, existing, release)
                                        existing
                                    } else GitHubUpdates.download(context, release) { progress = it }
                                }
                                apk = file
                                if (context.packageManager.canRequestPackageInstalls()) install(file)
                                else {
                                    message = "Разрешите установку из DualHop и вернитесь в приложение."
                                    permission.launch(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                                        Uri.parse("package:${context.packageName}")))
                                }
                            }
                        }
                    }
                ) {
                    Text(when {
                        busy -> "Подождите…"
                        apk != null -> "Установить обновление"
                        update != null -> "Обновить приложение"
                        else -> "Проверить обновления"
                    })
                }
                OutlinedButton(modifier = Modifier.fillMaxWidth(), enabled = !busy, onClick = {
                    runAction {
                        try {
                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://boosty.to/tokyoing/donate")))
                        } catch (_: android.content.ActivityNotFoundException) {
                            message = "Не удалось открыть Boosty. Установите браузер и повторите попытку."
                        }
                    }
                }) { Text("Угостить кофе") }
                TextButton(enabled = !busy, onClick = {
                    runAction { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(GitHubUpdates.WEB + "/releases"))) }
                }) { Text("Релизы на GitHub") }
            }
        },
        confirmButton = { TextButton(onClick = onClose) { Text(if (busy) "Отменить" else "Закрыть") } }
    )
}
