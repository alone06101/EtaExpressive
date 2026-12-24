package io.github.mangi.eta.agent.goal

import java.io.File
import kotlin.io.path.createTempDirectory
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AgentGoalToolExecutorTest {
    private fun setup(conversationId: String = "conv-1"): Triple<FileConversationTaskStore, AgentGoalToolExecutor, LongArray> {
        val dir = createTempDirectory("goal-tools").toFile()
        val store = FileConversationTaskStore(dir)
        val clock = longArrayOf(1_000L)
        val executor = AgentGoalToolExecutor(
            store = store,
            conversationId = conversationId,
            clock = { clock[0] },
            newGoalId = { "goal-1" },
        )
        return Triple(store, executor, clock)
    }

    private fun AgentGoalToolExecutor.json(name: String, args: String = "{}") = JSONObject(execute(name, JSONObject(args)))

    @Test
    fun getGoalIsNullBeforeAnyGoalExists() {
        val (_, executor, _) = setup()
        val result = executor.json(AgentGoalToolCatalog.GET_GOAL)
        assertTrue(result.getBoolean("ok"))
        assertEquals(JSONObject.NULL, result.get("goal"))
        assertTrue(executor.handles(AgentGoalToolCatalog.CREATE_GOAL))
        assertFalse(executor.handles("update_plan"))
    }

    @Test
    fun createGoalStartsActiveAndSecondCreateIsRejected() {
        val (store, executor, _) = setup()
        val created = executor.json(AgentGoalToolCatalog.CREATE_GOAL, """{"objective":"把 X 做完"}""")
        assertTrue(created.getBoolean("ok"))
        assertEquals("active", created.getJSONObject("goal").getString("status"))
        assertEquals("goal-1", created.getJSONObject("goal").getString("id"))
        // 当前这一轮就是第一个目标回合
        assertEquals(1, store.read("conv-1").goal!!.turnsSinceActivation)

        val again = executor.json(AgentGoalToolCatalog.CREATE_GOAL, """{"objective":"另一个"}""")
        assertFalse(again.getBoolean("ok"))
        assertEquals("GOAL_EXISTS", again.getString("code"))

        val blank = executor.json(AgentGoalToolCatalog.CREATE_GOAL, """{"objective":"  "}""")
        assertFalse(blank.getBoolean("ok"))
        assertEquals("INVALID_ARGUMENTS", blank.getString("code"))
    }

    @Test
    fun updateGoalRequiresSummaryAndCorrectStatus() {
        val (_, executor, _) = setup()
        val noGoal = executor.json(AgentGoalToolCatalog.UPDATE_GOAL, """{"status":"complete","summary":"x"}""")
        assertEquals("NO_GOAL", noGoal.getString("code"))

        executor.json(AgentGoalToolCatalog.CREATE_GOAL, """{"objective":"目标"}""")
        val badStatus = executor.json(AgentGoalToolCatalog.UPDATE_GOAL, """{"status":"active"}""")
        assertEquals("INVALID_ARGUMENTS", badStatus.getString("code"))
        val noSummary = executor.json(AgentGoalToolCatalog.UPDATE_GOAL, """{"status":"complete"}""")
        assertEquals("INVALID_ARGUMENTS", noSummary.getString("code"))

        val done = executor.json(AgentGoalToolCatalog.UPDATE_GOAL, """{"status":"complete","summary":"每项已验证"}""")
        assertTrue(done.getBoolean("ok"))
        assertEquals("complete", done.getJSONObject("goal").getString("status"))
        assertEquals("每项已验证", done.getJSONObject("goal").getString("status_note"))

        val again = executor.json(AgentGoalToolCatalog.UPDATE_GOAL, """{"status":"paused"}""")
        assertEquals("GOAL_ALREADY_COMPLETE", again.getString("code"))
    }

    @Test
    fun blockedNeedsThreeGoalTurns() {
        val (store, executor, _) = setup()
        executor.json(AgentGoalToolCatalog.CREATE_GOAL, """{"objective":"目标"}""")
        val early = executor.json(AgentGoalToolCatalog.UPDATE_GOAL, """{"status":"blocked","summary":"缺权限"}""")
        assertFalse(early.getBoolean("ok"))
        assertEquals("BLOCKED_TOO_EARLY", early.getString("code"))

        // 再补两轮（自动续跑），凑满 3 轮
        store.update("conv-1") { ConversationTaskPolicy.noteContinuation(ConversationTaskPolicy.noteContinuation(it, 2_000L), 3_000L) }
        val blocked = executor.json(AgentGoalToolCatalog.UPDATE_GOAL, """{"status":"blocked","summary":"缺权限"}""")
        assertTrue(blocked.getBoolean("ok"))
        assertEquals("blocked", blocked.getJSONObject("goal").getString("status"))

        val pausedAfterBlocked = executor.json(AgentGoalToolCatalog.UPDATE_GOAL, """{"status":"blocked","summary":"x"}""")
        assertEquals("GOAL_NOT_ACTIVE", pausedAfterBlocked.getString("code"))

        val paused = executor.json(AgentGoalToolCatalog.UPDATE_GOAL, """{"status":"paused"}""")
        assertTrue(paused.getBoolean("ok"))
        assertEquals("paused", paused.getJSONObject("goal").getString("status"))
    }

    @Test
    fun blankConversationIdIsRejected() {
        val (_, executor, _) = setup(conversationId = "  ")
        val result = executor.json(AgentGoalToolCatalog.GET_GOAL)
        assertEquals("SESSION_UNAVAILABLE", result.getString("code"))
    }

    @Test
    fun unknownToolIsRejected() {
        val (_, executor, _) = setup()
        assertEquals("TOOL_NOT_AVAILABLE", executor.json("update_plan").getString("code"))
    }
}
