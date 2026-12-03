package io.github.mangi.eta.agent.character

import java.io.File
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** 角色卡：兼容 SillyTavern / 酒馆 v2 卡片的核心字段（只取我们能用的部分）。 */
@Serializable
internal data class CharacterCard(
    val id: String,
    val name: String,
    val description: String = "",
    val personality: String = "",
    val scenario: String = "",
    @SerialName("first_mes") val firstMessage: String = "",
    @SerialName("mes_example") val exampleMessages: String = "",
    @SerialName("system_prompt") val systemPrompt: String = "",
    @SerialName("post_history_instructions") val postHistoryInstructions: String = "",
    val tags: List<String> = emptyList(),
    val creator: String = "",
    @SerialName("character_version") val characterVersion: String = "",
    /** 世界书条目（键 → 内容），命中关键字时注入上下文。 */
    val lorebook: Map<String, String> = emptyMap(),
)

/**
 * 角色卡编解码。
 *
 * 两种来源都要支持：
 *  - 纯 JSON 卡片（v2 规范）；
 *  - PNG 卡片（tEXt 块里 `chara` 字段是 base64 的 JSON）。
 *
 * 只做读取与规范化，不执行卡片里的任何脚本内容。
 */
internal object CharacterCardCodec {
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        encodeDefaults = true
    }

    private val pngSignature = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A)

    fun parseJson(raw: String): CharacterCard? = runCatching {
        val normalized = normalize(json.parseToJsonElement(raw))
        json.decodeFromJsonElement(CharacterCard.serializer(), normalized)
    }.getOrNull()

    /** 从 PNG 的 tEXt/iTXt 块里取 `chara`（base64 JSON）。 */
    fun parsePng(bytes: ByteArray): CharacterCard? {
        if (bytes.size < 8 || !bytes.copyOfRange(0, 8).contentEquals(pngSignature)) return null
        var offset = 8
        while (offset + 8 <= bytes.size) {
            val length = readInt(bytes, offset)
            if (length < 0 || offset + 12 + length > bytes.size) return null
            val type = String(bytes, offset + 4, 4, Charsets.US_ASCII)
            val dataStart = offset + 8
            if (type == "tEXt" || type == "iTXt") {
                val payload = String(bytes, dataStart, length, Charsets.UTF_8)
                val keyword = payload.substringBefore('\u0000', "")
                if (keyword == "chara" || keyword == "ccv3") {
                    val encoded = payload.substringAfter('\u0000', "").trim()
                    val decoded = runCatching { String(java.util.Base64.getDecoder().decode(encoded)) }.getOrNull()
                    if (!decoded.isNullOrBlank()) {
                        parseJson(decoded)?.let { return it }
                    }
                }
            }
            offset = dataStart + length + 4
        }
        return null
    }

    fun parseFile(file: File): CharacterCard? = runCatching {
        val bytes = file.readBytes()
        if (bytes.size >= 8 && bytes.copyOfRange(0, 8).contentEquals(pngSignature)) {
            parsePng(bytes)
        } else {
            parseJson(file.readText())
        }
    }.getOrNull()

    fun encode(card: CharacterCard): String = json.encodeToString(CharacterCard.serializer(), card)

    /**
     * 把酒馆卡片的嵌套结构摊平：v2 规范把大部分字段放在 `data` 下，
     * 顶层也可能直接给（有的导出工具会两种都写）。
     */
    private fun normalize(root: kotlinx.serialization.json.JsonElement): kotlinx.serialization.json.JsonElement {
        if (root !is kotlinx.serialization.json.JsonObject) return root
        val data = root["data"]
        val merged = if (data is kotlinx.serialization.json.JsonObject) {
            buildMap {
                putAll(root)
                putAll(data)
            }
        } else {
            // v1 平铺格式：字段直接在顶层，没有 data 包裹。
            root.toMap()
        }
        // SillyTavern/酒馆 v2 卡片没有 id 字段：缺失时用 name 兜底，避免整卡解析失败。
        val withId = if (merged.containsKey("id")) merged else merged + (
            "id" to kotlinx.serialization.json.JsonPrimitive(
                (merged["name"] as? kotlinx.serialization.json.JsonPrimitive)?.content ?: "card",
            )
            )
        return kotlinx.serialization.json.JsonObject(withId)
    }

    private fun readInt(bytes: ByteArray, offset: Int): Int =
        ((bytes[offset].toInt() and 0xFF) shl 24) or
            ((bytes[offset + 1].toInt() and 0xFF) shl 16) or
            ((bytes[offset + 2].toInt() and 0xFF) shl 8) or
            (bytes[offset + 3].toInt() and 0xFF)
}
