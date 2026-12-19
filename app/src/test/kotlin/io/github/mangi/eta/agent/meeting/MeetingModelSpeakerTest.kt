package io.github.mangi.eta.agent.meeting

import org.junit.Assert.assertTrue
import org.junit.Test

class MeetingModelSpeakerTest {
    @Test
    fun missingConfigFailsLoudlyInsteadOfUsingSomeoneElsesModel() {
        val speaker = MeetingModelSpeaker(configFor = { null })
        val failure = runCatching {
            speaker.speakFor(MeetingParticipant(name = "乙"))(MeetingPrompt("s", "u"))
        }.exceptionOrNull()
        assertTrue(failure is IllegalStateException)
        assertTrue(failure!!.message!!.contains("乙"))
        assertTrue(failure.message!!.contains("没有可用模型"))
    }
}
