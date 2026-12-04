package io.github.mangi.eta.agent.model

import org.json.JSONArray
import org.json.JSONObject

/**
 * Gemini（AI Studio）生图的请求体。
 *
 * 与 OpenAI Images 不同：走 models/{model}:generateContent，正文用 contents.parts，
 * 并显式要求返回图像模态。当前只支持文生图，参考图留待后续版本。
 */
internal object GeminiImageProtocol {
    fun request(prepared: ImageRequestParameters.Prepared): JSONObject {
        val prompt = prepared.body.optString("prompt").trim()
        val parts = JSONArray().put(JSONObject().put("text", prompt))
        val body = JSONObject()
            .put("contents", JSONArray().put(JSONObject().put("role", "user").put("parts", parts)))
            .put(
                "generationConfig",
                JSONObject().put("responseModalities", JSONArray().put("TEXT").put("IMAGE")),
            )
        // 尺寸/比例按 Gemini 才有的 imageConfig 下发；未指定时交给服务端默认。
        prepared.options.size?.takeIf { it.isNotBlank() }?.let { size ->
            body.getJSONObject("generationConfig").put("imageConfig", JSONObject().put("aspectRatio", size))
        }
        return body
    }
}
