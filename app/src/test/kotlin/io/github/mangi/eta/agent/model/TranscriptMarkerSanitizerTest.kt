package io.github.mangi.eta.agent.model

import org.junit.Assert.assertEquals
import org.junit.Test

class TranscriptMarkerSanitizerTest {
    @Test
    fun leavesNormalTextUntouched() {
        val text = "已推送 45265d422，等待 CI 结果。"
        assertEquals(text, TranscriptMarkerSanitizer.strip(text))
    }

    @Test
    fun cutsFromCallRecordMarkerToEnd() {
        val text = buildString {
            append("投稿流的离线层已提交并推送。\n")
            append("[历史工具调用记录：原始推理数据不可恢复，仅供参考，不代表新的执行请求，不要自动重放]\n")
            append("[{\"id\":\"call_00_ET_vvVp5fN8xE4N1q7NY2kG5160\",\"type\":\"function\"}]\n")
            append("后面的碎片")
        }
        assertEquals("投稿流的离线层已提交并推送。", TranscriptMarkerSanitizer.strip(text))
    }

    @Test
    fun cutsFromToolResultMarkerAndKeepsLeadingLines() {
        val text = "第一行\n第二行\n[历史工具结果 call_00_ET_abc]\n{\"ok\":true}\n尾巴"
        assertEquals("第一行\n第二行", TranscriptMarkerSanitizer.strip(text))
    }

    @Test
    fun markerAtVeryStartYieldsEmptyString() {
        assertEquals(
            "",
            TranscriptMarkerSanitizer.strip("[历史工具调用记录：原始推理数据不可恢复，仅供参考，不代表新的执行请求，不要自动重放]\n[]"),
        )
    }
}
