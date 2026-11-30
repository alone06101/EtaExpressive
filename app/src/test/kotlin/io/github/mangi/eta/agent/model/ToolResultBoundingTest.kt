package io.github.mangi.eta.agent.model

import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 工具结果有界预览的提示文本。
 *
 * 真机上最难确认的就是「提示里到底给了模型什么」：这里把两个分支固定下来。
 */
class ToolResultBoundingTest {

    private val body = "x".repeat(20_000)

    @Test
    fun withCheckpointItPointsAtTheArchiveInsteadOfRerunning() {
        val composed = ToolResultBounding.compose(
            content = body,
            headChars = 8000,
            tailChars = 2000,
            checkpoint = "11111111-2222-3333-4444-555555555555",
        )

        assertTrue(composed.contains("context-checkpoint:11111111-2222-3333-4444-555555555555"))
        assertTrue(composed.contains(AgentCompactionArchive.TOOL))
        assertTrue(composed.contains("不要重复执行命令"))
        // 头尾都在，中间是提示。
        assertTrue(composed.startsWith("x".repeat(100)))
        assertTrue(composed.endsWith("x".repeat(100)))
    }

    @Test
    fun withoutCheckpointItFallsBackToNarrowerRecall() {
        val composed = ToolResultBounding.compose(
            content = body,
            headChars = 8000,
            tailChars = 2000,
            checkpoint = null,
        )

        assertTrue(composed.contains("重新调用该工具"))
        assertTrue(!composed.contains("context-checkpoint:"))
    }

    @Test
    fun omittedCountMatchesWhatWasCut() {
        val composed = ToolResultBounding.compose(
            content = body,
            headChars = 8000,
            tailChars = 2000,
            checkpoint = null,
        )
        val omitted = body.length - 8000 - 2000
        assertTrue(composed.contains("省略 $omitted 字符"))
    }
}
