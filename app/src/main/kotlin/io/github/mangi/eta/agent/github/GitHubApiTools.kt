package io.github.mangi.eta.agent.github

import android.content.Context
import io.github.mangi.eta.agent.model.AgentToolSchema
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject

/**
 * GitHub 只读工具集。
 *
 * 全部是 GET，不产生任何写操作；结果是裁剪过的摘要（标题/编号/状态/时间），
 * 避免把完整 API JSON 塞进上下文。token 由 [GitHubTokenCipher] 解密，不落日志。
 */
internal object GitHubApiTools {
    const val REPO = "github_repo"
    const val PR = "github_pr"
    const val ISSUE = "github_issue"
    const val ACTIONS = "github_actions"

    private const val API = "https://api.github.com"
    private const val MAX_ITEMS = 10

    val names: Set<String> = setOf(REPO, PR, ISSUE, ACTIONS)

    fun appendTo(target: JSONArray) {
        target.put(
            schema(
                REPO,
                "只读查看 GitHub 仓库：不传 repo 时列出当前账号的仓库，传 owner/name 时返回该仓库摘要。",
                repoParam(required = false),
            ),
        )
        target.put(
            schema(
                PR,
                "只读查看 Pull Request：传 repo 列出最近的 PR，再传 number 看单个 PR 的状态与合并情况。",
                merged(repoParam(required = true), numberParam(), stateParam()),
            ),
        )
        target.put(
            schema(
                ISSUE,
                "只读查看 Issue：传 repo 列出最近的 issue，再传 number 看单个 issue。",
                merged(repoParam(required = true), numberParam(), stateParam()),
            ),
        )
        target.put(
            schema(
                ACTIONS,
                "只读查看 GitHub Actions 工作流运行：最近若干次 run 的结论、分支与耗时。",
                merged(repoParam(required = true), numberParam("最多返回几条，默认 10")),
            ),
        )
    }

    fun run(context: Context, name: String, args: JSONObject): String {
        val repo = args.optString("repo").trim()
        val number = args.optInt("number", 0)
        val state = args.optString("state").ifBlank { "open" }
        return runBlocking {
            val token = GitHubAccountManager.account(context)?.token.orEmpty()
            if (token.isBlank()) return@runBlocking error("未登录 GitHub：请先在设置里绑定账号")
            when (name) {
                REPO -> if (repo.isBlank()) {
                    get(token, "/user/repos?per_page=" + MAX_ITEMS + "&sort=updated", arraySummary())
                } else {
                    get(token, "/repos/" + repo, objectSummary())
                }
                PR -> if (number == 0) {
                    get(token, "/repos/" + repo + "/pulls?state=" + state + "&per_page=" + MAX_ITEMS, arraySummary())
                } else {
                    get(token, "/repos/" + repo + "/pulls/" + number, objectSummary())
                }
                ISSUE -> if (number == 0) {
                    get(token, "/repos/" + repo + "/issues?state=" + state + "&per_page=" + MAX_ITEMS, arraySummary())
                } else {
                    get(token, "/repos/" + repo + "/issues/" + number, objectSummary())
                }
                ACTIONS -> get(
                    token,
                    "/repos/" + repo + "/actions/runs?per_page=" + minOf(number.takeIf { it > 0 } ?: MAX_ITEMS, 30),
                    arraySummary(),
                )
                else -> error("未知的 GitHub 工具：" + name)
            }
        }
    }

    private fun get(token: String, path: String, trim: (JSONObject) -> JSONObject): String {
        val request = okhttp3.Request.Builder()
            .url(API + path)
            .header("Authorization", "Bearer " + token)
            .header("Accept", "application/vnd.github+json")
            .header("User-Agent", "eta-android")
            .build()
        io.github.mangi.eta.agent.model.AgentHttpClient.client.newCall(request).execute().use { response ->
            val body = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                return JSONObject()
                    .put("ok", false)
                    .put("status", response.code)
                    .put("message", if (response.code == 401) "授权已失效，请重新登录 GitHub" else body.take(300))
                    .toString()
            }
            val parsed = runCatching { JSONObject(body) }.getOrNull()
                ?: runCatching { JSONArray(body) }.getOrNull()
            val items = when (parsed) {
                is JSONArray -> JSONArray().also { array ->
                    for (index in 0 until minOf(parsed.length(), MAX_ITEMS)) {
                        parsed.optJSONObject(index)?.let { array.put(trim(it)) }
                    }
                }
                is JSONObject -> {
                    // /actions/runs 这类端点返回的是对象包数组（total_count + workflow_runs），
                    // 直接按对象摘要处理会把数组整段丢掉，工具于是返回空。
                    val nested = parsed.optJSONArray("workflow_runs")
                        ?: parsed.optJSONArray("items")
                    if (nested != null) {
                        JSONArray().also { array ->
                            for (index in 0 until minOf(nested.length(), MAX_ITEMS)) {
                                nested.optJSONObject(index)?.let { array.put(trim(it)) }
                            }
                        }
                    } else {
                        trim(parsed)
                    }
                }
                else -> JSONObject()
            }
            return JSONObject()
                .put("ok", true)
                .put("path", path)
                .put("data", items)
                .toString()
        }
    }

    private fun arraySummary(): (JSONObject) -> JSONObject = { source ->
        JSONObject().also { out ->
            putIf(out, "name", source.opt("name") ?: source.opt("title"))
            putIf(out, "full_name", source.opt("full_name"))
            putIf(out, "number", source.opt("number"))
            putIf(out, "state", source.opt("state"))
            putIf(out, "merged", source.opt("merged"))
            putIf(out, "draft", source.opt("draft"))
            putIf(out, "private", source.opt("private"))
            putIf(out, "branch", source.opt("head_branch") ?: source.optJSONObject("head")?.opt("ref"))
            putIf(out, "conclusion", source.opt("conclusion") ?: source.opt("status"))
            putIf(out, "updated_at", source.opt("updated_at") ?: source.opt("created_at"))
            putIf(out, "url", source.opt("html_url"))
        }
    }

    private fun objectSummary(): (JSONObject) -> JSONObject = { source ->
        arraySummary().invoke(source).also { out ->
            putIf(out, "description", source.opt("description") ?: source.opt("body"))
            putIf(out, "language", source.opt("language"))
            putIf(out, "stars", source.opt("stargazers_count"))
            putIf(out, "open_issues", source.opt("open_issues_count"))
            putIf(out, "default_branch", source.opt("default_branch"))
        }
    }

    private fun putIf(target: JSONObject, key: String, value: Any?) {
        if (value != null && value != JSONObject.NULL) target.put(key, value)
    }

    private fun repoParam(required: Boolean): JSONObject = JSONObject()
        .put("type", "string")
        .put("description", "owner/name，例如 alone06101/EtaExpressive" + if (required) "" else "；留空则列出你的仓库")

    private fun numberParam(description: String = "编号：传了就查单条，不传就列表"): JSONObject =
        JSONObject().put("type", "integer").put("description", description)

    private fun stateParam(): JSONObject = JSONObject()
        .put("type", "string")
        .put("description", "open / closed / all，默认 open")

    private fun merged(vararg parts: JSONObject): JSONObject {
        val properties = JSONObject()
        val names = listOf("repo", "number", "state")
        parts.forEachIndexed { index, part ->
            if (index < names.size) properties.put(names[index], part)
        }
        return JSONObject().put("type", "object").put("properties", properties)
    }

    private fun schema(name: String, description: String, parameters: JSONObject): JSONObject =
        AgentToolSchema.function(name = name, description = description, parameters = parameters)
}
