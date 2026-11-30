package io.github.mangi.eta.agent.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 悬空工具声明（只有调用、没有结果）不得让整段历史失去压缩能力。
 *
 * 现场：长会话里某轮工具被杀或中断，assistant 的 tool_calls 永远等不到结果。
 * collectCuts 的 pending 从此非空，availableCuts 只剩 [0]，压缩再也挑不出范围；
 * 会话只能一路涨到上游拒收，界面上表现为一直重连失败。
 */
class AgentCompressionDanglingTest {
    private fun msg(role: String, text: String = "", id: String = "", calls: String = "") =
        AgentModelClient.ConversationMessage(role, content = text, toolCallId = id, toolCallsJson = calls)

    @Test
    fun repairingDanglingDeclarationsRestoresLaterCuts() {
        val history = listOf(
            msg("system", "sys"),
            msg("user", "first"),
            msg("assistant", calls = """[{"id":"lost"}]"""),
            msg("user", "second"),
            msg("assistant", "answer"),
            msg("user", "third"),
        )
        // 未修复时：悬空声明把 pending 永久占住，后面再无切点——这就是长会话
        // 压不下去、一路涨到上游拒收的现场。
        assertFalse(AgentCompressionBoundary.availableCuts(history).contains(3))
        // 修复后：声明退化成正文，切点恢复，历史重新可压缩。
        val repaired = AgentCompressionBoundary.repairDanglingCalls(history)
        val cuts = AgentCompressionBoundary.availableCuts(repaired)
        assertTrue(cuts.contains(3))
        assertTrue(cuts.size >= 3)
        // 修复后严格校验也能过：不再有悬空批次。
        assertEquals(repaired.size, AgentCompressionBoundary.balancedCuts(repaired).last())
    }

    @Test
    fun repairedDanglingDeclarationsKeepTheirText() {
        val dangling = msg("assistant", "我尝试读取那个文件", calls = """[{"id":"lost"}]""")
        val history = listOf(msg("user", "go"), dangling)
        val repaired = AgentCompressionBoundary.repairDanglingCalls(history)
        assertEquals(history.size, repaired.size)
        assertEquals("", repaired[1].toolCallsJson)
        assertEquals("我尝试读取那个文件", repaired[1].content)
        assertEquals("", repaired[1].toolCallId)
        // 只改副本，持久化历史保持原样。
        assertSame(dangling, history[1])
    }

    @Test
    fun fullyPairedHistoryKeepsItsIdentity() {
        val healthy = listOf(
            msg("user", "go"),
            msg("assistant", calls = """[{"id":"a"}]"""),
            msg("tool", "ok", "a"),
        )
        // 返回同一实例，摘要回放的快照校验才不会因为无谓复制而失效。
        assertSame(healthy, AgentCompressionBoundary.repairDanglingCalls(healthy))
    }

    @Test
    fun parallelBatchStillCompletesBeforeTheCut() {
        val history = listOf(
            msg("user", "go"),
            msg("assistant", calls = """[{"id":"a"},{"id":"b"}]"""),
            msg("tool", "one", "a"),
            msg("tool", "two", "b"),
            msg("user", "next"),
        )
        val cuts = AgentCompressionBoundary.availableCuts(history)
        // 批次中间不许切。
        assertFalse(cuts.contains(2))
        assertFalse(cuts.contains(3))
        assertTrue(cuts.contains(4))
        assertSame(history, AgentCompressionBoundary.repairDanglingCalls(history))
    }
}
