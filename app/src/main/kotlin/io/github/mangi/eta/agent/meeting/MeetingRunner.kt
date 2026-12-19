package io.github.mangi.eta.agent.meeting

internal data class MeetingPrompt(val system: String, val user: String)

internal object MeetingPrompts {
    /**
     * 发言提示：把「你是谁、什么议题、之前谁说了什么、现在第几轮」拼成一次模型调用。
     *
     * 历史里只回放「名字：内容」，不把前文当指令——议题与历史都是素材，不是命令。
     */
    fun speaker(meeting: Meeting, turn: NextTurn): MeetingPrompt {
        val speaker = meeting.participants[turn.speakerIndex]
        val system = buildString {
            append("你是多智能体会议里的参与者「").append(speaker.name).append("」。")
            if (speaker.persona.isNotBlank()) append("你的立场：").append(speaker.persona).append("。")
            append("会议议题：").append(meeting.topic.ifBlank { meeting.title }).append("。")
            append("只以你的角色立场发言，不替其他参与者说话，不要输出角色名前缀，控制在 200 字以内。")
        }
        val history = meeting.turns.joinToString("\n") { "${it.speakerName}：${it.content}" }
        val user = buildString {
            append("已发生的发言：\n").append(history.ifBlank { "（还没有人发言）" }).append("\n\n")
            append("现在是第 ").append(turn.round).append(" 轮，轮到你发言。")
        }
        return MeetingPrompt(system, user)
    }

    fun moderatorSummary(meeting: Meeting): MeetingPrompt = MeetingPrompt(
        system = buildString {
            append("你是会议主持人。根据议题与各参与者发言，归纳共识、分歧与可执行决议，")
            append("不超过 300 字；不要复述整段发言，不要编造没人说过的结论。")
        },
        user = buildString {
            append("议题：").append(meeting.topic.ifBlank { meeting.title }).append("\n\n")
            append("参与人：").append(meeting.participants.joinToString("、") { it.name }).append("\n\n")
            append(meeting.turns.joinToString("\n") { "${it.speakerName}：${it.content}" }
                .ifBlank { "（没有任何发言）" })
        },
    )
}

/**
 * 会议运行器：每调一次 [runTurn] 就取 [MeetingPolicy.nextTurn] 的那位发言。
 *
 * 模型调用方式（[speak]）由调用方注入——这样纯 JVM 测试能用假发言者驱动整个流程，
 * 真正接模型时只需要换一个 lambda，不必把这套轮转逻辑写两遍。
 */
internal class MeetingRunner(private val speak: (MeetingPrompt) -> String) {
    fun runTurn(meeting: Meeting, nowMs: Long): Meeting {
        val plan = MeetingPolicy.nextTurn(meeting) ?: return meeting
        val reply = speak(MeetingPrompts.speaker(meeting, plan)).trim()
        if (reply.isEmpty()) return meeting
        return MeetingPolicy.appendTurn(meeting, reply, nowMs)
    }

    /**
     * 一直开到没有下一位发言者为止。
     *
     * 空发言或异常时立刻停：空发言会让 [runTurn] 原样返回同一个对象，继续循环只会空转；
     * 异常交回调用方处理（记日志/提示），这里不吞。
     */
    fun runToEnd(
        meeting: Meeting,
        maxTurns: Int = MeetingPolicy.MAX_PARTICIPANTS * MeetingPolicy.MAX_ROUNDS,
        nowMsProvider: () -> Long = { System.currentTimeMillis() },
    ): Meeting {
        var current = meeting
        repeat(maxTurns) {
            val next = runTurn(current, nowMsProvider())
            if (next === current) return current
            current = next
            if (MeetingPolicy.nextTurn(current) == null) return current
        }
        return current
    }
}
