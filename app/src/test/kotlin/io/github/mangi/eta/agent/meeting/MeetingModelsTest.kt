package io.github.mangi.eta.agent.meeting

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.io.path.createTempDirectory

class MeetingModelsTest {
    private fun meeting(maxRounds: Int = 2) = Meeting(
        id = "m1",
        title = "评审会",
        topic = "要不要做 roleplay 第三步",
        participants = listOf(
            MeetingParticipant(name = "甲", persona = "支持"),
            MeetingParticipant(name = "乙", persona = "反对"),
        ),
        maxRounds = maxRounds,
    )

    @Test
    fun nextTurnWalksParticipantsRoundByRoundThenStops() {
        var m = meeting()
        assertEquals(NextTurn(1, 0), MeetingPolicy.nextTurn(m))
        repeat(4) { i ->
            m = MeetingPolicy.appendTurn(m, "发言$i", nowMs = 100L + i)
        }
        assertNull("满 2 轮后不该再有下一位发言者", MeetingPolicy.nextTurn(m))
        assertEquals(MeetingStatus.CONCLUDED, m.status)
        assertEquals(listOf(1, 1, 2, 2), m.turns.map { it.round })
        assertEquals(listOf("甲", "乙", "甲", "乙"), m.turns.map { it.speakerName })
    }

    @Test
    fun blankSpeechIsIgnoredAndDoesNotAdvanceTurn() {
        val m = MeetingPolicy.appendTurn(meeting(), "   ", nowMs = 1)
        assertTrue(m.turns.isEmpty())
        assertEquals(MeetingStatus.DRAFT, m.status)
    }

    @Test
    fun concludeStoresResolution() {
        val m = MeetingPolicy.conclude(meeting(), "  通过，排到下个版本  ", nowMs = 9)
        assertEquals(MeetingStatus.CONCLUDED, m.status)
        assertEquals("通过，排到下个版本", m.resolution)
    }

    @Test
    fun minutesContainRoundsAndResolution() {
        var m = meeting()
        m = MeetingPolicy.appendTurn(m, "赞同", 1)
        m = MeetingPolicy.appendTurn(m, "反对", 2)
        m = MeetingPolicy.conclude(m, "再议", 3)
        val text = MeetingPolicy.minutes(m)
        assertTrue(text.contains("议题："))
        assertTrue(text.contains("甲（支持）"))
        assertTrue(text.contains("## 第 1 轮"))
        assertTrue(text.contains("- 乙：反对"))
        assertTrue(text.contains("## 决议"))
        assertTrue(text.contains("再议"))
    }

    @Test
    fun meetingRequiresTwoToEightParticipantsAndSaneRounds() {
        runCatching {
            meeting().copy(participants = listOf(MeetingParticipant("独苗")))
        }.onSuccess { throw AssertionError("1 位参与人应被拒绝") }
        runCatching { meeting().copy(maxRounds = 0) }
            .onSuccess { throw AssertionError("maxRounds=0 应被拒绝") }
    }

    @Test
    fun storeRoundTripsSortsAndSkipsCorruptFiles() {
        val dir = createTempDirectory("meetings").toFile()
        try {
            val store = MeetingStore(dir)
            assertTrue(store.list().isEmpty())
            val a = store.save(meeting().copy(id = "a", title = "早会", updatedAtMs = 10))
            val b = store.save(meeting().copy(id = "b", title = "晚会", updatedAtMs = 20))
            assertEquals(listOf("b", "a"), store.list().map { it.id })
            assertEquals("早会", store.load("a")?.title)
            File(dir, "broken.json").writeText("{not-json", Charsets.UTF_8)
            assertEquals(listOf("b", "a"), store.list().map { it.id })
            store.delete("a")
            assertEquals(listOf("b"), store.list().map { it.id })
            assertEquals("晚会", b.title)
            assertEquals("a", a.id)
        } finally {
            dir.deleteRecursively()
        }
    }
}
