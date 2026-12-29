package io.github.mangi.eta.agent.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class AgentModelFallbackTest {

    @Before
    fun clean() {
        AgentModelFallback.resetCooldownsForTests()
    }

    @Test
    fun `parse ignores malformed entries and round trips`() {
        val raw = """
            [{"provider":"deepseek","model":"deepseek-chat"},
             {"provider":"","model":"x"},
             {"provider":"siliconflow","model":"deepseek-ai/DeepSeek-V4.1-Flash"}]
        """.trimIndent()

        val targets = AgentModelFallback.parse(raw)

        assertEquals(2, targets.size)
        assertEquals(FallbackTarget("deepseek", "deepseek-chat"), targets[0])
        assertEquals(AgentModelFallback.parse(raw), AgentModelFallback.parse(AgentModelFallback.encode(targets)))
        assertEquals(targets, AgentModelFallback.parse(AgentModelFallback.encode(targets)))
        assertTrue(AgentModelFallback.parse("not json").isEmpty())
        assertTrue(AgentModelFallback.parse("").isEmpty())
    }

    @Test
    fun `failed targets enter cooldown and recover later`() {
        val a = FallbackTarget("deepseek", "deepseek-chat")
        val b = FallbackTarget("siliconflow", "deepseek-ai/DeepSeek-V4.1-Flash")
        val chain = listOf(a, b)
        val now = 1_000_000L

        AgentModelFallback.markFailed(a, now)

        assertEquals(listOf(b), AgentModelFallback.eligible(chain, now))
        assertEquals(listOf(a, b), AgentModelFallback.eligible(chain, now + AgentModelFallback.COOLDOWN_MS + 1))

        AgentModelFallback.markSucceeded(a)
        assertEquals(listOf(a, b), AgentModelFallback.eligible(chain, now))
    }

    @Test
    fun `last use round trips and rejects blank endpoints`() {
        val entry = FallbackLastUse(ts = 1234L, from = "DeepSeek", to = "硅基流动", reason = "QUOTA")
        val parsed = AgentModelFallbackLastUseStore.parse(AgentModelFallbackLastUseStore.encode(entry))
        assertEquals(entry, parsed)
        assertEquals(null, AgentModelFallbackLastUseStore.parse(""))
        assertEquals(null, AgentModelFallbackLastUseStore.parse("not json"))
        assertEquals(null, AgentModelFallbackLastUseStore.parse("{\"from\":\"\",\"to\":\"X\"}"))
    }
}
