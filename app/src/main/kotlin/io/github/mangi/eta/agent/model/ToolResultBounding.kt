package io.github.mangi.eta.agent.model

/**
 * 工具结果入历史时的「有界预览」拼装。
 *
 * 抽成纯函数是为了能直接测：真机上出问题时最难确认的就是「提示里到底给了模型什么」。
 *
 * 两个分支的区别：
 * - 有存档：告诉模型原文在哪、用哪个工具读回来，**不要重跑命令**；
 * - 无存档（存档失败或未启用）：退回旧行为，让模型用更窄的范围重新调用工具。
 */
internal object ToolResultBounding {

    fun compose(
        content: String,
        headChars: Int,
        tailChars: Int,
        checkpoint: String?,
    ): String {
        val head = content.take(headChars)
        val tail = content.takeLast(tailChars)
        val omitted = content.length - head.length - tail.length
        val hint = if (checkpoint != null) {
            "\n\n…[省略 $omitted 字符：工具结果入历史时只保留头 $headChars / " +
                "尾 $tailChars 字符。完整原文已存档：context-checkpoint:$checkpoint，" +
                "用 ${AgentCompactionArchive.TOOL} 读取后续片段，不要重复执行命令。]…\n\n"
        } else {
            "\n\n…[省略 $omitted 字符：工具结果入历史时只保留头 $headChars / " +
                "尾 $tailChars 字符。需要后续内容请用更窄的范围重新调用该工具。]…\n\n"
        }
        return head + hint + tail
    }
}
