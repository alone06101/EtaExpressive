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

    fun enable(): Result<Status> = apply("setprop service.adb.tcp.port $PORT; stop adbd; start adbd")
        .map { status() }

    fun disable(): Result<Status> = apply("setprop service.adb.tcp.port -1; stop adbd; start adbd")
        .map { status() }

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
