package io.github.mangi.eta.agent.model

import okhttp3.HttpUrl.Companion.toHttpUrl
import org.json.JSONObject

/** Transport is selected by protocol, never by model name or gateway brand. */
internal object ImageEndpointPlan {
    enum class Kind { GENERATIONS, EDITS_MULTIPART, EDITS_JSON, GENERATIONS_IMAGE, NOVELAI, GEMINI_IMAGE, QWEN_MULTIMODAL }
    data class Plan(
        val kind: Kind,
        val body: JSONObject,
        val options: AgentImageGenerationOptions,
        val expectedSize: String? = null,
        /** 非标准 Images 端点时，直接在 baseUrl 后追加该路径（如 Gemini 的 /models/x:generateContent）。 */
        val pathOverride: String? = null,
    ) {
        fun url(baseUrl: String): String {
            val base = baseUrl.trim().toHttpUrl()
            require(base.query == null && base.fragment == null && base.username.isEmpty() && base.password.isEmpty()) {
                "生图地址不能包含查询参数、片段或内嵌认证信息"
            }
            val path = base.encodedPath.trimEnd('/')
            pathOverride?.let { suffix ->
                return base.newBuilder().encodedPath(path + suffix).build().toString()
            }
            val target = if (kind == Kind.NOVELAI) {
                if (path.isEmpty()) "/ai/generate-image" else path
            } else {
                val root = path.removeSuffix("/images/generations").removeSuffix("/images/edits")
                if (root.endsWith("/chat/completions") || root.endsWith("/responses") || root.endsWith("/messages"))
                    AgentImageGenerationOptions.invalid("请配置 Images 基础地址，不能向文本协议端点发送生图参数")
                root + if (kind in setOf(Kind.EDITS_MULTIPART, Kind.EDITS_JSON)) "/images/edits" else "/images/generations"
            }
            return base.newBuilder().encodedPath(target).build().toString()
        }
    }

    fun create(prepared: ImageRequestParameters.Prepared, imageCount: Int, hasMask: Boolean): Plan {
        require(imageCount >= 0)
        if (hasMask && imageCount != 1) AgentImageGenerationOptions.invalid("遮罩编辑需要且仅支持一张参考图")
        if (prepared.endpoint == "novelai_native") {
            if (imageCount != 0 || hasMask) AgentImageGenerationOptions.invalid("当前 NovelAI 原生路径仅支持文生图；不会丢弃参考图或遮罩")
            val body = NovelAiImageProtocol.request(prepared)
            val params = body.getJSONObject("parameters")
            return Plan(Kind.NOVELAI, body, prepared.options.copy(size = "${params.getInt("width")}x${params.getInt("height")}"))
        }
        if (prepared.endpoint == "qwen_multimodal") {
            if (imageCount != 0 || hasMask)
                AgentImageGenerationOptions.invalid("Qwen-Image 当前仅支持文生图；参考图与遮罩请用 OpenAI 兼容渠道")
            return Plan(
                kind = Kind.QWEN_MULTIMODAL,
                body = QwenImageProtocol.request(prepared),
                options = prepared.options,
                expectedSize = prepared.expectedSize,
                pathOverride = "/api/v1/services/aigc/multimodal-generation/generation",
            )
        }
        if (prepared.endpoint == "vertex_generate_content") {
            if (imageCount != 0 || hasMask)
                AgentImageGenerationOptions.invalid("Vertex 生图当前仅支持文生图；参考图与遮罩请用 OpenAI 兼容渠道")
            val model = prepared.body.optString("model").ifBlank { "gemini-2.5-flash-image-preview" }
            val project = prepared.body.optString("vertex_project")
            val location = prepared.body.optString("vertex_location").ifBlank { "global" }
            val body = GeminiImageProtocol.request(prepared)
            val path = if (project.isBlank()) {
                "/publishers/google/models/" + model + ":generateContent"
            } else {
                "/projects/" + project + "/locations/" + location +
                    "/publishers/google/models/" + model + ":generateContent"
            }
            return Plan(
                kind = Kind.GEMINI_IMAGE,
                body = body,
                options = prepared.options,
                expectedSize = prepared.expectedSize,
                pathOverride = path,
            )
        }
        if (prepared.endpoint == "gemini_generate_content") {
            if (imageCount != 0 || hasMask)
                AgentImageGenerationOptions.invalid("Gemini 生图当前仅支持文生图；参考图与遮罩请用 OpenAI 兼容渠道")
            val model = prepared.body.optString("model").ifBlank { "gemini-2.5-flash-image-preview" }
            return Plan(
                kind = Kind.GEMINI_IMAGE,
                body = GeminiImageProtocol.request(prepared),
                options = prepared.options,
                expectedSize = prepared.expectedSize,
                pathOverride = "/models/" + model + ":generateContent",
            )
        }
        val kind = if (imageCount == 0) Kind.GENERATIONS else when (prepared.editProtocol) {
            "multipart" -> Kind.EDITS_MULTIPART
            "json_image_url" -> Kind.EDITS_JSON
            "generations_image" -> Kind.GENERATIONS_IMAGE
            else -> error("未识别的编辑协议")
        }
        if (kind in setOf(Kind.EDITS_JSON, Kind.GENERATIONS_IMAGE) && imageCount != 1)
            AgentImageGenerationOptions.invalid("该 JSON 编辑协议仅支持一张参考图，不会拼图或丢弃额外图片")
        if (hasMask && kind == Kind.EDITS_JSON)
            AgentImageGenerationOptions.invalid("json_image_url 未定义遮罩协议；请选择 multipart 或 generations_image")
        if (listOf("image", "images", "mask").any(prepared.body::has))
            AgentImageGenerationOptions.invalid("参考图和遮罩应通过图片输入传入，不能由额外请求体覆盖")
        return Plan(kind, JSONObject(prepared.body.toString()), prepared.options, prepared.expectedSize)
    }
}
