package io.github.mangi.eta.agent.memory

import io.github.mangi.eta.agent.memory.tier.MemoryTierEntry
import io.github.mangi.eta.agent.memory.tier.MemoryTierStore
import io.github.mangi.eta.data.repository.AgentMemorySnapshot

/**
 * 记忆上下文按会话固定，保证系统提示在多轮对话间逐字节不变。
 *
 * 记忆位于系统提示里，而系统提示是请求前缀的开头：每次写入都重建它，会让该会话此前的
 * 全部历史失去前缀缓存。本会话自己写入的内容已经以工具调用的形式留在历史里，模型无需
 * 从系统提示再看一遍，因此只要记忆没有被外部来源（别的会话、用户在设置页编辑）改动，
 * 就继续沿用首次注入的快照；被外部改动或上下文换窗口时才重新注入。
 *
 * 只在进程内保存：进程重启后首轮重新注入一次，代价是一次缓存未命中，不影响正确性。
 */
internal object ConversationMemoryPins {
    private class Pin(
        val context: AgentMemoryContext,
        val contextWindow: Int?,
        var knownRevision: String,
        /** 分层记忆的内容指纹：分层条目变了也要重新注入，否则新晋升的 L4 永远进不了系统提示。 */
        val tiersRevision: String,
    )

    private const val MAX_PINS = 32

    private val pins = object : LinkedHashMap<String, Pin>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Pin>?): Boolean = size > MAX_PINS
    }

    @Synchronized
    fun contextFor(
        conversationId: String?,
        snapshot: AgentMemorySnapshot,
        contextWindow: Int?,
        tiers: List<MemoryTierEntry> = emptyList(),
    ): AgentMemoryContext {
        val tiersRevision = MemoryTierStore.revisionOf(tiers)
        if (conversationId != null) {
            val pin = pins[conversationId]
            if (pin != null && pin.knownRevision == snapshot.revision &&
                pin.contextWindow == contextWindow && pin.tiersRevision == tiersRevision
            ) {
                return pin.context
            }
        }
        val context = AgentMemoryContextBuilder.build(snapshot, contextWindow, tiers)
        if (conversationId != null) pins[conversationId] = Pin(context, contextWindow, snapshot.revision, tiersRevision)
        return context
    }

    /** 本会话的记忆写入成功后调用：这次变化已经在历史里，不算外部改动。 */
    @Synchronized
    fun recordOwnWrite(conversationId: String?, revision: String) {
        if (conversationId == null || revision.isBlank()) return
        pins[conversationId]?.knownRevision = revision
    }

    @Synchronized
    fun forget(conversationId: String?) {
        if (conversationId != null) pins.remove(conversationId)
    }
}
