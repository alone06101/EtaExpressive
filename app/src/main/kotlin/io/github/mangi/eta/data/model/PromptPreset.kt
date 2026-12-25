package io.github.mangi.eta.data.model

import android.content.Context
import java.io.File
import org.json.JSONObject

/**
 * 场景预设：内置的提示词补丁（编码 / 生活 / 研究 …）。
 *
 * 与上游同一套 prompt_presets 目录下的 JSON 结构（schema 2）：
 * - [mode] APPEND：把 [appendInstructions] 追加到人格末尾；REPLACE：直接替换人格。
 * - [toolMode] / [allowedTools] 原样保留，便于后续接到按助手的工具开关上；
 *   当前版本只应用提示词部分，不擅自改动用户的工具授权。
 */
internal data class PromptPreset(
    val id: String,
    val name: String,
    val description: String,
    val mode: String,
    val baseSystemPrompt: String,
    val personaName: String,
    val personaStyle: String,
    val appendInstructions: String,
    val author: String,
    val toolMode: String,
    val allowedTools: List<String>,
) {
    fun appliedTo(profile: AssistantProfile): AssistantProfile {
        val append = appendInstructions.trim()
        if (append.isEmpty()) return profile
        val next = if (mode.equals("REPLACE", ignoreCase = true)) {
            append
        } else {
            profile.prompt.trimEnd().ifBlank { "" }.let { base ->
                if (base.isEmpty()) append else base + "\n\n" + append
            }
        }
        return profile.copy(prompt = next)
    }
}

internal object PromptPresets {
    private const val DIR = "prompt_presets"

    fun load(context: Context): List<PromptPreset> {
        val assets = context.assets
        val names = runCatching { assets.list(DIR)?.toList().orEmpty() }.getOrDefault(emptyList())
        val builtin = names.filter { it.endsWith(".json") }
            .sorted()
            .mapNotNull { file ->
                runCatching {
                    assets.open(DIR + "/" + file).bufferedReader().use { reader ->
                        parse(file.removeSuffix(".json"), reader.readText())
                    }
                }.getOrNull()
            }
        // 社区安装的提示词落在 files/prompt_presets/；与内置同 id 时内置优先，避免社区包顶掉内置预设。
        val builtinIds = builtin.map { it.id }.toSet()
        val communityDir = File(context.applicationContext.filesDir, DIR)
        val community = runCatching {
            communityDir.listFiles { file -> file.isFile && file.name.endsWith(".json") }
                ?.sortedBy { it.name }
                ?.mapNotNull { file ->
                    val id = file.name.removeSuffix(".json")
                    if (id in builtinIds) return@mapNotNull null
                    runCatching { parse(id, file.readText()) }.getOrNull()
                }
                .orEmpty()
        }.getOrDefault(emptyList())
        return builtin + community
    }

    fun parse(id: String, raw: String): PromptPreset {
        val json = JSONObject(raw)
        val array = json.optJSONArray("allowed_tools")
        val tools = ArrayList<String>()
        if (array != null) {
            for (index in 0 until array.length()) {
                array.optString(index).trim().takeIf { it.isNotEmpty() }?.let(tools::add)
            }
        }
        return PromptPreset(
            id = id,
            name = json.optString("name").ifBlank { id },
            description = json.optString("description"),
            mode = json.optString("mode", "APPEND"),
            baseSystemPrompt = json.optString("base_system_prompt"),
            personaName = json.optString("persona_name"),
            personaStyle = json.optString("persona_style"),
            appendInstructions = json.optString("append_instructions"),
            author = json.optString("author"),
            toolMode = json.optString("tool_mode", "ALLOW_ALL"),
            allowedTools = tools,
        )
    }
}
