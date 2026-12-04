package io.github.mangi.eta.data.model

/** Gemini 端点模式：AI Studio 公共端点，或 Google Cloud Vertex AI。 */
internal object GeminiEndpointMode {
    const val AI_STUDIO = "ai_studio"
    const val VERTEX_AI = "vertex_ai"

    fun normalize(value: String?): String = when (value?.trim()?.lowercase()) {
        VERTEX_AI -> VERTEX_AI
        else -> AI_STUDIO
    }
}

/**
 * Vertex 相关常量。
 *
 * 本仓的 Provider 模型没有引入 Mangi 的 GeminiProviderSetting 数据类（我们的 Provider 体系不同），
 * 只保留生图/端点构造需要的常量，避免为几个常量引入整套 sealed Provider 结构。
 */
internal object GeminiProviderSetting {
    const val DEFAULT_BASE_URL = "https://generativelanguage.googleapis.com/v1beta"
    const val DEFAULT_VERTEX_BASE_URL = "https://aiplatform.googleapis.com/v1beta1"
    const val DEFAULT_VERTEX_LOCATION = "global"
}
