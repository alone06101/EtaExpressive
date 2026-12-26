package io.github.mangi.eta.agent.model

/**
 * 剥离「历史工具调用记录 / 历史工具结果」转录标记。
 *
 * 这些标记由 [ResponsesRequestBuilder] 在 DeepSeek 推理回放时补进请求，只给模型看历史证据；
 * 但文本同形于正文，模型会照抄进自己的回复，再被存库、显示在气泡里。
 *
 * 规则：一旦出现任一标记，就从该标记所在行的行首截断到消息末尾——标记之后的内容都是回灌的
 * 转录碎片，真正的正文都在标记之前。
 */
internal object TranscriptMarkerSanitizer {
    private const val CALL_RECORD_PREFIX = "[历史工具调用记录："
    private const val TOOL_RESULT_PREFIX = "[历史工具结果 "

    fun strip(text: String): String {
        if (text.isEmpty()) return text
        val callIndex = text.indexOf(CALL_RECORD_PREFIX)
        val resultIndex = text.indexOf(TOOL_RESULT_PREFIX)
        val cut = listOf(callIndex, resultIndex).filter { it >= 0 }.minOrNull() ?: return text
        val lineStart = text.lastIndexOf('\n', cut)
        val head = if (lineStart <= 0) "" else text.substring(0, lineStart)
        return head.trimEnd()
    }
}
