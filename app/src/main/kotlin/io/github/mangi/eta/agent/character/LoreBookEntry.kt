package io.github.mangi.eta.agent.character

import kotlinx.serialization.Serializable

/**
 * 世界书条目（Lorebook）。
 *
 * 旧卡片只有 `lorebook: Map<键, 内容>`；新条目可带启用开关、常驻、主次关键词、
 * 大小写与插入顺序，匹配逻辑在 [CharacterLorebook]。
 */
@Serializable
internal data class LoreBookEntry(
    /** 主关键词：命中任意一个即为主命中（大小写见 [caseSensitive]）。 */
    val keys: List<String> = emptyList(),
    /** 次关键词：非空时还须再命中至少一个才注入（主 + 次都中）。 */
    val secondaryKeys: List<String> = emptyList(),
    val content: String = "",
    val enabled: Boolean = true,
    /** 常驻：不看关键词，总是注入。 */
    val constant: Boolean = false,
    val caseSensitive: Boolean = false,
    /** 插入顺序：小的在前；同序保持原列表顺序。 */
    val insertionOrder: Int = 0,
)

/** 世界书匹配的纯逻辑：启用过滤 → 常驻/关键词命中 → 排序 → 预算截断。 */
internal object CharacterLorebook {
    const val DEFAULT_BUDGET_CHARS = 2_000

    /**
     * 选出这一轮要注入的条目。
     *
     * - [LoreBookEntry.enabled] 为 false 或内容为空的条目直接跳过；
     * - [LoreBookEntry.constant] 常驻条目无视关键词；
     * - 其余条目要求主关键词至少命中一个；次关键词非空时还须再命中至少一个；
     * - 按 [LoreBookEntry.insertionOrder] 稳定排序后按 [budgetChars] 截断（放不下的那一条起不再注入）。
     */
    fun match(
        entries: List<LoreBookEntry>,
        userText: String,
        budgetChars: Int = DEFAULT_BUDGET_CHARS,
    ): List<LoreBookEntry> {
        val haystack = userText.trim()
        val matched = entries
            .filter { it.enabled && it.content.isNotBlank() }
            .filter { entry ->
                if (entry.constant) return@filter true
                if (entry.keys.isEmpty() || haystack.isEmpty()) return@filter false
                val primary = entry.keys.any { term -> term.isNotBlank() && haystack.contains(term, ignoreCase = !entry.caseSensitive) }
                if (!primary) return@filter false
                entry.secondaryKeys.isEmpty() ||
                    entry.secondaryKeys.any { term -> term.isNotBlank() && haystack.contains(term, ignoreCase = !entry.caseSensitive) }
            }
            .sortedBy { it.insertionOrder }
        val chosen = ArrayList<LoreBookEntry>()
        var used = 0
        for (entry in matched) {
            if (used + entry.content.length > budgetChars) break
            chosen += entry
            used += entry.content.length
        }
        return chosen
    }
}
