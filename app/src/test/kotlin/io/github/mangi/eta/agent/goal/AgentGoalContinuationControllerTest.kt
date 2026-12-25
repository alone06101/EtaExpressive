package io.github.mangi.eta.agent.goal

import kotlin.io.path.createTempDirectory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AgentGoalContinuationControllerTest {
    private fun store() = FileConversationTaskStore(createTempDirectory("goal-cont").toFile())

    private fun seeded(store: ConversationTaskStore, max: Int = ConversationTaskState.DEFAULT_MAX_CONTINUATIONS) {
        store.update("conv-1") { state ->
            ConversationTaskPolicy.createGoal(state, "把 X 做完", "g1", nowMs = 100L)!!.copy(maxContinuations = max)
        }
    }

    @Test
    fun noGoalMeansNoContinuation() {
        val controller = AgentGoalContinuationController(store(), "conv-1", clock = { 1_000L })
        assertNull(controller.onRunStart())
        assertNull(controller.onNaturalFinish(setOf("run_command")))
    }

    @Test
    fun activeGoalContinuesAndCountsTurns() {
        val s = store()
        seeded(s)
        val controller = AgentGoalContinuationController(s, "conv-1", clock = { 2_000L })
        assertNotNull(controller.onRunStart())
        // 用户触发的这一轮算一个目标回合
        assertEquals(1, s.read("conv-1").goal!!.turnsSinceActivation)

        val prompt = controller.onNaturalFinish(setOf("run_command"))
        assertNotNull(prompt)
        assertTrue(prompt!!.contains("自动续跑"))
        val goal = s.read("conv-1").goal!!
        assertEquals(1, goal.continuationTurns)
        assertEquals(2, goal.turnsSinceActivation)
    }

    @Test
    fun idleTurnsStopAfterThreeTurnsWithoutWorkTools() {
        val s = store()
        seeded(s)
        val controller = AgentGoalContinuationController(s, "conv-1", clock = { 2_000L })
        controller.onRunStart()
        // 只改计划/读目标不算「工作」
        assertNotNull(controller.onNaturalFinish(setOf("update_task_list", "get_goal")))
        assertNotNull(controller.onNaturalFinish(emptySet()))
        assertNull("连续第三个无进展回合后停手", controller.onNaturalFinish(emptySet()))
    }

    @Test
    fun workInOneTurnResetsIdleCounter() {
        val s = store()
        seeded(s)
        val controller = AgentGoalContinuationController(s, "conv-1", clock = { 2_000L })
        controller.onRunStart()
        assertNotNull(controller.onNaturalFinish(emptySet()))
        assertNotNull(controller.onNaturalFinish(emptySet()))
        // 这一回合用了推进工作的工具：空转计数清零
        assertNotNull(controller.onNaturalFinish(setOf("run_command")))
        assertNotNull(controller.onNaturalFinish(emptySet()))
    }

    @Test
    fun pausedOrCompleteGoalStopsContinuation() {
        val s = store()
        seeded(s)
        val controller = AgentGoalContinuationController(s, "conv-1", clock = { 2_000L })
        controller.onRunStart()
        s.update("conv-1") { ConversationTaskPolicy.updateGoal(it, AgentGoalStatus.PAUSED, "", null, 3_000L)!! }
        assertNull(controller.onNaturalFinish(setOf("run_command")))
        s.update("conv-1") { ConversationTaskPolicy.updateGoal(it, AgentGoalStatus.COMPLETE, "done", null, 4_000L)!! }
        assertNull(controller.onNaturalFinish(setOf("run_command")))
    }

    @Test
    fun maxContinuationsCapsTheRun() {
        val s = store()
        seeded(s, max = 2)
        val controller = AgentGoalContinuationController(s, "conv-1", clock = { 2_000L })
        controller.onRunStart()
        assertNotNull(controller.onNaturalFinish(setOf("run_command")))
        assertNotNull(controller.onNaturalFinish(setOf("run_command")))
        assertNull("达到单次运行续跑上限后停手", controller.onNaturalFinish(setOf("run_command")))
    }

    @Test
    fun blankConversationNeverContinues() {
        val controller = AgentGoalContinuationController(store(), "  ", clock = { 1_000L })
        assertNull(controller.onRunStart())
        assertNull(controller.onNaturalFinish(emptySet()))
    }
}
