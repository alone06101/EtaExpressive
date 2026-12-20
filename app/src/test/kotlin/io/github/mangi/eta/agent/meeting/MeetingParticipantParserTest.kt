package io.github.mangi.eta.agent.meeting

import org.junit.Assert.assertEquals
import org.junit.Test

class MeetingParticipantParserTest {
    @Test
    fun splitsNamesAndStancesWithBothColons() {
        val parsed = MeetingParticipantParser.parse("甲:支持, 乙：反对")
        assertEquals(listOf("甲", "乙"), parsed.map { it.name })
        assertEquals(listOf("支持", "反对"), parsed.map { it.persona })
    }

    @Test
    fun nameWithoutStanceGetsBlankPersona() {
        val parsed = MeetingParticipantParser.parse("甲,乙")
        assertEquals(listOf("", ""), parsed.map { it.persona })
        assertEquals(listOf("甲", "乙"), parsed.map { it.name })
    }

    @Test
    fun stanceKeepsItsOwnColonsAndDropsBlankItems() {
        val parsed = MeetingParticipantParser.parse(" 甲 : 支持 : 更激进 , , 乙 ")
        assertEquals(2, parsed.size)
        assertEquals("甲", parsed[0].name)
        assertEquals("支持 : 更激进", parsed[0].persona)
        assertEquals("乙", parsed[1].name)
        assertEquals("", parsed[1].persona)
    }

    @Test
    fun fullWidthCommaAndEmptyText() {
        assertEquals(0, MeetingParticipantParser.parse("   ").size)
        assertEquals(listOf("甲", "乙"), MeetingParticipantParser.parse("甲，乙").map { it.name })
    }
}
