package io.github.mangi.eta.agent.mcp

import io.github.mangi.eta.core.AndroidAgentLogger
import io.github.mangi.eta.data.model.McpServerSetting
import io.github.mangi.eta.data.repository.McpServerRepository

internal object McpServerManager {
    /**
     * 最近一次工具发现被截断的原因；null 表示没有发生过。
     *
     * 只在进程内传递，不落库：截断是「这次刷新看到的服务器状态」，不写进
     * mcp_servers 能省掉一次 schema 迁移，界面在刷新后立即读它给出提示即可。
     */
    @Volatile
    var lastTruncation: McpDiscoveryTruncation? = null
        private set

    fun discover(
        server: McpServerSetting,
        bearerToken: String?,
    ): McpServerSetting = McpHttpClient(server, bearerToken).use { client ->
        val discovery = client.discoverTools()
        lastTruncation = discovery.truncation
        discovery.truncation?.let { reason ->
            AndroidAgentLogger.warn(
                "mcp tools truncated: server=" + server.name + " reason=" + reason.name +
                    " tools=" + discovery.tools.size,
            )
        }
        val availableNames = discovery.tools.mapTo(mutableSetOf()) { it.name }
        val refreshedAt = System.currentTimeMillis()
        server.copy(
            tools = discovery.tools,
            enabledToolNames = server.enabledToolNames.intersect(availableNames),
            lastRefreshedAt = refreshedAt,
            lastProtocolVersion = discovery.protocolVersion,
            toolsExpireAt = discovery.cacheTtlMs?.let { ttl ->
                if (ttl > Long.MAX_VALUE - refreshedAt) Long.MAX_VALUE else refreshedAt + ttl
            },
        )
    }

    suspend fun refresh(serverId: String): McpServerSetting {
        val server = requireNotNull(McpServerRepository.serverById(serverId)) {
            "MCP 服务器不存在"
        }
        val refreshed = discover(server, McpServerRepository.bearerToken(serverId))
        McpServerRepository.update(refreshed)
        return refreshed
    }
}
