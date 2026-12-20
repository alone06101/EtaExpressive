package io.github.mangi.eta.agent.meeting

import kotlinx.serialization.Serializable

/** 会议状态：草稿（还没开场）→ 进行中 → 已收尾。 */
@Serializable
internal enum class MeetingStatus { DRAFT, RUNNING, CONCLUDED }

/**
 * 会议参与人。
 *
 * [persona] 是这位参与者的一句话立场/职责，会作为发言约束进提示；模型可留空（回落全局默认）。
 */
@Serializable
internal data class MeetingParticipant(
    val name: String,
    val persona: String = "",
    val providerId: String = "",
    val modelId: String = "",
)

@Serializable
internal data class MeetingTurn(
    val speakerIndex: Int,
    val speakerName: String,
    val round: Int,
    val content: String,
    val createdAtMs: Long = 0L,
)

/**
 * 一场会议：标题 + 议题 + 参与人 + 轮次上限 + 已发生的发言 + 决议。
 *
 * 刻意只存数据、不存运行态：谁在发言、现在轮到谁，由 [MeetingPolicy.nextTurn] 从 turns 推导，
 * 不落一份可能和发言记录对不上的游标。
 */
@Serializable
internal data class Meeting(
    val id: String,
    val title: String,
    val topic: String,
    val participants: List<MeetingParticipant>,
    val maxRounds: Int = 3,
    val status: MeetingStatus = MeetingStatus.DRAFT,
    val turns: List<MeetingTurn> = emptyList(),
    val resolution: String = "",
    val createdAtMs: Long = 0L,
    val updatedAtMs: Long = 0L,
) {
    init {
        require(id.isNotBlank()) { "会议 id 不能为空" }
        require(title.isNotBlank()) { "会议标题不能为空" }
        require(participants.size in MeetingPolicy.MIN_PARTICIPANTS..MeetingPolicy.MAX_PARTICIPANTS) {
            "会议需要 ${MeetingPolicy.MIN_PARTICIPANTS} 到 ${MeetingPolicy.MAX_PARTICIPANTS} 位参与人"
        }
        require(maxRounds in MeetingPolicy.MIN_ROUNDS..MeetingPolicy.MAX_ROUNDS) {
            "最大轮数必须在 ${MeetingPolicy.MIN_ROUNDS}..${MeetingPolicy.MAX_ROUNDS} 之间"
        }
    }
}

internal data class NextTurn(val round: Int, val speakerIndex: Int)

internal object MeetingPolicy {
    const val MIN_PARTICIPANTS = 2
    const val MAX_PARTICIPANTS = 8
    const val MIN_ROUNDS = 1
    const val MAX_ROUNDS = 12

    /** 下一位发言者：按参与人顺序环形推进；已到轮次上限或已收尾时返回 null。 */
    fun nextTurn(meeting: Meeting): NextTurn? {
        if (meeting.status == MeetingStatus.CONCLUDED) return null
        val total = meeting.participants.size * meeting.maxRounds
        if (meeting.turns.size >= total) return null
        return NextTurn(
            round = meeting.turns.size / meeting.participants.size + 1,
            speakerIndex = meeting.turns.size % meeting.participants.size,
        )
    }

    /** 记一次发言：轮次/发言者由 [nextTurn] 推导；达到总发言数后自动收尾。 */
    fun appendTurn(meeting: Meeting, content: String, nowMs: Long): Meeting {
        val plan = nextTurn(meeting) ?: return meeting
        val trimmed = content.trim()
        if (trimmed.isEmpty()) return meeting
        val speaker = meeting.participants[plan.speakerIndex]
        val turns = meeting.turns + MeetingTurn(
            speakerIndex = plan.speakerIndex,
            speakerName = speaker.name,
            round = plan.round,
            content = trimmed,
            createdAtMs = nowMs,
        )
        val finished = turns.size >= meeting.participants.size * meeting.maxRounds
        return meeting.copy(
            turns = turns,
            status = if (finished) MeetingStatus.CONCLUDED else MeetingStatus.RUNNING,
            updatedAtMs = nowMs,
        )
    }

    fun conclude(meeting: Meeting, resolution: String, nowMs: Long): Meeting =
        meeting.copy(
            status = MeetingStatus.CONCLUDED,
            resolution = resolution.trim(),
            updatedAtMs = nowMs,
        )

    /** 把会议导出成可读纪要：议题、参与人、逐轮发言、决议。 */
    fun minutes(meeting: Meeting): String = buildString {
        append("# ").append(meeting.title).append('\n')
        append("议题：").append(meeting.topic.ifBlank { "（未填写）" }).append('\n')
        append("参与人：").append(
            meeting.participants.joinToString("、") { p ->
                if (p.persona.isBlank()) p.name else "${p.name}（${p.persona}）"
            },
        ).append('\n')
        var lastRound = 0
        meeting.turns.forEach { turn ->
            if (turn.round != lastRound) {
                lastRound = turn.round
                append("\n## 第 ").append(turn.round).append(" 轮\n")
            }
            append("- ").append(turn.speakerName).append("：").append(turn.content).append('\n')
        }
        if (meeting.resolution.isNotBlank()) {
            append("\n## 决议\n").append(meeting.resolution).append('\n')
        }
    }
}

/** 新建对话框里那行参与人文本的解析：逗号分隔；每项可用「名字:立场」（中英文冒号都算）。 */
internal object MeetingParticipantParser {
    fun parse(text: String): List<MeetingParticipant> = text
        .split(',', '，')
        .map { it.trim() }
        .filter { it.isNotBlank() }
        .map { entry ->
            val parts = entry.split(':', '：', limit = 2)
            MeetingParticipant(
                name = parts[0].trim(),
                persona = parts.getOrNull(1)?.trim().orEmpty(),
            )
        }
}
