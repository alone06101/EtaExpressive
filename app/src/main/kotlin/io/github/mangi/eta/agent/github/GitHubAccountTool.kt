package io.github.mangi.eta.agent.github

import android.content.Context
import io.github.mangi.eta.agent.model.AgentToolSchema
import java.io.File
import org.json.JSONArray
import org.json.JSONObject

/**
 * 只读的 GitHub 账号探测工具。
 *
 * 模型过去被问「你连了 GitHub 没」时答不出来：登录态在 App 私有存储里，终端凭证只在
 * 各发行版 rootfs/root，而读 token 本身既不安全也没有工具。这里只暴露三类可公开信息：
 * 是否已登录、登录名与绑定时间、每个 Linux 发行版里凭据文件是否存在——不返回 token。
 */
internal object GitHubAccountTool {
    const val NAME = "github_account"

    fun appendTo(target: JSONArray) {
        target.put(
            AgentToolSchema.function(
                name = NAME,
                description = "只读查询 GitHub 账号状态：是否已登录、登录名、终端凭据是否已同步到各 Linux 发行版。" +
                    "不返回 token；需要执行 git 操作时直接调用 terminal 跑 git，credential.helper 会自动取用。",
                parameters = JSONObject().put("type", "object").put("properties", JSONObject()),
            ),
        )
    }

    /**
     * 在线校验 token 是否还有效：401 表示已被撤销/过期，需要重新登录。
     * 只读 GET /user，不打任何写接口；网络失败按“未知”返回，不当成失效。
     */
    private fun verifyToken(token: String): String? = runCatching {
        val request = okhttp3.Request.Builder()
            .url("https://api.github.com/user")
            .header("Authorization", "Bearer " + token)
            .header("Accept", "application/vnd.github+json")
            .header("User-Agent", "eta-android")
            .build()
        io.github.mangi.eta.agent.model.AgentHttpClient.client.newCall(request).execute().use { response ->
            when {
                response.isSuccessful -> null
                response.code == 401 -> "授权已失效（HTTP 401）：请重新登录 GitHub"
                else -> "校验未通过（HTTP " + response.code + "）"
            }
        }
    }.getOrElse { error -> "校验失败：" + (error.message ?: "网络错误") }

    fun run(context: Context): String {
        val account = runCatching { GitHubAccountManager.account(context) }.getOrNull()
        val environments = File(context.filesDir, "terminal").listFiles().orEmpty().mapNotNull { dir ->
            val home = File(dir, "rootfs/root")
            if (!home.isDirectory) return@mapNotNull null
            JSONObject()
                .put("distribution", dir.name)
                .put("home", home.absolutePath)
                .put("credentialsFile", File(home, ".git-credentials").isFile)
                .put("gitconfig", File(home, ".gitconfig").isFile)
                .put("ghHostsFile", File(home, ".config/gh/hosts.yml").isFile)
        }
        val tokenCheck = account?.token?.takeIf { it.isNotBlank() }?.let { verifyToken(it) }
        return JSONObject()
            .put("ok", true)
            .put("loggedIn", account != null)
            .put("tokenValid", if (account == null) false else tokenCheck == null)
            .put("tokenCheck", tokenCheck ?: if (account == null) "未登录" else "有效")
            .put("login", account?.login ?: "")
            .put("linkedAtMillis", account?.linkedAtMillis ?: 0L)
            .put("tokenAvailableToModel", false)
            .put("environments", JSONArray(environments))
            .put(
                "note",
                if (environments.isEmpty()) "尚未安装 Linux 环境，终端里也没有 git 凭证" +
                    "（设置 → GitHub → 同步到终端 只对已安装的发行版生效）"
                else "终端凭证只写在各发行版 rootfs/root；请在 terminal(environment=linux) 里直接跑 git，不要读取 token",
            )
            .toString()
    }
}
