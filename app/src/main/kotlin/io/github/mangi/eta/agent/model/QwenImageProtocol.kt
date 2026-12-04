package io.github.mangi.eta.agent.model

import org.json.JSONArray
import org.json.JSONObject

/**
 * 阿里云百炼 Qwen-Image 的请求体。
 *
 * 与 OpenAI Images 不同：走 multimodal-generation，正文是 input.messages，
 * 参数在 parameters（size 用 星号分隔，如 1328*1328）。
 */
internal object QwenImageProtocol {
    fun request(prepared: ImageRequestParameters.Prepared): JSONObject {
        val prompt = prepared.body.optString("prompt").trim()
        val content = JSONArray().put(JSONObject().put("text", prompt))
        val messages = JSONArray().put(JSONObject().put("role", "user").put("content", content))
        val parameters = JSONObject()
            .put("n", prepared.options.count ?: 1)
            .put("prompt_extend", true)
            .put("watermark", false)
        prepared.options.size?.takeIf { it.isNotBlank() }?.let { size ->
            parameters.put("size", size.replace('x', '*').replace('X', '*'))
        }
        return JSONObject()
            .put("model", prepared.body.optString("model"))
            .put("input", JSONObject().put("messages", messages))
            .put("parameters", parameters)
    }
}
