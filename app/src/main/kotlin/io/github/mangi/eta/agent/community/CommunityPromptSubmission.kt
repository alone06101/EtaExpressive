package io.github.mangi.eta.agent.community

import java.net.URLEncoder

/** 投稿一份本地社区提示词所需的全部材料：正文、索引片段、issue 文案与两条预填链接。 */
internal data class CommunityPromptSubmission(
    val id: String,
    val presetPath: String,
    val presetJson: String,
    val indexEntryJson: String,
    val issueTitle: String,
    val issueBody: String,
    val issueUrl: String,
    val newFileUrl: String,
)

/**
 * 投稿流的离线部分：把本地预设整理成仓库要的形态（`community/prompts/presets/<id>.json` +
 * `index.json` 条目），再生成 GitHub 预填链接（issue 正文 / 新建文件页面）。
 *
 * 链接只带 `title` / `body` / `filename` / `value` 参数，走 GitHub 自带登录态，不碰 token。
 */
internal object CommunityPromptSubmissionBuilder {
    const val DEFAULT_REPO = "alone06101/EtaExpressive"
    const val DEFAULT_BRANCH = "main"

    fun prepare(
        id: String,
        presetJson: String,
        author: String = "",
        repo: String = DEFAULT_REPO,
        branch: String = DEFAULT_BRANCH,
    ): CommunityPromptSubmission {
        if (!CommunityPromptIndexParser.isValidId(id)) {
            throw CommunityPromptException("提示词 id 不合法：$id")
        }
        val pretty = prettyPrint(presetJson)
        val name = extractString(presetJson, "name").ifBlank { id }
        val description = extractString(presetJson, "description")
        val version = extractVersion(presetJson)
        val presetPath = "community/prompts/presets/$id.json"
        val entry = buildString {
            append("    {\n")
            append("      \"id\": \"").append(id).append("\",\n")
            append("      \"name\": \"").append(escape(name)).append("\",\n")
            append("      \"description\": \"").append(escape(description)).append("\",\n")
            append("      \"author\": \"").append(escape(author.trim())).append("\",\n")
            append("      \"version\": ").append(version).append(",\n")
            append("      \"downloadPath\": \"presets/").append(id).append(".json\"\n")
            append("    }")
        }
        val title = "prompt: $name ($id)"
        val body = buildString {
            append("### 投稿内容\n\n")
            append("- id: `$id`\n")
            append("- 名称: $name\n")
            if (description.isNotBlank()) append("- 说明: $description\n")
            if (author.isNotBlank()) append("- 作者: $author\n")
            append("- 版本: $version\n")
            append("\n### 要新增的文件\n\n")
            append("1. `$presetPath`（正文见下）\n")
            append("2. `community/prompts/index.json` 追加条目：\n\n")
            append("```json\n").append(entry).append("\n```\n")
            append("\n```json\n").append(pretty).append("\n```\n")
        }
        return CommunityPromptSubmission(
            id = id,
            presetPath = presetPath,
            presetJson = pretty,
            indexEntryJson = entry,
            issueTitle = title,
            issueBody = body,
            issueUrl = "https://github.com/$repo/issues/new?title=${encode(title)}&body=${encode(body)}",
            newFileUrl = "https://github.com/$repo/new/$branch?filename=${encode(presetPath)}&value=${encode(pretty)}",
        )
    }

    private fun encode(value: String): String =
        URLEncoder.encode(value, "UTF-8").replace("+", "%20")

    private fun extractString(raw: String, key: String): String = runCatching {
        org.json.JSONObject(raw).optString(key).trim()
    }.getOrDefault("")

    private fun extractVersion(raw: String): Int = runCatching {
        org.json.JSONObject(raw).optInt("version", 1).coerceAtLeast(1)
    }.getOrDefault(1)

    /** 只做缩进整理（2 空格），字段顺序按原 JSON 顺序；解析失败抛 [CommunityPromptException]。 */
    private fun prettyPrint(raw: String): String {
        val parsed = runCatching { org.json.JSONObject(raw) }
            .getOrElse { throw CommunityPromptException("提示词 JSON 解析失败") }
        return parsed.toString(2)
    }

    private fun escape(value: String): String = value
        .replace("\\", "\\\\")
        .replace("\"", "\\\"")
        .replace("\n", " ")
        .trim()
}
