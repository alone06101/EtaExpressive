package io.github.mangi.eta.agent.goal

/**
 * 一次运行内的会话目标续跑：目标仍在进行中就继续，同时防止空转。
 *
 * - 每轮自然结束读一次目标最新状态：用户在运行中暂停、修改或清除目标，下一次判断立即生效；
 * - 连续 [maxIdleTurns] 个目标回合没有调用任何推进工作的工具（只回答或只改计划不算），本次运行停下；
 * - 单次运行的续跑次数受会话设置的 [ConversationTaskState.maxContinuations] 限制，开始时冻结。
 */
internal class AgentGoalContinuationController(
    private val store: ConversationTaskStore,
    private val conversationId: String,
    private val clock: () -> Long = System::currentTimeMillis,
    private val maxIdleTurns: Int = ConversationTaskPolicy.MAX_IDLE_TURNS,
) {
    private var continuations = 0
    private var idleTurns = 0
    private var runMaxContinuations = ConversationTaskState.DEFAULT_MAX_CONTINUATIONS

    /** 运行开始：冻结续跑上限，并把用户触发的这一轮记作目标回合。 */
    fun onRunStart(): AgentGoal? {
        val id = conversationId.trim()
        if (id.isEmpty()) return null
        val state = store.update(id) { current ->
            runMaxContinuations = current.maxContinuations
            ConversationTaskPolicy.noteTurn(current, clock())
        }
        return state.goal
    }

    /** 一轮自然结束（模型没有再调用工具）：返回续跑指令，或 null 表示这次运行到此为止。 */
    fun onNaturalFinish(usedTools: Set<String>): String? {
        val id = conversationId.trim()
        if (id.isEmpty()) return null
        val goal = store.read(id).goal ?: return null
        if (goal.status != AgentGoalStatus.ACTIVE) return null
        val worked = usedTools.any { it !in BOOKKEEPING_TOOLS }
        idleTurns = if (worked) 0 else idleTurns + 1
        if (idleTurns >= maxIdleTurns) return null
        if (continuations >= runMaxContinuations) return null
        continuations += 1
        val next = store.update(id) { ConversationTaskPolicy.noteContinuation(it, clock()) }
        return continuationPrompt(next.goal ?: goal)
    }

    /** 模型自然结束、目标仍在进行时追加的续跑用户消息。 */
    fun continuationPrompt(goal: AgentGoal): String = buildString {
        append("（自动续跑）本会话的目标仍在进行中（状态 active）。")
        append("请接着推进目标；全部要求核对完成后用 update_goal 标记 complete 并写核对依据，")
        append("确实需要用户提供东西时用 update_goal 标记 blocked 并写明需要用户做什么。")
    }

    companion object {
        /** 只读/只改计划、不推进实际工作的工具：续跑判断「这一回合有没有进展」时不计入。 */
        val BOOKKEEPING_TOOLS: Set<String> = setOf(
            AgentGoalToolCatalog.GET_GOAL,
            AgentGoalToolCatalog.CREATE_GOAL,
            AgentGoalToolCatalog.UPDATE_GOAL,
            "update_task_list",
        )
    }
}
