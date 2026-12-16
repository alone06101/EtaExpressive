package io.github.mangi.eta.agent.character

import android.content.Context
import java.io.File
import org.json.JSONObject

/**
 * 会话与角色卡的绑定：`files/character_cards/bindings.json`（conversationId → cardId）。
 *
 * 为什么不进 Room：绑定是「会话的展示属性」，一次改动整文件重写，体量只有几 KB；
 * 加一张表要配迁移、要参与备份 schema 版本，收益远小于成本。
 *
 * 没有绑定时会回落到全局选定卡（Prefs.ACTIVE_CHARACTER_CARD），旧行为不变。
 */
internal object CharacterBindingStore {
    private const val FILE_NAME = "bindings.json"

    /** 「本会话明确不使用角色」：区别于「没有绑定」（没有绑定会回落全局卡）。 */
    const val NO_CHARACTER = "__none__"

    /** 解析最终生效卡：显式无角色 → null；有绑定 → 绑定卡；没绑定 → 全局卡。 */
    fun resolveCardId(binding: String?, globalCardId: String?): String? = when {
        binding == NO_CHARACTER -> null
        binding.isNullOrBlank() -> globalCardId?.takeIf { it.isNotBlank() }
        else -> binding
    }

    fun file(context: Context): File = File(CharacterCardStore.directory(context), FILE_NAME)

    fun of(context: Context, conversationId: String): String? {
        if (conversationId.isBlank()) return null
        return read(file(context))[conversationId]?.takeIf { it.isNotBlank() }
    }

    /** cardId 为空表示解绑；解绑后该会话回落到全局选定卡。 */
    fun bind(context: Context, conversationId: String, cardId: String?) {
        if (conversationId.isBlank()) return
        val target = file(context)
        val current = read(target).toMutableMap()
        if (cardId.isNullOrBlank()) current.remove(conversationId) else current[conversationId] = cardId
        write(target, current)
    }

    /** 坏 JSON 按「没有绑定」处理：绑定坏掉不该让整条对话发不出去。 */
    internal fun read(target: File): Map<String, String> {
        if (!target.isFile) return emptyMap()
        val text = runCatching { target.readText() }.getOrNull().orEmpty()
        if (text.isBlank()) return emptyMap()
        return runCatching {
            val json = JSONObject(text)
            val out = LinkedHashMap<String, String>()
            json.keys().forEach { key ->
                val value = json.optString(key)
                if (key.isNotBlank() && value.isNotBlank()) out[key] = value
            }
            out
        }.getOrDefault(emptyMap())
    }

    internal fun write(target: File, map: Map<String, String>) {
        runCatching {
            target.parentFile?.mkdirs()
            target.writeText(JSONObject(map as Map<*, *>).toString())
        }
    }
}
