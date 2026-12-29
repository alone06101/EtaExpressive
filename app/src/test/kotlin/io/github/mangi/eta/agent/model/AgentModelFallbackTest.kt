package io.github.mangi.eta.agent.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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

    @Test
    fun `cooldown remaining reports minutes and does not go negative`() {
        val a = FallbackTarget("deepseek", "deepseek-chat")
        val now = 2_000_000L
        AgentModelFallback.resetCooldownsForTests()
        assertEquals(0L, AgentModelFallback.cooldownRemaining(a, now))

        AgentModelFallback.markFailed(a, now)
        assertEquals(AgentModelFallback.COOLDOWN_MS, AgentModelFallback.cooldownRemaining(a, now))
        assertEquals(AgentModelFallback.COOLDOWN_MS - 60_000L, AgentModelFallback.cooldownRemaining(a, now + 60_000L))
        assertEquals(0L, AgentModelFallback.cooldownRemaining(a, now + AgentModelFallback.COOLDOWN_MS + 1))

        AgentModelFallback.resetAllCooldowns()
        assertEquals(listOf(a), AgentModelFallback.eligible(listOf(a), now))
        assertEquals(0L, AgentModelFallback.cooldownRemaining(a, now))
    }

    @Test
    fun `switch throttle blocks the same provider for 60s then reopens`() {
        AgentModelFallback.resetCooldownsForTests()
        val t0 = 10_000L
        assertTrue(AgentModelFallback.canSwitch("p1", t0))
        AgentModelFallback.markSwitch("p1", t0)
        assertFalse(AgentModelFallback.canSwitch("p1", t0 + 59_999L))
        assertEquals(1L, AgentModelFallback.switchThrottleRemaining("p1", t0 + 59_999L))
        assertTrue(AgentModelFallback.canSwitch("p1", t0 + 60_000L))
        assertTrue(AgentModelFallback.canSwitch("p2", t0 + 1_000L))
        AgentModelFallback.resetCooldownsForTests()
        assertTrue(AgentModelFallback.canSwitch("p1", t0))
    }

    @Test
    fun `cooling reason survives markFailed and clears on success`() {
        AgentModelFallback.resetCooldownsForTests()
        val a = FallbackTarget("p1", "m1")
        val now = 5_000_000L
        AgentModelFallback.markFailed(a, now, AgentModelFailure.PermanentReason.QUOTA)
        assertEquals(AgentModelFailure.PermanentReason.QUOTA, AgentModelFallback.coolingReason(a, now))
        assertEquals(null, AgentModelFallback.coolingReason(a, now + AgentModelFallback.COOLDOWN_MS + 1))
        AgentModelFallback.markSucceeded(a)
        assertEquals(null, AgentModelFallback.coolingReason(a, now))
        AgentModelFallback.markFailed(a, now)
        assertEquals(null, AgentModelFallback.coolingReason(a, now))
    }

    @Test
    fun `cooldown store round trips and drops invalid entries`() {
        val entries = mapOf(
            "p1|m1" to FallbackCooldownRecord(until = 123_456L, reason = "QUOTA"),
            "p2|m2" to FallbackCooldownRecord(until = 999L, reason = ""),
        )
        assertEquals(entries, AgentModelFallbackCooldownStore.parse(AgentModelFallbackCooldownStore.encode(entries)))
        assertTrue(AgentModelFallbackCooldownStore.parse("").isEmpty())
        assertTrue(AgentModelFallbackCooldownStore.parse("oops").isEmpty())
        assertTrue(AgentModelFallbackCooldownStore.parse("{\"k\":{\"until\":0}}").isEmpty())
    }
}
