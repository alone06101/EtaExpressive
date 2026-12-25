package io.github.mangi.eta.agent.localserver

import org.json.JSONArray
import org.json.JSONObject

/** OpenAI 兼容的本地 chat 协议：只解析本服务需要的最小子集，响应也按 OpenAI 形状写。 */
internal object LocalOpenAiProtocol {
    data class ChatMessage(val role: String, val content: String)

    data class ChatRequest(
        val model: String,
        val messages: List<ChatMessage>,
        val stream: Boolean = false,
        val maxTokens: Int? = null,
    ) {
        /** 最后一条 user 消息（作为本轮 prompt）；没有 user 消息时为空串。 */
        val lastUserPrompt: String
            get() = messages.lastOrNull { it.role == "user" }?.content.orEmpty()

        /** 最后一条 user 消息之前的历史（含 system）。 */
        val historyBeforeLastUser: List<ChatMessage>
            get() {
                val index = messages.indexOfLast { it.role == "user" }
                return if (index < 0) messages else messages.dropLast(messages.size - index)
            }
    }

    fun parseChatRequest(body: String): Result<ChatRequest> = runCatching {
        val root = JSONObject(body)
        val array = root.optJSONArray("messages")
            ?: error("messages is required")
        require(array.length() > 0) { "messages must not be empty" }
        val messages = (0 until array.length()).map { index ->
            val item = array.optJSONObject(index) ?: error("messages[$index] must be an object")
            val role = item.optString("role").trim().lowercase()
            require(role == "system" || role == "user" || role == "assistant") { "unsupported role: $role" }
            ChatMessage(role, extractContent(item.opt("content")))
        }
        ChatRequest(
            model = root.optString("model").trim(),
            messages = messages,
            stream = root.optBoolean("stream", false),
            maxTokens = root.optInt("max_tokens", 0).takeIf { it > 0 },
        )
    }

    /** content 可以是字符串，也可以是 [{type:"text",text:"..."}] 数组（OpenAI 多模态形状）。 */
    private fun extractContent(raw: Any?): String = when (raw) {
        is String -> raw
        is JSONArray -> buildString {
            for (index in 0 until raw.length()) {
                val part = raw.optJSONObject(index) ?: continue
                if (part.optString("type", "text") == "text") append(part.optString("text"))
            }
        }
        else -> ""
    }

    fun chatCompletionResponse(
        id: String,
        model: String,
        content: String,
        createdSeconds: Long = System.currentTimeMillis() / 1000,
        promptTokens: Int? = null,
        completionTokens: Int? = null,
    ): String = JSONObject()
        .put("id", id)
        .put("object", "chat.completion")
        .put("created", createdSeconds)
        .put("model", model)
        .put(
            "choices",
            JSONArray().put(
                JSONObject()
                    .put("index", 0)
                    .put("message", JSONObject().put("role", "assistant").put("content", content))
                    .put("finish_reason", "stop"),
            ),
        )
        .put(
            "usage",
            JSONObject()
                .put("prompt_tokens", promptTokens ?: 0)
                .put("completion_tokens", completionTokens ?: 0)
                .put("total_tokens", (promptTokens ?: 0) + (completionTokens ?: 0)),
        )
        .toString()

    fun modelsResponse(ids: List<String>): String = JSONObject()
        .put("object", "list")
        .put(
            "data",
            JSONArray().also { data ->
                ids.distinct().forEach { id ->
                    data.put(JSONObject().put("id", id).put("object", "model").put("owned_by", "eta"))
                }
            },
        )
        .toString()

    fun errorResponse(code: String, message: String): String = JSONObject()
        .put("error", JSONObject().put("type", code).put("message", message))
        .toString()
}
