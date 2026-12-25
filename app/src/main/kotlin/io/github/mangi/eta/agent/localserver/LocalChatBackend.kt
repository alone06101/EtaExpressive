package io.github.mangi.eta.agent.localserver

import io.github.mangi.eta.agent.model.AgentModelClient
import io.github.mangi.eta.data.repository.ProviderRepository
import io.github.mangi.eta.data.repository.RuntimeConfigRepository
import kotlinx.coroutines.runBlocking

/**
 * 本地聊天服务的模型后端：`/v1/models` 列出全部启用模型的 modelId；
 * `/v1/chat/completions` 按 modelId 找到 provider + 模型，走 [AgentModelClient.complete]。
 *
 * 本地对话模式不给模型任何工具：注入的 [AgentModelClient.ToolExecutor] 只回一条错误结果。
 */
internal class LocalChatBackend {
    private val noTools = AgentModelClient.ToolExecutor {
        AgentModelClient.ToolResult("""{"ok":false,"code":"TOOLS_DISABLED","message":"local chat mode does not expose tools"}""")
    }

    fun models(): List<String> = runBlocking {
        ProviderRepository.allProviders()
            .flatMap { provider -> provider.models.filter { it.isEnabled }.map { it.modelId } }
            .filter { it.isNotBlank() }
            .distinct()
    }

    fun complete(model: String, request: LocalOpenAiProtocol.ChatRequest): String = runBlocking {
        val providers = ProviderRepository.allProviders()
        val target = providers.firstNotNullOfOrNull { provider ->
            provider.models.firstOrNull { it.isEnabled && it.modelId == model }?.let { provider to it }
        } ?: error("unknown model: $model")
        val config = RuntimeConfigRepository.configForProviderAndModel(target.first.id, target.second.id)
            ?: error("model is not configured: $model")
        val history = request.historyBeforeLastUser
            .filter { it.role == "user" || it.role == "assistant" }
            .map { AgentModelClient.ConversationMessage(role = it.role, content = it.content) }
        val response = AgentModelClient.complete(
            config = config,
            prompt = request.lastUserPrompt,
            toolExecutor = noTools,
            history = history,
        )
        response.content
    }

    companion object {
        fun router(backend: LocalChatBackend = LocalChatBackend()): LocalChatRouter =
            LocalChatRouter(listModels = { backend.models() }, complete = { model, req -> backend.complete(model, req) })
    }
}
