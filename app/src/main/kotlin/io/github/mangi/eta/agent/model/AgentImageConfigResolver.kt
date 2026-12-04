package io.github.mangi.eta.agent.model

import io.github.mangi.eta.core.AndroidAgentLogger
import io.github.mangi.eta.data.repository.ProviderRepository
import io.github.mangi.eta.data.repository.RuntimeConfigRepository
import kotlinx.coroutines.runBlocking
import org.json.JSONObject

/**
 * 解析「真正用来生图」的模型配置。
 *
 * 会话模型（比如 DeepSeek）通常没有 /images/generations，直接拿它生图会 404。
 * 这里优先用会话模型本身（模型名像生图模型时），否则在已启用的提供商里
 * 挑一个生图模型，并按渠道补上 eta_image_config.endpoint。
 */
internal object AgentImageConfigResolver {
    private val imageModelPattern = Regex(
        "(?i)(gpt-image|dall-e|seedream|seededit|kolors|flux|stable-diffusion|sdxl|imagen|" +
            "qwen-image|wanx|grok-2-image|hunyuan-image|image)",
    )

    fun looksLikeImageModel(model: String): Boolean = imageModelPattern.containsMatchIn(model)

    fun resolve(main: AgentModelClient.ModelConfig): AgentModelClient.ModelConfig? {
        if (looksLikeImageModel(main.model)) return main
        return runCatching {
            runBlocking {
                val providers = ProviderRepository.allProviders().filter { it.isEnabled }
                for (provider in providers) {
                    val model = provider.models
                        .filter { it.isEnabled }
                        .sortedBy { it.sortOrder }
                        .firstOrNull { looksLikeImageModel(it.modelId) }
                        ?: continue
                    val config = RuntimeConfigRepository.configForProviderAndModel(
                        providerId = provider.id,
                        modelId = model.id,
                        assistant = null,
                    ) ?: continue
                    AndroidAgentLogger.info("image config: ${config.model} @ ${config.baseUrl}")
                    return@runBlocking withImageEndpoint(config)
                }
                null
            }
        }.getOrNull()
    }

    /** 按渠道补上 eta_image_config.endpoint；用户已显式配置时不覆盖。 */
    fun withImageEndpoint(config: AgentModelClient.ModelConfig): AgentModelClient.ModelConfig {
        val base = config.baseUrl.lowercase()
        val model = config.model.lowercase()
        val endpoint = when {
            base.contains("aiplatform.googleapis.com") -> "vertex_generate_content"
            base.contains("generativelanguage.googleapis.com") -> "gemini_generate_content"
            model.contains("gemini") && model.contains("image") -> "gemini_generate_content"
            (base.contains("dashscope") || base.contains("aliyuncs")) && model.contains("qwen-image") -> "qwen_multimodal"
            else -> null
        } ?: return config
        val existing = runCatching { JSONObject(config.extraBodyJson) }.getOrNull()
        if (existing?.has("eta_image_config") == true) return config
        val merged = existing ?: JSONObject()
        merged.put("eta_image_config", JSONObject().put("endpoint", endpoint))
        return config.copy(extraBodyJson = merged.toString())
    }
}
