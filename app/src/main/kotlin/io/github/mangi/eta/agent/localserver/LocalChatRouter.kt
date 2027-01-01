package io.github.mangi.eta.agent.localserver

/**
 * OpenAI 兼容路由：把 HTTP 请求映射到注入的 models / complete 回调。
 *
 * 鉴权由 [LocalChatServer] 处理（`/health` 免鉴权）；这里只管路径与形状。
 */
internal class LocalChatRouter(
    private val listModels: () -> List<String>,
    private val complete: (model: String, request: LocalOpenAiProtocol.ChatRequest) -> String,
    private val newId: () -> String = { "chatcmpl-" + java.util.UUID.randomUUID().toString().replace("-", "").take(24) },
) {
    fun handle(request: LocalHttpRequest): LocalHttpResponse {
        return when {
            request.method == "GET" && request.path == "/health" ->
                LocalHttpResponse(200, body = """{"ok":true}""")
            request.method == "GET" && request.path == "/v1/models" ->
                LocalHttpResponse(200, body = LocalOpenAiProtocol.modelsResponse(listModels()))
            request.method == "POST" && request.path == "/v1/chat/completions" -> chatCompletions(request)
            request.path == "/mcp" -> LocalMcpRouter.handle(request)
            request.path.startsWith("/v1/") ->
                LocalHttpResponse(404, body = LocalOpenAiProtocol.errorResponse("not_found", "unknown endpoint: ${request.path}"))
            else ->
                LocalHttpResponse(404, body = LocalOpenAiProtocol.errorResponse("not_found", "unknown path"))
        }
    }

    private fun chatCompletions(request: LocalHttpRequest): LocalHttpResponse {
        val parsed = LocalOpenAiProtocol.parseChatRequest(request.body).getOrElse { failure ->
            return LocalHttpResponse(
                400,
                body = LocalOpenAiProtocol.errorResponse("invalid_request_error", failure.message ?: "invalid request"),
            )
        }
        if (parsed.stream) {
            return LocalHttpResponse(
                400,
                body = LocalOpenAiProtocol.errorResponse("invalid_request_error", "stream=true is not supported"),
            )
        }
        val model = parsed.model.ifBlank { listModels().firstOrNull().orEmpty() }
        if (model.isBlank()) {
            return LocalHttpResponse(
                400,
                body = LocalOpenAiProtocol.errorResponse("invalid_request_error", "no model selected and no default model configured"),
            )
        }
        val reply = runCatching { complete(model, parsed) }.getOrElse { failure ->
            return LocalHttpResponse(
                502,
                body = LocalOpenAiProtocol.errorResponse("upstream_error", failure.message ?: "model call failed"),
            )
        }
        return LocalHttpResponse(200, body = LocalOpenAiProtocol.chatCompletionResponse(newId(), model, reply))
    }
}
