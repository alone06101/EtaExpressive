package io.github.mangi.eta.agent.meeting

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MeetingRunnerTest {
    private fun meeting() = Meeting(
        id = "m1",
        title = "评审会",
        topic = "要不要做 roleplay 第三步",
        participants = listOf(
            MeetingParticipant(name = "甲", persona = "支持"),
            MeetingParticipant(name = "乙", persona = "反对"),
        ),
        maxRounds = 2,
    )

    @Test
    fun speakerPromptCarriesPersonaTopicAndHistory() {
        var m = meeting()
        m = MeetingPolicy.appendTurn(m, "我支持", 1)
        val prompt = MeetingPrompts.speaker(m, MeetingPolicy.nextTurn(m)!!)
        assertTrue(prompt.system.contains("乙"))
        assertTrue(prompt.system.contains("你的立场：反对"))
        assertTrue(prompt.system.contains("要不要做 roleplay 第三步"))
        assertTrue(prompt.user.contains("甲：我支持"))
        assertTrue(prompt.user.contains("第 1 轮"))
        assertTrue("还没人发言时也要给占位而不是空历史", MeetingPrompts.speaker(meeting(), NextTurn(1, 0)).user.contains("还没有人发言"))
    }

    @Test
    fun moderatorPromptListsParticipantsAndAllTurns() {
        var m = meeting()
        m = MeetingPolicy.appendTurn(m, "我支持", 1)
        val prompt = MeetingPrompts.moderatorSummary(m)
        assertTrue(prompt.user.contains("参与人：甲、乙"))
        assertTrue(prompt.user.contains("甲：我支持"))
        assertTrue(prompt.system.contains("不要编造"))
    }

    @Test
    fun runTurnConsumesOneTurnAndEmptyReplyStops() {
        var calls = 0
        val runner = MeetingRunner { calls++; "  第${calls}次发言  " }
        val after = runner.runTurn(meeting(), 10)
        assertEquals(1, after.turns.size)
        assertEquals("第1次发言", after.turns.first().content)
        assertEquals(MeetingStatus.RUNNING, after.status)

        val silent = MeetingRunner { "   " }
        assertEquals("空发言不该推进轮次", meeting().turns.size, silent.runTurn(meeting(), 10).turns.size)
    }

    @Test
    fun runToEndStopsAfterRoundLimit() {
        var calls = 0
        val runner = MeetingRunner { calls++; "发言$calls" }
        val done = runner.runToEnd(meeting(), nowMsProvider = { 100L + calls })
        assertEquals(4, calls)
        assertEquals(4, done.turns.size)
        assertEquals(MeetingStatus.CONCLUDED, done.status)
        assertEquals(listOf("甲", "乙", "甲", "乙"), done.turns.map { it.speakerName })
    }

    @Test
    fun runToEndStopsOnEmptyReplyInsteadOfSpinning() {
        var calls = 0
        val runner = MeetingRunner { calls++; if (calls > 1) " " else "第一句" }
        val stopped = runner.runToEnd(meeting())
        assertEquals(1, stopped.turns.size)
        assertEquals(2, calls)
    }
}
