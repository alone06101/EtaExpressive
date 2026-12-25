package io.github.mangi.eta.agent.community

import org.json.JSONObject

/** 社区提示词索引里的一条（只描述元数据，正文在 [downloadPath] 指向的 JSON 里）。 */
internal data class CommunityPromptEntry(
    val id: String,
    val name: String,
    val description: String,
    val author: String,
    val version: Int,
    val downloadPath: String,
)

internal class CommunityPromptException(message: String) : Exception(message)

/**
 * 社区提示词库索引解析：`{"prompts":[{"id":"concise","downloadPath":"presets/concise.json",...}]}`。
 *
 * 任一字段不合法整份索引直接失败——宁可整页报错，也不把半份索引渲染成可安装列表。
 */
internal object CommunityPromptIndexParser {
    const val MAX_ENTRIES = 200
    private const val MAX_FIELD_LENGTH = 240
    private val ID_PATTERN = Regex("^[a-z0-9][a-z0-9_-]{1,48}$")

    fun isValidId(id: String): Boolean = ID_PATTERN.matches(id)

    fun parse(raw: String): List<CommunityPromptEntry> {
        val root = runCatching { JSONObject(raw) }
            .getOrElse { throw CommunityPromptException("索引不是合法 JSON") }
        val array = root.optJSONArray("prompts")
            ?: throw CommunityPromptException("索引缺少 prompts 数组")
        if (array.length() == 0) throw CommunityPromptException("索引 prompts 为空")
        if (array.length() > MAX_ENTRIES) {
            throw CommunityPromptException("索引条目过多：${array.length()} > $MAX_ENTRIES")
        }
        val seen = LinkedHashSet<String>()
        val result = ArrayList<CommunityPromptEntry>(array.length())
        for (index in 0 until array.length()) {
            val obj = array.optJSONObject(index)
                ?: throw CommunityPromptException("第 ${index + 1} 条不是对象")
            val entry = parseEntry(obj, index)
            if (!seen.add(entry.id)) {
                throw CommunityPromptException("第 ${index + 1} 条 id 重复：${entry.id}")
            }
            result += entry
        }
        return result
    }

    private fun parseEntry(obj: JSONObject, index: Int): CommunityPromptEntry {
        val label = "第 ${index + 1} 条"
        val id = obj.optString("id").trim()
        if (!isValidId(id)) {
            throw CommunityPromptException("$label id 不合法：$id")
        }
        val downloadPath = normalizePath(obj.optString("downloadPath"), label)
        val name = clip(obj.optString("name")).ifBlank { id }
        val description = clip(obj.optString("description"))
        val author = clip(obj.optString("author"))
        val version = obj.optInt("version", 1).coerceAtLeast(1)
        return CommunityPromptEntry(
            id = id,
            name = name,
            description = description,
            author = author,
            version = version,
            downloadPath = downloadPath,
        )
    }

    /** 仓库内相对路径：拒绝对路径、`..`、反斜杠与越界；只收 `.json`。 */
    private fun normalizePath(raw: String, label: String): String {
        val path = raw.trim().replace('\\', '/')
        if (path.isBlank()) throw CommunityPromptException("$label 缺 downloadPath")
        if (path.length > MAX_FIELD_LENGTH) throw CommunityPromptException("$label downloadPath 过长")
        if (path.startsWith("/") || path.contains("://")) {
            throw CommunityPromptException("$label downloadPath 必须是仓库内相对路径：$path")
        }
        if (path.split('/').any { it.isEmpty() || it == "." || it == ".." }) {
            throw CommunityPromptException("$label downloadPath 路径越界：$path")
        }
        if (!path.lowercase().endsWith(".json")) {
            throw CommunityPromptException("$label downloadPath 不是 .json：$path")
        }
        return path
    }

    private fun clip(value: String): String = value.trim().take(MAX_FIELD_LENGTH)
}
