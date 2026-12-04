package io.github.mangi.eta.agent.model

import io.github.mangi.eta.BuildConfig
import io.github.mangi.eta.data.provider.ProviderConnectionProfile

internal object ProviderUrls {
    fun normalizeBaseUrl(baseUrl: String): String =
        baseUrl.trim().trimEnd('/')

    fun openAiChatCompletionsUrl(baseUrl: String): String =
        appendPath(baseUrl, "chat/completions")

    fun openAiResponsesUrl(baseUrl: String): String =
        appendPath(baseUrl, "responses")

    fun openAiModelsUrl(baseUrl: String): String {
        val url = appendPath(baseUrl, "models")
        return if (normalizeBaseUrl(baseUrl) == ProviderConnectionProfile.OPENAI_CODEX.baseUrl) {
            "$url?client_version=${BuildConfig.VERSION_NAME.substringBefore('-').substringBefore('+')}&limit=100"
        } else {
            url
        }
    }

    fun openAiAudioSpeechUrl(baseUrl: String): String =
        appendPath(baseUrl, "audio/speech")

    fun openAiImagesGenerationsUrl(baseUrl: String): String =
        appendPath(baseUrl, "images/generations")

    fun openAiImagesEditsUrl(baseUrl: String): String =
        appendPath(baseUrl, "images/edits")

    fun openAiVideosUrl(baseUrl: String): String =
        appendPath(baseUrl, "videos")

    fun openAiVideoUrl(baseUrl: String, videoId: String): String =
        appendPath(baseUrl, "videos/${videoId.trim().trim('/')}")

    fun openAiVideoContentUrl(baseUrl: String, videoId: String): String =
        appendPath(baseUrl, "videos/${videoId.trim().trim('/')}/content")

    fun openAiVideoGenerationsUrl(baseUrl: String): String =
        appendPath(baseUrl, "video/generations")

    fun openAiVideoGenerationUrl(baseUrl: String, taskId: String): String =
        appendPath(baseUrl, "video/generations/${taskId.trim().trim('/')}")

    fun openAiVideosGenerationsUrl(baseUrl: String): String =
        appendPath(baseUrl, "videos/generations")

    fun anthropicMessagesUrl(baseUrl: String): String =
        appendPath(baseUrl, "v1/messages")

    fun anthropicModelsUrl(baseUrl: String): String =
        appendPath(baseUrl, "v1/models")

    private fun appendPath(baseUrl: String, path: String): String =
        "${normalizeBaseUrl(baseUrl)}/${path.trimStart('/')}"

    /** 阿里云百炼 Qwen 多模态生成（图生图/文生图）。 */
    fun qwenMultimodalGenerationUrl(baseUrl: String): String =
        appendPath(baseUrl, "api/v1/services/aigc/multimodal-generation/generation")

    /** Gemini Interactions 端点。 */
    fun geminiInteractionsUrl(baseUrl: String): String =
        appendPath(baseUrl, "interactions")

    /** Vertex AI generateContent；project/location 缺省时按官方全局端点拼接。 */
    fun vertexGenerateContentUrl(
        baseUrl: String,
        model: String,
        project: String = "",
        location: String = "global",
    ): String {
        val host = when {
            baseUrl.contains("-aiplatform.googleapis.com") || baseUrl.contains("aiplatform.googleapis.com") ->
                normalizeBaseUrl(baseUrl)
            location.isBlank() || location == "global" -> "https://aiplatform.googleapis.com/v1beta1"
            else -> "https://" + location + "-aiplatform.googleapis.com/v1beta1"
        }
        val path = if (project.isBlank()) "publishers/google/models/" + model
        else "projects/" + project + "/locations/" + (location.ifBlank { "global" }) +
            "/publishers/google/models/" + model
        return host + "/" + path + ":generateContent"
    }

    /** 官方 Vertex host 判定（生图端点选择用）。 */
    fun isOfficialVertexBaseUrl(baseUrl: String): Boolean =
        normalizeBaseUrl(baseUrl).contains("aiplatform.googleapis.com")
}
