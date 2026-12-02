package io.github.mangi.eta.agent.github

import android.content.Context
import io.github.mangi.eta.core.AndroidAgentLogger
import java.util.Base64

/**
 * 把 GitHub 凭据同步进 Linux 终端，让 git / gh 直接可用。
 *
 * 写三处：
 *  - `~/.git-credentials` + `.gitconfig` 的 credential.helper = store：不依赖 gh 也能 clone/push
 *  - `~/.config/gh/hosts.yml`：装了 gh 时 gh 命令一并可用
 *
 * 用 root 写：Linux 环境里的 /root 归 chroot 的 root 所有，App 自己的 uid 写不进去。
 * 脚本内容只由常量与 base64 编码后的凭据组成，命令不拼接用户输入。
 */
internal object GitHubTerminalSync {
    data class Result(
        val ok: Boolean,
        val detail: String = "",
    )

    fun sync(context: android.content.Context, login: String, token: String): Result {
        if (login.isBlank() || token.isBlank()) return Result(false, "账号或令牌为空")
        // Linux 环境是 rootfs（files/terminal/<发行版>/rootfs），宿主机的 / 是只读的，
        // 旧实现 mkdir -p /root 必然失败。这里直接定位已安装发行的 rootfs/root。
        val targets = java.io.File(context.filesDir, "terminal").listFiles()
            ?.mapNotNull { dir -> java.io.File(dir, "rootfs/root").takeIf { it.isDirectory } }
            .orEmpty()
        if (targets.isEmpty()) return Result(false, "还没有安装 Linux 环境")
        val safeLogin = login.replace(Regex("[^A-Za-z0-9-]"), "")
        if (safeLogin.isBlank()) return Result(false, "账号名不合法")
        val credentials = encode("https://x-access-token:" + token + "@github.com\n")
        val hosts = encode(
            "github.com:\n    user: " + safeLogin + "\n    oauth_token: " + token +
                "\n    git_protocol: https\n",
        )
        val script = buildString {
            append("set -e\n")
            targets.forEach { home ->
                val root = home.absolutePath
                append("mkdir -p '").append(root).append("/.config/gh'\n")
                append("printf %s '").append(credentials)
                    .append("' | base64 -d > '").append(root).append("/.git-credentials'\n")
                append("chmod 600 '").append(root).append("/.git-credentials'\n")
                append("[ -f '").append(root).append("/.gitconfig' ] || : > '")
                    .append(root).append("/.gitconfig'\n")
                append("grep -q 'credential \"https://github.com\"' '")
                    .append(root).append("/.gitconfig' 2>/dev/null || ")
                append("printf '\\n[credential \"https://github.com\"]\\n\\thelper = store\\n' >> '")
                    .append(root).append("/.gitconfig'\n")
                append("grep -q '^[[:space:]]*email' '").append(root)
                    .append("/.gitconfig' 2>/dev/null || ")
                append("printf '\\n[user]\\n\\tname = ").append(safeLogin)
                append("\\n\\temail = ").append(safeLogin)
                    .append("@users.noreply.github.com\\n' >> '").append(root).append("/.gitconfig'\n")
                append("chmod 600 '").append(root).append("/.gitconfig'\n")
                append("printf %s '").append(hosts).append("' | base64 -d > '")
                    .append(root).append("/.config/gh/hosts.yml'\n")
                append("chmod 600 '").append(root).append("/.config/gh/hosts.yml'\n")
            }
        }
        return runCatching {
            val process = ProcessBuilder("su", "-c", script).redirectErrorStream(true).start()
            val output = process.inputStream.bufferedReader().use { it.readText() }
            val finished = process.waitFor()
            if (finished == 0) Result(true, "已写入 " + targets.joinToString { it.absolutePath }) else Result(false, output.take(300))
        }.getOrElse { failure ->
            AndroidAgentLogger.warn("GitHub terminal sync failed: " + (failure.message ?: "unknown"))
            Result(false, failure.message ?: "写入失败")
        }
    }

    private fun encode(text: String): String =
        Base64.getEncoder().encodeToString(text.toByteArray(Charsets.UTF_8))
}
