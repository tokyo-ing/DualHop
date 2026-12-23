package com.comssincy.app.core

import android.content.Context
import android.os.FileObserver
import com.comssincy.app.data.ComssRepository
import java.io.RandomAccessFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread

object RootTProxyManager {
    class CleanupFailed(cause: Throwable) : Exception("Не удалось завершить APatch: ${cause.message}", cause)

    private const val CHAIN_PRE = "COMSS_INCY_PRE"
    private const val CHAIN_OUT = "COMSS_INCY_OUT"
    private const val CHAIN_FLT = "COMSS_INCY_FLT"
    private const val ROUTE_TABLE = "100"
    private const val ROUTE_PREF = "100"
    private const val FWMARK = "0x1000000"
    private const val BYPASS_MARK = "0x2000000"

    @Volatile
    private var logObserver: FileObserver? = null

    suspend fun isRootAvailable(): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val proc = ProcessBuilder("su", "-c", "id")
                .redirectErrorStream(true)
                .start()
            proc.outputStream.close()
            val finished = proc.waitFor(4, TimeUnit.SECONDS)
            if (!finished) {
                proc.destroyForcibly()
                proc.inputStream.close()
                return@runCatching false
            }
            val output = proc.inputStream.bufferedReader().use { it.readText() }
            proc.exitValue() == 0 && output.contains("uid=0")
        }.getOrDefault(false)
    }

    // A close event can also result from log truncation. Never infer death from
    // a timeout, a denied su request or a failure to inspect the process.
    suspend fun daemonExited(context: Context): Boolean = withContext(Dispatchers.IO) {
        val pidFile = File(context.filesDir, "singbox.pid")
        val bin = File(context.applicationInfo.nativeLibraryDir, "libsingbox.so")
        val check = """
            pid=$(cat '${pidFile.absolutePath}') || exit 1
            case "${'$'}pid" in ''|*[!0-9]*|0|1) exit 1 ;; esac
            if ! kill -0 "${'$'}pid" 2>/dev/null; then echo exited
            elif exe=$(readlink /proc/${'$'}pid/exe) && [ "${'$'}exe" != '${bin.absolutePath}' ]; then echo exited
            fi
        """.trimIndent()
        runCatching { execRoot(check) == (0 to "exited") }.getOrDefault(false)
    }

    // nohup can outlive the Activity and even the application process.
    suspend fun restore(context: Context, onLog: (String) -> Unit): Boolean = withContext(Dispatchers.IO) {
        val pidFile = File(context.filesDir, "singbox.pid")
        if (!pidFile.exists()) return@withContext false
        val bin = File(context.applicationInfo.nativeLibraryDir, "libsingbox.so")
        val check = """
            pid=$(cat '${pidFile.absolutePath}') || exit 1
            case "${'$'}pid" in ''|*[!0-9]*|0|1) exit 1 ;; esac
            test "$(readlink /proc/${'$'}pid/exe)" = '${bin.absolutePath}' || exit 1
            iptables -t mangle -C OUTPUT -j $CHAIN_OUT
        """.trimIndent()
        if (execRoot(check).first != 0) {
            stop(context, onLog).onFailure { throw CleanupFailed(it) }
            return@withContext false
        }
        startLogTailer(context.applicationContext, File(context.filesDir, "singbox.log"), onLog)
        true
    }

    suspend fun start(
        context: Context,
        configFile: File,
        alreadyStopped: Boolean,
        splitMode: Boolean,
        proxyIps: List<String>,
        excludedUids: List<Int>,
        blockQuicForAi: Boolean,
        interceptProxyIps: Boolean = true,
        onLog: (String) -> Unit
    ): Result<Unit> = withContext(Dispatchers.IO) {
        var launchAttempted = false
        runCatching {
            val bin = File(context.applicationInfo.nativeLibraryDir, "libsingbox.so")
            if (!bin.exists()) {
                error("Не найден бинарник sing-box: ${bin.absolutePath}")
            }

            // Validate config before touching iptables or starting daemon
            val checkRes = execRoot("'${bin.absolutePath}' check -c '${configFile.absolutePath}'")
            if (checkRes.first != 0) {
                error("Ошибка конфига sing-box:\n${checkRes.second}")
            }

            if (!alreadyStopped) stop(context, onLog).onFailure { throw CleanupFailed(it) }
            val pidFile = File(context.filesDir, "singbox.pid")
            val logFile = File(context.filesDir, "singbox.log")
            // Create the file as the app so we can observe writes without a persistent su shell.
            if (logFile.exists()) check(logFile.delete())
            check(logFile.createNewFile())
            val appUid = context.applicationInfo.uid
            val allExcludedUids = (excludedUids + appUid).distinct()

            val launchCmd = buildString {
                appendLine("rm -f '${pidFile.absolutePath}'")
                appendLine("nohup '${bin.absolutePath}' run -c '${configFile.absolutePath}' >> '${logFile.absolutePath}' 2>&1 < /dev/null &")
                appendLine("echo \$! > '${pidFile.absolutePath}'")
            }
            launchAttempted = true
            val launchRes = execRoot(launchCmd)
            if (launchRes.first != 0) {
                error("Не удалось запустить sing-box под root: ${launchRes.second}")
            }

            startLogTailer(context.applicationContext, logFile, onLog)
            Thread.sleep(600)
            val checkPidCmd = "test -s '${pidFile.absolutePath}' && kill -0 \$(cat '${pidFile.absolutePath}') 2>/dev/null"
            if (execRoot(checkPidCmd).first != 0) {
                val tail = execRoot("tail -n 40 '${logFile.absolutePath}'").second
                error("sing-box аварийно завершился:\n$tail")
            }

            val iptablesScript = buildIptablesStartScript(
                tproxyPort = SingBoxConfigGenerator.TPROXY_PORT,
                splitMode = splitMode,
                proxyIps = proxyIps,
                excludedUids = allExcludedUids,
                blockQuicForAi = blockQuicForAi,
                interceptProxyIps = interceptProxyIps
            )
            val iptRes = execRoot(iptablesScript)
            if (iptRes.first != 0) {
                error("Ошибка настройки iptables TPROXY: ${iptRes.second}")
            }

            val modeLabel = when {
                splitMode && interceptProxyIps -> "APatch Split (DNS + Comss IP напрямую)"
                splitMode -> "APatch Split (DNS + Comss через INCY)"
                else -> "APatch Full TPROXY"
            }
            onLog("[$modeLabel] sing-box запущен (порт ${SingBoxConfigGenerator.TPROXY_PORT}, mark=$BYPASS_MARK, excluded UID=${allExcludedUids.joinToString(",")})")
        }.onFailure { failure ->
            if (failure is CleanupFailed) throw failure
            if (launchAttempted) stop(context, onLog).onFailure { throw CleanupFailed(it) }
        }
    }

    suspend fun stop(context: Context, onLog: (String) -> Unit = {}) = withContext(Dispatchers.IO) {
        runCatching {
            val pidFile = File(context.filesDir, "singbox.pid")
            val binary = File(context.applicationInfo.nativeLibraryDir, "libsingbox.so")
            val cleanup = buildString {
                // Remove filter chain
                appendLine("iptables -t filter -D OUTPUT -j $CHAIN_FLT 2>/dev/null || true")
                appendLine("iptables -t filter -F $CHAIN_FLT 2>/dev/null || true")
                appendLine("iptables -t filter -X $CHAIN_FLT 2>/dev/null || true")
                // Remove mangle hooks & chains
                appendLine("iptables -t mangle -D PREROUTING -j $CHAIN_PRE 2>/dev/null || true")
                appendLine("iptables -t mangle -F $CHAIN_PRE 2>/dev/null || true")
                appendLine("iptables -t mangle -X $CHAIN_PRE 2>/dev/null || true")
                appendLine("iptables -t mangle -D OUTPUT -j $CHAIN_OUT 2>/dev/null || true")
                appendLine("iptables -t mangle -F $CHAIN_OUT 2>/dev/null || true")
                appendLine("iptables -t mangle -X $CHAIN_OUT 2>/dev/null || true")
                // Remove policy routing rule
                appendLine("ip rule del fwmark $FWMARK/$FWMARK table $ROUTE_TABLE 2>/dev/null || true")
                appendLine("ip route del local 0.0.0.0/0 dev lo table $ROUTE_TABLE 2>/dev/null || true")
                // A stale PID may have been reused. Check the executable before signalling.
                appendLine("pid=\$(cat '${pidFile.absolutePath}' 2>/dev/null || true)")
                appendLine("case \"\$pid\" in ''|*[!0-9]*|0|1) ;; *)")
                appendLine("if kill -0 \"\$pid\" 2>/dev/null; then")
                appendLine("  exe=\$(readlink /proc/\$pid/exe) || exit 1")
                appendLine("  if [ \"\$exe\" = '${binary.absolutePath}' ]; then")
                appendLine("    kill \"\$pid\" || exit 1")
                appendLine("    n=0")
                appendLine("    while kill -0 \"\$pid\" 2>/dev/null && [ \"\$(readlink /proc/\$pid/exe)\" = \"\$exe\" ]; do")
                appendLine("      [ \"\$n\" -lt 30 ] || exit 1")
                appendLine("      sleep 0.1; n=\$((n+1))")
                appendLine("    done")
                appendLine("  fi")
                appendLine("fi ;; esac")
                appendLine("rm -f '${pidFile.absolutePath}'")
            }
            val result = execRoot(cleanup)
            check(result.first == 0) { "Не удалось остановить APatch: ${result.second}" }
            logObserver?.stopWatching()
            logObserver = null
            onLog("[APatch] Остановлено, правила iptables/ip rule очищены")
        }
    }

    internal fun buildIptablesStartScript(
        tproxyPort: Int,
        splitMode: Boolean,
        proxyIps: List<String>,
        excludedUids: List<Int>,
        blockQuicForAi: Boolean,
        interceptProxyIps: Boolean = true
    ): String = buildString {
        require(proxyIps.all(ComssRepository::isIpv4)) { "Некорректный адрес Comss" }
        appendLine("set -e")

        // Policy routing using high bit so Android netd bits (0..19) stay untouched
        appendLine("ip rule del fwmark $FWMARK/$FWMARK table $ROUTE_TABLE 2>/dev/null || true")
        appendLine("ip route del local 0.0.0.0/0 dev lo table $ROUTE_TABLE 2>/dev/null || true")
        appendLine("ip rule add fwmark $FWMARK/$FWMARK table $ROUTE_TABLE pref $ROUTE_PREF")
        appendLine("ip route add local 0.0.0.0/0 dev lo table $ROUTE_TABLE")

        // Create chains
        appendLine("iptables -t mangle -N $CHAIN_PRE 2>/dev/null || iptables -t mangle -F $CHAIN_PRE")
        appendLine("iptables -t mangle -N $CHAIN_OUT 2>/dev/null || iptables -t mangle -F $CHAIN_OUT")
        appendLine("iptables -t filter -N $CHAIN_FLT 2>/dev/null || iptables -t filter -F $CHAIN_FLT")

        val bypassCidrs = listOf(
            "0.0.0.0/8",
            "10.0.0.0/8",
            "127.0.0.0/8",
            "169.254.0.0/16",
            "172.16.0.0/12",
            "192.168.0.0/16",
            "224.0.0.0/4",
            "240.0.0.0/4"
        )

        // Filter OUTPUT chain: force opportunistic DoT (853) back to UDP:53 and drop QUIC to Comss SNI proxy IPs
        appendLine("iptables -t filter -A $CHAIN_FLT -m mark --mark $BYPASS_MARK/$BYPASS_MARK -j RETURN")
        for (uid in excludedUids) {
            appendLine("iptables -t filter -A $CHAIN_FLT -m owner --uid-owner $uid -j RETURN")
        }
        appendLine("iptables -t filter -A $CHAIN_FLT -p tcp --dport 853 -j REJECT --reject-with tcp-reset")
        appendLine("iptables -t filter -A $CHAIN_FLT -p udp --dport 853 -j REJECT")
        if (blockQuicForAi) {
            for (ip in proxyIps) {
                appendLine("iptables -t filter -A $CHAIN_FLT -d $ip -p udp --dport 443 -j DROP")
            }
        }

        // PREROUTING chain: deliver marked packets to sing-box tproxy-in
        // NOTE: port 53 MUST come before bypassCidrs so Wi-Fi router DNS (e.g. 192.168.1.1:53) is hijacked.
        // Only redirect traffic that our OUTPUT chain explicitly marked.
        appendLine("iptables -t mangle -A $CHAIN_PRE -m mark ! --mark $FWMARK/$FWMARK -j RETURN")
        appendLine("iptables -t mangle -A $CHAIN_PRE -m mark --mark $BYPASS_MARK/$BYPASS_MARK -j RETURN")
        appendLine("iptables -t mangle -A $CHAIN_PRE -p udp --dport 53 -j TPROXY --on-port $tproxyPort --tproxy-mark $FWMARK/$FWMARK")
        appendLine("iptables -t mangle -A $CHAIN_PRE -p tcp --dport 53 -j TPROXY --on-port $tproxyPort --tproxy-mark $FWMARK/$FWMARK")
        for (cidr in bypassCidrs) {
            appendLine("iptables -t mangle -A $CHAIN_PRE -d $cidr -j RETURN")
        }
        if (splitMode) {
            if (interceptProxyIps) {
                for (ip in proxyIps) {
                    appendLine("iptables -t mangle -A $CHAIN_PRE -d $ip -p tcp -j TPROXY --on-port $tproxyPort --tproxy-mark $FWMARK/$FWMARK")
                    appendLine("iptables -t mangle -A $CHAIN_PRE -d $ip -p udp -j TPROXY --on-port $tproxyPort --tproxy-mark $FWMARK/$FWMARK")
                }
            }
        } else {
            appendLine("iptables -t mangle -A $CHAIN_PRE -p tcp -j TPROXY --on-port $tproxyPort --tproxy-mark $FWMARK/$FWMARK")
            appendLine("iptables -t mangle -A $CHAIN_PRE -p udp -j TPROXY --on-port $tproxyPort --tproxy-mark $FWMARK/$FWMARK")
        }

        // OUTPUT chain: mark selected traffic with high bit only (--set-xmark) so netd bits stay intact
        // NOTE: port 53 MUST come before bypassCidrs so Wi-Fi router DNS (e.g. 192.168.1.1:53) is hijacked.
        appendLine("iptables -t mangle -A $CHAIN_OUT -m mark --mark $BYPASS_MARK/$BYPASS_MARK -j RETURN")
        for (uid in excludedUids) {
            appendLine("iptables -t mangle -A $CHAIN_OUT -m owner --uid-owner $uid -j RETURN")
        }
        appendLine("iptables -t mangle -A $CHAIN_OUT -p udp --dport 53 -j MARK --set-xmark $FWMARK/$FWMARK")
        appendLine("iptables -t mangle -A $CHAIN_OUT -p tcp --dport 53 -j MARK --set-xmark $FWMARK/$FWMARK")
        for (cidr in bypassCidrs) {
            appendLine("iptables -t mangle -A $CHAIN_OUT -d $cidr -j RETURN")
        }
        if (splitMode) {
            if (interceptProxyIps) {
                for (ip in proxyIps) {
                    appendLine("iptables -t mangle -A $CHAIN_OUT -d $ip -p tcp -j MARK --set-xmark $FWMARK/$FWMARK")
                    appendLine("iptables -t mangle -A $CHAIN_OUT -d $ip -p udp -j MARK --set-xmark $FWMARK/$FWMARK")
                }
            }
        } else {
            appendLine("iptables -t mangle -A $CHAIN_OUT -p tcp -j MARK --set-xmark $FWMARK/$FWMARK")
            appendLine("iptables -t mangle -A $CHAIN_OUT -p udp -j MARK --set-xmark $FWMARK/$FWMARK")
        }

        // Attach chains
        appendLine("iptables -t filter -D OUTPUT -j $CHAIN_FLT 2>/dev/null || true")
        appendLine("iptables -t filter -I OUTPUT -j $CHAIN_FLT")
        appendLine("iptables -t mangle -D PREROUTING -j $CHAIN_PRE 2>/dev/null || true")
        appendLine("iptables -t mangle -I PREROUTING -j $CHAIN_PRE")
        appendLine("iptables -t mangle -D OUTPUT -j $CHAIN_OUT 2>/dev/null || true")
        appendLine("iptables -t mangle -I OUTPUT -j $CHAIN_OUT")
    }

    private fun startLogTailer(app: Context, logFile: File, onLog: (String) -> Unit) {
        val observer = object : FileObserver(logFile, FileObserver.MODIFY or FileObserver.CLOSE_WRITE) {
            private var offset = 0L
            private var pending = ""

            override fun onEvent(event: Int, path: String?) {
                if (logObserver !== this) return
                if (event and FileObserver.MODIFY != 0) drain()
                if (event and FileObserver.CLOSE_WRITE != 0) {
                    ConnectionController.onRootLogClosed(app) { logObserver === this }
                }
            }

            @Synchronized
            fun drain() {
                runCatching {
                    RandomAccessFile(logFile, "r").use { file ->
                        val end = file.length()
                        if (offset > end || end - offset > 32768) {
                            offset = (end - 32768).coerceAtLeast(0)
                            pending = ""
                        }
                        if (end == offset) return
                        file.seek(offset)
                        val bytes = ByteArray((end - offset).toInt())
                        file.readFully(bytes)
                        offset = end
                        // The daemon opens with O_APPEND. Keep the disk log bounded
                        // while the application process is monitoring it.
                        if (end >= 2 * 1024 * 1024 && file.length() == end) {
                            RandomAccessFile(logFile, "rw").use { it.setLength(0) }
                            offset = 0
                        }
                        val lines = (pending + bytes.decodeToString()).split('\n')
                        pending = lines.last().takeLast(4096)
                        lines.dropLast(1).takeLast(250).filter { it.isNotBlank() }
                            .forEach { onLog("[sing-box] $it") }
                    }
                }
            }
        }
        logObserver?.stopWatching()
        logObserver = observer
        observer.startWatching()
        observer.drain()
    }

    private fun execRoot(script: String): Pair<Int, String> {
        val proc = ProcessBuilder("su", "-c", script)
            .redirectErrorStream(true)
            .start()
        proc.outputStream.close()
        val buf = StringBuilder()
        val readerThread = thread(isDaemon = true, name = "su-output-reader") {
            runCatching {
                proc.inputStream.bufferedReader().use { r ->
                    val chunk = CharArray(4096)
                    while (true) {
                        val n = r.read(chunk)
                        if (n <= 0) break
                        synchronized(buf) {
                            if (buf.length < 32768) buf.append(chunk, 0, n)
                        }
                    }
                }
            }
        }
        val ok = proc.waitFor(12, TimeUnit.SECONDS)
        if (!ok) {
            proc.destroyForcibly()
            readerThread.join(300)
            return -1 to "Таймаут выполнения su-команды"
        }
        readerThread.join(1000)
        val output = synchronized(buf) { buf.toString().trim() }
        return proc.exitValue() to output
    }
}
