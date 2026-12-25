package io.github.mangi.eta.agent.community

import android.content.Context
import io.github.mangi.eta.data.model.PromptPreset
import io.github.mangi.eta.data.model.PromptPresets
import java.io.File

/**
 * 社区提示词落盘：`files/prompt_presets/<id>.json`，与 assets 里的内置预设同名目录分开存放。
 *
 * id 必须过 [CommunityPromptIndexParser.isValidId]（无 `/`、无 `..`），正文必须能被
 * [PromptPresets.parse] 解析才写盘——校验先于落盘，坏包不会留下半截文件。
 */
internal object CommunityPromptStore {
    private const val DIR = "prompt_presets"

    fun directory(context: Context): File = File(context.applicationContext.filesDir, DIR)

    fun installed(context: Context): List<PromptPreset> {
        val files = directory(context).listFiles { file -> file.isFile && file.name.endsWith(".json") }
            ?: return emptyList()
        return files.sortedBy { it.name }
            .mapNotNull { file ->
                runCatching {
                    val raw = file.readText()
                    PromptPresets.parse(file.name.removeSuffix(".json"), raw)
                }.getOrNull()
            }
    }

    fun install(context: Context, id: String, raw: String): File {
        if (!CommunityPromptIndexParser.isValidId(id)) {
            throw CommunityPromptException("提示词 id 不合法：$id")
        }
        runCatching { PromptPresets.parse(id, raw) }
            .getOrElse { throw CommunityPromptException("提示词 JSON 解析失败：$id") }
        val dir = directory(context)
        if (!dir.exists() && !dir.mkdirs()) {
            throw CommunityPromptException("无法创建提示词目录：${dir.absolutePath}")
        }
        val target = File(dir, "$id.json")
        target.writeText(raw)
        return target
    }

    fun remove(context: Context, id: String): Boolean {
        if (!CommunityPromptIndexParser.isValidId(id)) return false
        val target = File(directory(context), "$id.json")
        if (!target.isFile) return false
        return target.delete()
    }
}
