package io.github.mangi.eta.agent.model

import android.content.Context
import io.github.mangi.eta.agent.runtime.AgentRunController
import io.github.mangi.eta.agent.terminal.InstallerShellRunner
import io.github.mangi.eta.agent.terminal.LinuxDistribution
import io.github.mangi.eta.agent.terminal.LinuxEnvironmentPaths
import io.github.mangi.eta.core.AndroidAgentLogger
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import io.github.mangi.eta.agent.terminal.terminalEnvironment

/**
 * adb 工具：把 adb 命令转交给 Linux 环境执行。
 *
 * 不自己实现 adb 协议，只做参数校验与拼装；命令在有 rootfs 的环境里跑，
 * 因此 PRoot 与 chroot 都能用。所有用户提供的片段都做白名单校验，避免命令注入。
 */
internal class AgentAdbTool(
    private val context: Context,
    private val distribution: LinuxDistribution,
    private val controller: AgentRunController,
) {
    fun execute(args: JSONObject): AgentModelClient.ToolResult {
        controller.throwIfCancelled()
        val rootfs = LinuxEnvironmentPaths.rootfsDir(context, distribution)
        if (!LinuxEnvironmentPaths.rootfsReady(rootfs.absolutePath)) {
            return failure("ADB_NO_LINUX", "Linux 环境未就绪：请先安装基础环境，再安装 adb 客户端工具档")
        }
        val action = args.optString("action").trim()
        val device = sanitizeSerial(args.optString("device"))
        val command = when (action) {
            "devices" -> "adb devices -l"
            "connect" -> {
                val host = args.optString("host").trim()
                if (!HOST.matches(host)) return failure("ADB_BAD_HOST", "host 只允许 IP:端口 形式")
                "adb connect " + host
            }
            "disconnect" -> "adb disconnect"
            "shell" -> {
                val body = args.optString("command").trim()
                if (body.isEmpty()) return failure("ADB_BAD_COMMAND", "shell 需要提供 command")
                adbPrefix(device) + " shell " + shellQuote(body)
            }
            "install" -> {
                val path = args.optString("apk_path").trim()
                if (!APK_PATH.matches(path)) return failure("ADB_BAD_APK", "apk_path 必须是绝对路径且不含空格")
                adbPrefix(device) + " install -r " + path
            }
            "logcat" -> {
                val lines = args.optInt("lines", 200).coerceIn(20, 500)
                adbPrefix(device) + " logcat -d -t " + lines
            }
            else -> return failure("ADB_BAD_ACTION", "不支持的动作：" + action)
        }
        val result = runBlocking {
            InstallerShellRunner.run(
                command = command,
                timeoutSeconds = 180,
                environment = distribution.terminalEnvironment,
                linuxRootfsPath = rootfs.absolutePath,
            )
        }
        AndroidAgentLogger.info(
            "adb tool: action=" + action + " exitCode=" + result.exitCode,
        )
        val payload = JSONObject()
            .put("ok", result.exitCode == 0)
            .put("exit_code", result.exitCode)
            .put("command", command)
            .put("output", result.output.takeLast(4_000))
        return AgentModelClient.ToolResult(content = payload.toString())
    }

    private fun adbPrefix(device: String?): String =
        if (device.isNullOrBlank()) "adb" else "adb -s " + device

    private fun sanitizeSerial(raw: String): String? {
        val value = raw.trim()
        if (value.isEmpty()) return null
        return if (SERIAL.matches(value)) value else null
    }

    /** 单引号包裹并把内部单引号转义，防止在目标 shell 里越界执行。 */
    private fun shellQuote(command: String): String =
        "'" + command.replace("'", "'\\''") + "'"

    private fun failure(code: String, message: String): AgentModelClient.ToolResult =
        AgentModelClient.ToolResult(
            content = JSONObject().put("ok", false).put("code", code).put("message", message).toString(),
        )

    private companion object {
        private val HOST = Regex("^[A-Za-z0-9.-]+:[0-9]{1,5}$")
        private val SERIAL = Regex("^[A-Za-z0-9._:-]{1,64}$")
        private val APK_PATH = Regex("^/[A-Za-z0-9._/+-]{1,512}$")
    }
}
