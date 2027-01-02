package io.github.mangi.eta.agent.localserver

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * 本地聊天服务的生命周期：读设置 → 起 [LocalChatServer]（配 [LocalChatBackend.router]）→ 发布状态。
 *
 * 首次开启时生成并保存 token；停止时把 enabled 写回 false。
 */
internal object LocalChatServerManager {
    private val _status = MutableStateFlow<LocalServerStatus>(LocalServerStatus.Stopped)
    val status: StateFlow<LocalServerStatus> = _status
    private var server: LocalChatServer? = null

    @Synchronized
    fun start(context: Context): LocalServerStatus {
        stopInternal()
        val loaded = LocalServerSettings.load(context)
        val token = loaded.token.ifBlank { LocalServerSettings.newToken() }
        val config = loaded.copy(enabled = true, token = token)
        LocalServerSettings.save(context, config)
        _status.value = LocalServerStatus.Starting
        // MCP 的 lsp_* 工具要跑 root 命令（作用域/日志/重启），先把 Application context 交给路由器。
        LocalMcpRouter.attach(context)
        val created = LocalChatServer(handler = LocalChatBackend.router()::handle)
        val result = created.start(port = config.port, lanAccess = config.lanAccess, token = token)
        if (result is LocalServerStatus.Running) server = created
        _status.value = result
        return result
    }

    @Synchronized
    fun stop(context: Context) {
        stopInternal()
        LocalServerSettings.save(context, LocalServerSettings.load(context).copy(enabled = false))
        _status.value = LocalServerStatus.Stopped
    }

    private fun stopInternal() {
        server?.stop()
        server = null
    }
}
