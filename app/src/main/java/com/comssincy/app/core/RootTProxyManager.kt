package com.comssincy.app.core

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread

object RootTProxyManager {
    private const val CHAIN_PRE = "COMSS_INCY_PRE"
    private const val CHAIN_OUT = "COMSS_INCY_OUT"
    private const val CHAIN_FLT = "COMSS_INCY_FLT"
    private const val ROUTE_TABLE = "100"
    private const val ROUTE_PREF = "100"
    private const val FWMARK = "0x1000000"
    private const val BYPASS_MARK = "0x2000000"

    @Volatile
    private var logTailThread: Thread? = null

    @Volatile
    private var tailRunning = false

    suspend fun isRootAvailable(): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val proc = ProcessBuilder("su", "-c", "id")
                .redirectErrorStream(true)
                .start()
            val finished = proc.waitFor(4, TimeUnit.SECONDS)
            if (!finished) {
                proc.destroyForcibly()
                return@runCatching false
            }
            val output = proc.inputStream.bufferedReader().readText()
            proc.exitValue() == 0 && output.contains("uid=0")
        }.getOrDefault(false)
    }

    suspend fun start(
        context: Context,
        configFile: File,
        splitMode: Boolean,
        proxyIps: List<String>,
        excludedUids: List<Int>,
        blockQuicForAi: Boolean,
        interceptProxyIps: Boolean = true,
        onLog: (String) -> Unit
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            stop(onLog)

            val bin = File(context.applicationInfo.nativeLibraryDir, "libsingbox.so")
            if (!bin.exists()) {
                error("Не найден бинарник sing-box: ${bin.absolutePath}")
            }

            // Validate config before touching iptables or starting daemon
            val checkRes = execRoot("'${bin.absolutePath}' check -c '${configFile.absolutePath}'")
            if (checkRes.first != 0) {
                error("Ошибка конфига sing-box:\n${checkRes.second}")
            }

            val pidFile = File(context.filesDir, "singbox.pid")
            val logFile = File(context.filesDir, "singbox.log")
            val appUid = context.applicationInfo.uid
            val allExcludedUids = (excludedUids + appUid).distinct()

            val launchCmd = buildString {
                appendLine("rm -f '${logFile.absolutePath}' '${pidFile.absolutePath}'")
                appendLine("nohup '${bin.absolutePath}' run -c '${configFile.absolutePath}' > '${logFile.absolutePath}' 2>&1 < /dev/null &")
                appendLine("echo \$! > '${pidFile.absolutePath}'")
            }
            val launchRes = execRoot(launchCmd)
            if (launchRes.first != 0) {
                error("Не удалось запустить sing-box под root: ${launchRes.second}")
            }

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
                stop(onLog)
                error("Ошибка настройки iptables TPROXY: ${iptRes.second}")
            }

            startLogTailer(logFile, onLog)
            val modeLabel = when {
                splitMode && interceptProxyIps -> "APatch Split (DNS + Comss IP напрямую)"
                splitMode -> "APatch Split (DNS + Comss через INCY)"
                else -> "APatch Full TPROXY"
            }
            onLog("[$modeLabel] sing-box запущен (порт ${SingBoxConfigGenerator.TPROXY_PORT}, mark=$BYPASS_MARK, excluded UID=${allExcludedUids.joinToString(",")})")
        }
    }

    suspend fun stop(onLog: (String) -> Unit = {}) = withContext(Dispatchers.IO) {
        runCatching {
            stopLogTailer()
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
                appendLine("ip rule del pref $ROUTE_PREF 2>/dev/null || true")
                appendLine("ip rule del fwmark $FWMARK/$FWMARK table $ROUTE_TABLE 2>/dev/null || true")
                appendLine("ip route flush table $ROUTE_TABLE 2>/dev/null || true")
                // Kill running libsingbox.so processes
                appendLine("pkill -f libsingbox.so 2>/dev/null || true")
            }
            execRoot(cleanup)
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
        appendLine("set -e")

        // Policy routing using high bit so Android netd bits (0..19) stay untouched
        appendLine("ip rule del pref $ROUTE_PREF 2>/dev/null || true")
        appendLine("ip rule del fwmark $FWMARK/$FWMARK table $ROUTE_TABLE 2>/dev/null || true")
        appendLine("ip route flush table $ROUTE_TABLE 2>/dev/null || true")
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

    @Volatile
    private var tailProcess: Process? = null

    private fun startLogTailer(logFile: File, onLog: (String) -> Unit) {
        stopLogTailer()
        tailRunning = true
        logTailThread = thread(isDaemon = true, name = "singbox-root-log") {
            runCatching {
                val proc = ProcessBuilder("su", "-c", "tail -n 30 -f '${logFile.absolutePath}'")
                    .redirectErrorStream(true)
                    .start()
                tailProcess = proc
                val reader = proc.inputStream.bufferedReader()
                while (tailRunning) {
                    val line = reader.readLine() ?: break
                    if (line.isNotBlank()) onLog("[sing-box] $line")
                }
                proc.destroyForcibly()
            }
        }
    }

    private fun stopLogTailer() {
        tailRunning = false
        runCatching { tailProcess?.destroyForcibly() }
        tailProcess = null
        logTailThread?.interrupt()
        logTailThread = null
    }

    private fun execRoot(script: String): Pair<Int, String> {
        val proc = ProcessBuilder("su", "-c", script)
            .redirectErrorStream(true)
            .start()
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
