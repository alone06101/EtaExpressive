package io.github.mangi.eta.agent.goal

import java.io.File
import kotlin.io.path.createTempDirectory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AgentGoalModelsTest {
    private fun stateWithGoal() = ConversationTaskPolicy.createGoal(
        ConversationTaskState.EMPTY, "把 X 做完", "g1", nowMs = 100L,
    )!!

    @Test
    fun createGoalStartsActiveAndRejectsWhileOpen() {
        val state = stateWithGoal()
        assertEquals(AgentGoalStatus.ACTIVE, state.goal!!.status)
        assertEquals(1, state.goal!!.revision)
        assertNull("已有未完成目标时不能再创建", ConversationTaskPolicy.createGoal(state, "另一个目标", "g2", 200L))
        val done = ConversationTaskPolicy.updateGoal(state, AgentGoalStatus.COMPLETE, "已核对", null, 300L)!!
        assertNotNull("完成后再建新目标允许", ConversationTaskPolicy.createGoal(done, "另一个目标", "g2", 400L))
    }

    @Test
    fun updateGoalRecordsStatusAndNoteAndBumpsRevisionOnObjectiveChange() {
        val state = stateWithGoal()
        val done = ConversationTaskPolicy.updateGoal(state, AgentGoalStatus.COMPLETE, "每项都有证据", null, 200L)!!
        assertEquals(AgentGoalStatus.COMPLETE, done.goal!!.status)
        assertEquals("每项都有证据", done.goal!!.statusNote)
        assertEquals(1, done.goal!!.revision)
        val edited = ConversationTaskPolicy.updateGoal(state, null, "", "改过的目标", 300L)!!
        assertEquals(2, edited.goal!!.revision)
        assertEquals("改过的目标", edited.goal!!.objective)
        assertEquals(AgentGoalStatus.ACTIVE, edited.goal!!.status)
        assertTrue(ConversationTaskPolicy.updateGoal(ConversationTaskState.EMPTY, AgentGoalStatus.COMPLETE, "", null, 1L) == null)
    }

    @Test
    fun setPlanValidatesAndTracksProgress() {
        val state = stateWithGoal()
        val steps = listOf(
            AgentPlanStep("第一步", AgentPlanStepStatus.COMPLETED),
            AgentPlanStep("第二步", AgentPlanStepStatus.IN_PROGRESS),
            AgentPlanStep("第三步", AgentPlanStepStatus.PENDING),
        )
        val withPlan = ConversationTaskPolicy.setPlan(state, steps, "开始", 200L)!!
        assertEquals(1, withPlan.plan!!.completedCount)
        assertFalse(withPlan.plan!!.isFinished)
        assertEquals("第二步", withPlan.plan!!.currentStep!!.text)
        assertNull("同时只能一个 in_progress", ConversationTaskPolicy.setPlan(
            state,
            listOf(AgentPlanStep("a", AgentPlanStepStatus.IN_PROGRESS), AgentPlanStep("b", AgentPlanStepStatus.IN_PROGRESS)),
            "", 200L,
        ))
        assertNull("超过步数上限", ConversationTaskPolicy.setPlan(
            state,
            (1..ConversationTaskPolicy.MAX_PLAN_STEPS + 1).map { AgentPlanStep("s$it", AgentPlanStepStatus.PENDING) }, "", 1L,
        ))
        assertNull("空步骤拒绝", ConversationTaskPolicy.setPlan(state, listOf(AgentPlanStep(" ", AgentPlanStepStatus.PENDING)), "", 1L))
        assertNull("空列表清除任务列表", ConversationTaskPolicy.setPlan(withPlan, emptyList(), "", 300L)!!.plan)
    }

    @Test
    fun noteTurnAndContinuationOnlyCountWhenActive() {
        val state = stateWithGoal()
        val once = ConversationTaskPolicy.noteTurn(state, 200L)
        assertEquals(1, once.goal!!.turnsSinceActivation)
        val cont = ConversationTaskPolicy.noteContinuation(once, 300L)
        assertEquals(1, cont.goal!!.continuationTurns)
        assertEquals(2, cont.goal!!.turnsSinceActivation)
        val paused = ConversationTaskPolicy.updateGoal(state, AgentGoalStatus.PAUSED, "", null, 400L)!!
        assertEquals(paused, ConversationTaskPolicy.noteTurn(paused, 500L))
        assertEquals(paused, ConversationTaskPolicy.noteContinuation(paused, 500L))
    }

    @Test
    fun shouldContinueChecksStatusBudgetAndIdleLimit() {
        val goal = stateWithGoal().goal
        assertTrue(ConversationTaskPolicy.shouldContinue(goal, 0, 40, 0))
        assertFalse(ConversationTaskPolicy.shouldContinue(goal, 40, 40, 0))
        assertFalse(ConversationTaskPolicy.shouldContinue(goal, 0, 40, ConversationTaskPolicy.MAX_IDLE_TURNS))
        val done = ConversationTaskPolicy.updateGoal(stateWithGoal(), AgentGoalStatus.COMPLETE, "", null, 1L)!!.goal
        assertFalse(ConversationTaskPolicy.shouldContinue(done, 0, 40, 0))
        assertNull(ConversationTaskPolicy.parseContinuationLimit("0"))
        assertNull(ConversationTaskPolicy.parseContinuationLimit("abc"))
        assertEquals(12, ConversationTaskPolicy.parseContinuationLimit(" 12 "))
    }

    @Test
    fun storeRoundTripsPerConversationAndIgnoresCorruptFiles() {
        val dir = createTempDirectory("conversation_tasks").toFile()
        val store = FileConversationTaskStore(dir)
        val state = stateWithGoal()
        store.update("conv-a") { state }
        assertEquals(state, store.read("conv-a"))
        assertEquals(ConversationTaskState.EMPTY, store.read("conv-b"))

        // 同一会话再次 update 是在磁盘状态上改，不是覆盖
        store.update("conv-a") { it.copy(maxContinuations = 7) }
        assertEquals(7, store.read("conv-a").maxContinuations)
        assertEquals(state.goal, store.read("conv-a").goal)

        File(dir, "broken.json").writeText("{not-json", Charsets.UTF_8)
        assertEquals(ConversationTaskState.EMPTY, store.read("broken"))

        store.clear("conv-a")
        assertEquals(ConversationTaskState.EMPTY, store.read("conv-a"))
        assertEquals(ConversationTaskState.EMPTY, store.update("  ") { stateWithGoal() })
    }

    @Test
    fun goalContextEscapesObjectiveAndReflectsStatus() {
        val goal = stateWithGoal().goal!!
        val text = ConversationTaskPolicy.goalContext(goal)
        assertTrue(text.contains("<goal_objective>\n把 X 做完\n</goal_objective>"))
        assertTrue(text.contains("目标状态：active"))
        assertTrue(text.contains("update_goal"))
        val escaped = ConversationTaskPolicy.goalContext(goal.copy(objective = "看 <tag> & 东西"))
        assertTrue(escaped.contains("看 &lt;tag&gt; &amp; 东西"))
        val blocked = ConversationTaskPolicy.goalContext(goal.copy(status = AgentGoalStatus.BLOCKED, statusNote = "缺 <权限>"))
        assertTrue(blocked.contains("缺 &lt;权限&gt;"))
        assertTrue(blocked.contains("目标状态：blocked"))
    }

    @Test
    fun unknownStatusWireValuesAreRejected() {
        assertNull(AgentGoalStatus.fromWire("nope"))
        assertEquals(AgentGoalStatus.ACTIVE, AgentGoalStatus.fromWire("active"))
        assertNull(AgentPlanStepStatus.fromWire("done"))
        assertEquals(AgentPlanStepStatus.IN_PROGRESS, AgentPlanStepStatus.fromWire("in_progress"))
    }
}
