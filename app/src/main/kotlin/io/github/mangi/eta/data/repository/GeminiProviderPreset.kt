package io.github.mangi.eta.data.repository

import io.github.mangi.eta.data.model.Model
import io.github.mangi.eta.data.model.OpenAiCompatibleProviderSetting
import io.github.mangi.eta.data.model.ProviderSourceTypes
import java.util.UUID

/**
 * Google Gemini 的一键预设。
 *
 * 为什么要两条 provider：
 *  - 对话走 OpenAI 兼容端点（/v1beta/openai/），chat/completions 才通；
 *  - 生图走原生端点（/v1beta），由 AgentImageConfigResolver 按域名识别成 gemini_generate_content。
 * 生图模型的 modelId 必须含 image，否则解析器找不到它（会报「当前模型不支持生图」）。
 */
internal object GeminiProviderPreset {
    private const val CHAT_BASE = "https://generativelanguage.googleapis.com/v1beta/openai/"
    private const val IMAGE_BASE = "https://generativelanguage.googleapis.com/v1beta"

    data class Installed(val chat: String, val image: String)

    suspend fun install(): Installed {
        val now = System.currentTimeMillis()
        // 去重：同一地址已经存在时直接复用，避免反复点「一键预设」造出一堆重复条目。
        val existing = runCatching { ProviderRepository.allProviders() }.getOrDefault(emptyList())
        fun matches(base: String): io.github.mangi.eta.data.model.ProviderSetting? =
            existing.firstOrNull { it.baseUrl.trim().trimEnd('/') == base.trimEnd('/') }
        val chatExisting = matches(CHAT_BASE)
        val imageExisting = matches(IMAGE_BASE)
        if (chatExisting != null && imageExisting != null) {
            return Installed(chatExisting.name, imageExisting.name)
        }
        val chatModels = listOf(
            Model(
                id = UUID.randomUUID().toString(),
                modelId = "gemini-2.5-pro",
                displayName = "Gemini 2.5 Pro",
                isEnabled = true,
                sortOrder = 0,
                inputModalities = listOf("text", "image"),
            ),
            Model(
                id = UUID.randomUUID().toString(),
                modelId = "gemini-2.5-flash",
                displayName = "Gemini 2.5 Flash",
                isEnabled = true,
                sortOrder = 1,
                inputModalities = listOf("text", "image"),
            ),
            // Mangi-11/Eta 888f1fa24e 的 Gemini Helium：与新命名模型一样按模型名直传，
            // 本仓没有代际白名单要删，预设里登记一条即可。
            Model(
                id = UUID.randomUUID().toString(),
                modelId = "gemini-helium",
                displayName = "Gemini Helium",
                isEnabled = true,
                sortOrder = 2,
                inputModalities = listOf("text", "image"),
            ),
        )
        val imageModels = listOf(
            Model(
                id = UUID.randomUUID().toString(),
                modelId = "gemini-2.5-flash-image",
                displayName = "Gemini 2.5 Flash Image",
                isEnabled = true,
                sortOrder = 0,
                inputModalities = listOf("text", "image"),
                outputModalities = listOf("image"),
            ),
        )
        val chat = chatExisting ?: ProviderRepository.addProvider(
            OpenAiCompatibleProviderSetting(
                id = UUID.randomUUID().toString(),
                name = "Google Gemini（对话）",
                baseUrl = CHAT_BASE,
                sourceType = ProviderSourceTypes.CUSTOM,
                models = chatModels,
                sortOrder = 90,
                createdAt = now,
            ),
        )
        val image = imageExisting ?: ProviderRepository.addProvider(
            OpenAiCompatibleProviderSetting(
                id = UUID.randomUUID().toString(),
                name = "Google Gemini（生图）",
                baseUrl = IMAGE_BASE,
                sourceType = ProviderSourceTypes.CUSTOM,
                models = imageModels,
                sortOrder = 91,
                createdAt = now + 1,
            ),
        )
        return Installed(chat.name, image.name)
    }
}
