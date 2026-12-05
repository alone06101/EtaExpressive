package io.github.mangi.eta.agent.device

import io.github.mangi.eta.core.AndroidAgentLogger
import java.util.concurrent.TimeUnit

/**
 * 本机 ADB over Wi-Fi 开关。
 *
 * 只做三件事：读当前端口、开启（5555）、关闭（-1）。开关本身要有 Root：
 * adbd 由 init 托管，改 service.adb.tcp.port 后需要 stop/start adbd 才生效。
 * 端口长期开着等于把调试口暴露在局域网，界面上必须能一键关闭。
 */
internal object AdbTcpController {
    const val PORT = 5555

    data class Status(val enabled: Boolean, val port: Int)

    fun status(): Status {
        val raw = runRoot("getprop service.adb.tcp.port").trim()
        val port = raw.toIntOrNull() ?: -1
        return Status(enabled = port > 0, port = port)
    }

    fun enable(): Result<Status> = apply(
        "setprop persist.adb.tcp.port $PORT; setprop service.adb.tcp.port $PORT; stop adbd; start adbd",
    ).mapCatching { status().also { if (!it.enabled || !portListening()) error(portNotListening()) } }

    fun disable(): Result<Status> = apply(
        "setprop persist.adb.tcp.port -1; setprop service.adb.tcp.port -1; stop adbd; start adbd",
    ).map { status() }

    /** 端口是否真的在监听：只看属性会被「属性设了但 adbd 没起监听」骗过去。 */
    private fun portListening(): Boolean = runCatching {
        // 5555 = 0x15B3；/proc/net/tcp(6) 的本地地址列形如 00000000:15B3。
        val dump = ProcessBuilder("su", "-c", "cat /proc/net/tcp /proc/net/tcp6")
            .redirectErrorStream(true)
            .start()
        val text = dump.inputStream.bufferedReader().readText()
        dump.waitFor(5, TimeUnit.SECONDS)
        text.contains(":15B3", ignoreCase = true)
    }.getOrDefault(false)

    private fun portNotListening(): String =
        "端口未在监听：已设置属性但 adbd 没有开启 TCP 监听。" +
            "该机型可能需要 root 版 adbd，或改用系统「无线调试」配对。"

    private fun apply(script: String): Result<Unit> = runCatching {
        val process = ProcessBuilder("su", "-c", script).redirectErrorStream(true).start()
        val finished = process.waitFor(20, TimeUnit.SECONDS)
        val output = runCatching { process.inputStream.bufferedReader().readText() }.getOrDefault("")
        AndroidAgentLogger.info(
            "adb tcp: script=" + script + " finished=" + finished + " exit=" + process.exitValue(),
        )
        if (!finished) error("操作超时，请确认 Root 可用")
        if (process.exitValue() != 0) error(output.take(200).ifBlank { "执行失败（exit ${process.exitValue()}）" })
    }

    private fun runRoot(script: String): String = runCatching {
        val process = ProcessBuilder("su", "-c", script).redirectErrorStream(true).start()
        val text = process.inputStream.bufferedReader().readText()
        process.waitFor(10, TimeUnit.SECONDS)
        text
    }.getOrDefault("")
}
