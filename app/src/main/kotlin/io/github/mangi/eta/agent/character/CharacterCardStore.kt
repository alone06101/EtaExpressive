package io.github.mangi.eta.agent.character

import android.content.Context
import java.io.File
import java.util.UUID

/**
 * 角色卡存储：一张卡一个 JSON 文件（files/character_cards/<id>.json）。
 *
 * 不接 Room：卡片是纯文本资产，整文件替换即可，不需要迁移与 schema 版本。
 */
internal object CharacterCardStore {

    fun directory(context: Context): File =
        File(context.filesDir, "character_cards").apply { mkdirs() }

    fun list(context: Context): List<CharacterCard> =
        directory(context).listFiles()
            ?.filter { it.isFile && it.name.endsWith(".json") }
            ?.mapNotNull { file -> runCatching { CharacterCardCodec.parseJson(file.readText()) }.getOrNull() }
            ?.sortedBy { it.name }
            .orEmpty()

    fun save(context: Context, card: CharacterCard): CharacterCard {
        val stored = card.copy(id = card.id.ifBlank { UUID.randomUUID().toString() })
        File(directory(context), stored.id + ".json").writeText(CharacterCardCodec.encode(stored))
        return stored
    }

    fun delete(context: Context, id: String) {
        File(directory(context), id + ".json").delete()
    }

    /** 从外部文件导入（PNG 角色卡或 JSON 卡），成功即落库。 */
    fun importFrom(context: Context, source: File): CharacterCard? {
        val parsed = CharacterCardCodec.parseFile(source) ?: return null
        return save(context, parsed.copy(id = UUID.randomUUID().toString()))
    }
}
