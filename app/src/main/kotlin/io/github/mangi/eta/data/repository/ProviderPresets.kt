package io.github.mangi.eta.data.repository

import io.github.mangi.eta.data.model.Model
import io.github.mangi.eta.data.model.OpenAiCompatibleProviderSetting
import io.github.mangi.eta.data.model.ProviderSourceTypes
import java.util.UUID

/**
 * 常用第三方提供商的一键预设。
 *
 * 与 [GeminiProviderPreset] 的区别：Gemini 需要拆成「对话」和「生图」两条（原生端点不同），
 * 这里每个预设都是标准 OpenAI 兼容端点，一条 provider 就够。
 *
 * 约定：
 *  - baseUrl 一律以斜杠结尾，安装前按 trimEnd 比对做去重（同 Gemini 预设，避免重复点出一堆条目）；
 *  - 预设只保证「填 Key 即可试」，具体可用模型清单仍可在模型页用「从接口拉取」刷新；
 *  - 不给生图模型：这些供应商的生图端点各不相同，交给用户自己加，免得预设假装支持。
 */
internal object ProviderPresets {

    /** 一个预设：展示名 + OpenAI 兼容端点 + 建议模型（modelId 与展示名）。 */
    data class Preset(
        val id: String,
        val name: String,
        val baseUrl: String,
        val hint: String,
        val models: List<Pair<String, String>>,
    )

    val ALL: List<Preset> = listOf(
        Preset(
            id = "openrouter",
            name = "OpenRouter",
            baseUrl = "https://openrouter.ai/api/v1/",
            hint = "聚合多家模型（含免费额度），Key 在 openrouter.ai/keys 获取",
            models = listOf(
                "anthropic/claude-sonnet-4.5" to "Claude Sonnet 4.5",
                "google/gemini-2.5-flash" to "Gemini 2.5 Flash",
                "openai/gpt-4.1-mini" to "GPT-4.1 mini",
                "deepseek/deepseek-chat" to "DeepSeek Chat",
            ),
        ),
        Preset(
            id = "groq",
            name = "Groq",
            baseUrl = "https://api.groq.com/openai/v1/",
            hint = "推理速度极快，免费额度可用，Key 在 console.groq.com 获取",
            models = listOf(
                "llama-3.3-70b-versatile" to "Llama 3.3 70B",
                "llama-3.1-8b-instant" to "Llama 3.1 8B",
                "qwen/qwen3-32b" to "Qwen3 32B",
            ),
        ),
        Preset(
            id = "xai",
            name = "xAI (Grok)",
            baseUrl = "https://api.x.ai/v1/",
            hint = "Grok 系列，Key 在 console.x.ai 获取",
            models = listOf(
                "grok-4" to "Grok 4",
                "grok-3-mini" to "Grok 3 mini",
            ),
        ),
        Preset(
            id = "mistral",
            name = "Mistral",
            baseUrl = "https://api.mistral.ai/v1/",
            hint = "Mistral 官方端点，含免费实验档，Key 在 console.mistral.ai 获取",
            models = listOf(
                "mistral-large-latest" to "Mistral Large",
                "mistral-small-latest" to "Mistral Small",
                "codestral-latest" to "Codestral",
            ),
        ),
        Preset(
            id = "together",
            name = "Together AI",
            baseUrl = "https://api.together.xyz/v1/",
            hint = "开源模型托管，部分模型有免费额度，Key 在 api.together.ai 获取",
            models = listOf(
                "meta-llama/Llama-3.3-70B-Instruct-Turbo" to "Llama 3.3 70B Turbo",
                "Qwen/Qwen2.5-72B-Instruct-Turbo" to "Qwen2.5 72B Turbo",
            ),
        ),
    )

    fun byId(id: String): Preset? = ALL.firstOrNull { it.id == id }

    /**
     * 安装预设：同 baseUrl 已存在时复用那一条（不重复建）。
     * 返回实际使用的 provider 名称。
     */
    suspend fun install(preset: Preset): String {
        val existing = runCatching { ProviderRepository.allProviders() }.getOrDefault(emptyList())
        val hit = existing.firstOrNull { provider ->
            provider.baseUrl.trim().trimEnd('/') == preset.baseUrl.trim().trimEnd('/')
        }
        if (hit != null) return hit.name

        val setting = OpenAiCompatibleProviderSetting(
            id = UUID.randomUUID().toString(),
            name = preset.name,
            baseUrl = preset.baseUrl,
            apiKey = "",
            isEnabled = true,
            isBuiltIn = false,
            sortOrder = 200,
            sourceType = ProviderSourceTypes.CUSTOM,
            models = preset.models.mapIndexed { index, pair ->
                Model(
                    id = UUID.randomUUID().toString(),
                    modelId = pair.first,
                    displayName = pair.second,
                    isEnabled = true,
                    sortOrder = index,
                    inputModalities = listOf("text"),
                )
            },
        )
        ProviderRepository.addProvider(setting)
        return setting.name
    }
}
