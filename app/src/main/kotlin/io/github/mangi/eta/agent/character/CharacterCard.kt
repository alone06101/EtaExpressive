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
    /** 结构化世界书条目（启用/常驻/主次关键词/顺序等）；为空时只用上面的旧 [lorebook]。 */
    @SerialName("lore_entries") val loreEntries: List<LoreBookEntry> = emptyList(),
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

    fun parseJson(raw: String): CharacterCard? = parseJsonDetailed(raw).getOrNull()

    /** 带失败原因：供导入界面提示「没找到 chara 块」还是「JSON 不合法」。 */
    fun parseJsonDetailed(raw: String): Result<CharacterCard> = runCatching {
        // 有些导出工具会写 UTF-8 BOM，直接 parse 会失败。
        val cleaned = raw.removePrefix("\uFEFF").trim()
        require(cleaned.isNotEmpty()) { "文件内容为空" }
        // 纯文本人设（比如直接把提示词存成 .txt/.md 改名导入）在这里就拦下，
        // 否则会抛一串 JSON 解析异常，用户看不懂。
        require(cleaned.startsWith("{") || cleaned.startsWith("[")) {
            "这不是角色卡：需要酒馆 v2 的 JSON 卡或带 chara 块的 PNG 卡；纯文本人设请贴到助手人格里"
        }
        val normalized = normalize(json.parseToJsonElement(cleaned))
        json.decodeFromJsonElement(CharacterCard.serializer(), normalized)
    }

    /** 从 PNG 的 tEXt/iTXt 块里取 `chara`（base64 JSON）。 */
    fun parsePng(bytes: ByteArray): CharacterCard? = parsePngDetailed(bytes).getOrNull()

    fun parsePngDetailed(bytes: ByteArray): Result<CharacterCard> = runCatching {
        require(bytes.size >= 8 && bytes.copyOfRange(0, 8).contentEquals(pngSignature)) { "不是有效的 PNG 文件" }
        var offset = 8
        var charaText: String? = null
        var ccv3Text: String? = null
        while (offset + 12 <= bytes.size) {
            val length = readInt(bytes, offset)
            if (length < 0 || offset + 12 + length > bytes.size) break
            val type = String(bytes, offset + 4, 4, Charsets.US_ASCII)
            val dataStart = offset + 8
            if (type == "tEXt" || type == "iTXt") {
                val payload = String(bytes, dataStart, length, Charsets.UTF_8)
                val keyword = payload.substringBefore('\u0000', "")
                if (keyword == "chara" || keyword == "ccv3") {
                    val text = if (type == "tEXt") {
                        payload.substringAfter('\u0000', "")
                    } else {
                        // iTXt: keyword\0 compressionFlag\0 compressionMethod\0 language\0 translated\0 text
                        var rest = payload.substringAfter('\u0000', "")
                        repeat(4) { rest = rest.substringAfter('\u0000', "") }
                        rest
                    }
                    val decoded = text.trim().takeIf { it.isNotEmpty() }?.let { encoded ->
                        runCatching { String(java.util.Base64.getDecoder().decode(encoded), Charsets.UTF_8) }
                            .getOrElse { encoded }
                    }
                    if (!decoded.isNullOrBlank()) {
                        if (keyword == "ccv3") {
                            if (ccv3Text == null) ccv3Text = decoded
                        } else if (charaText == null) {
                            charaText = decoded
                        }
                    }
                }
            }
            offset = dataStart + length + 4
        }
        // 同时含两个角色块时优先读 ccv3；ccv3 损坏就直接报错，不静默切换成 chara 那份设定。
        val preferred = when {
            ccv3Text != null -> "ccv3" to ccv3Text!!
            charaText != null -> "chara" to charaText!!
            else -> null
        }
        val (source, raw) = preferred
            ?: throw IllegalStateException("PNG 里没有 chara 文本块，这张图可能只是普通图片")
        parseJson(raw)?.let { return@runCatching it }
        throw IllegalStateException(
            if (source == "ccv3") "卡片里的 ccv3 数据解析失败（不会退回 chara 块，请检查卡片文件）"
            else "卡片里的 chara 数据解析失败，可能不是酒馆角色卡",
        )
    }

    fun parseFile(file: File): CharacterCard? = parseFileDetailed(file).getOrNull()

    fun parseFileDetailed(file: File): Result<CharacterCard> = runCatching {
        val bytes = file.readBytes()
        if (bytes.size >= 8 && bytes.copyOfRange(0, 8).contentEquals(pngSignature)) {
            parsePngDetailed(bytes).getOrThrow()
        } else {
            parseJsonDetailed(String(bytes, Charsets.UTF_8)).getOrThrow()
        }
    }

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
