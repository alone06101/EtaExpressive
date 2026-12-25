package io.github.mangi.eta.agent.character

/**
 * 把角色卡转成提示词前缀。
 *
 * 刻意不改系统提示：系统提示由模型配置持有，改动会牵连预算与压缩逻辑；
 * 这里生成一段结构化前缀拼在用户输入之前，效果等价、回滚也简单。
 */
internal object CharacterCardInjector {

    fun blockFor(card: CharacterCard, userText: String): String {
        val lore = loreHit(card, userText)
        val entries = CharacterLorebook.match(card.loreEntries, userText)
        if (card.description.isBlank() && card.personality.isBlank() &&
            card.scenario.isBlank() && card.systemPrompt.isBlank() &&
            lore.isEmpty() && entries.isEmpty()
        ) {
            return ""
        }
        return buildString {
            append("[角色设定：").append(card.name).append("]\n")
            if (card.description.isNotBlank()) append("人设：").append(card.description.trim()).append('\n')
            if (card.personality.isNotBlank()) append("性格：").append(card.personality.trim()).append('\n')
            if (card.scenario.isNotBlank()) append("场景：").append(card.scenario.trim()).append('\n')
            if (card.systemPrompt.isNotBlank()) append("要求：").append(card.systemPrompt.trim()).append('\n')
            if (card.exampleMessages.isNotBlank()) {
                append("对话示例：\n").append(card.exampleMessages.trim().take(1200)).append('\n')
            }
            if (lore.isNotEmpty() || entries.isNotEmpty()) {
                append("世界书：\n")
                lore.forEach { (key, value) -> append("- ").append(key).append("：").append(value.trim()).append('\n') }
                entries.forEach { entry -> append("- ").append(entry.content.trim()).append('\n') }
            }
            append("[以上为角色背景，请在该设定内回答]\n\n")
        }
    }

    /** 世界书按关键字命中：条目键出现在用户输入里才注入，避免把整本设定塞进上下文。 */
    private fun loreHit(card: CharacterCard, userText: String): Map<String, String> {
        if (card.lorebook.isEmpty() || userText.isBlank()) return emptyMap()
        val hits = LinkedHashMap<String, String>()
        card.lorebook.forEach { (key, value) ->
            if (key.isNotBlank() && userText.contains(key, ignoreCase = true)) hits[key] = value
        }
        return hits
    }
}
