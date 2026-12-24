package io.github.mangi.eta.agent.goal

import java.util.UUID
import org.json.JSONObject

/**
 * 执行会话目标工具（get_goal / create_goal / update_goal）。所有读写都经过 [ConversationTaskStore]，
 * 状态冲突以错误码返回给模型，不抛给 Agent loop。
 */
internal class AgentGoalToolExecutor(
    private val store: ConversationTaskStore,
    private val conversationId: String,
    private val clock: () -> Long = System::currentTimeMillis,
    private val newGoalId: () -> String = { UUID.randomUUID().toString() },
) {
    fun handles(name: String): Boolean = name in AgentGoalToolCatalog.names

    fun execute(name: String, args: JSONObject): String {
        if (!handles(name)) return failure("TOOL_NOT_AVAILABLE", "Tool $name is not available in this conversation")
        val id = conversationId.trim()
        if (id.isEmpty()) return failure("SESSION_UNAVAILABLE", "No conversation is bound to this run")
        return when (name) {
            AgentGoalToolCatalog.GET_GOAL -> getGoal(id)
            AgentGoalToolCatalog.CREATE_GOAL -> createGoal(id, args)
            else -> updateGoal(id, args)
        }
    }

    private fun getGoal(conversationId: String): String {
        val goal = store.read(conversationId).goal
        return JSONObject()
            .put("ok", true)
            .put("goal", goal?.let(::goalJson) ?: JSONObject.NULL)
            .toString()
    }

    private fun createGoal(conversationId: String, args: JSONObject): String {
        val objective = args.optString("objective").trim()
        if (objective.isEmpty()) return failure("INVALID_ARGUMENTS", "objective must not be empty")
        if (objective.length > ConversationTaskPolicy.MAX_OBJECTIVE_CHARS) {
            return failure("INVALID_ARGUMENTS", "objective exceeds ${ConversationTaskPolicy.MAX_OBJECTIVE_CHARS} characters")
        }
        val now = clock()
        var conflict: AgentGoal? = null
        val next = store.update(conversationId) { current ->
            val created = ConversationTaskPolicy.createGoal(current, objective, newGoalId(), now)
            if (created == null) {
                conflict = current.goal
                current
            } else {
                // 当前这一轮就是新目标的第一个目标回合。
                ConversationTaskPolicy.noteTurn(created, now)
            }
        }
        conflict?.let { existing ->
            return failure(
                "GOAL_EXISTS",
                "This conversation already has an unfinished goal (${existing.status.wireValue}); " +
                    "use update_goal or ask the user instead of creating another.",
            )
        }
        val goal = next.goal ?: return failure("INVALID_ARGUMENTS", "goal was not created")
        return JSONObject()
            .put("ok", true)
            .put("goal", goalJson(goal))
            .put("message", "Goal created and active. After each answer the system will prompt you to keep working on it; mark it complete with update_goal once verified.")
            .toString()
    }

    private fun updateGoal(conversationId: String, args: JSONObject): String {
        val target = when (args.optString("status").trim()) {
            AgentGoalStatus.COMPLETE.wireValue -> AgentGoalStatus.COMPLETE
            AgentGoalStatus.BLOCKED.wireValue -> AgentGoalStatus.BLOCKED
            AgentGoalStatus.PAUSED.wireValue -> AgentGoalStatus.PAUSED
            else -> null
        } ?: return failure("INVALID_ARGUMENTS", "status must be complete, blocked or paused")
        val summary = args.optString("summary").trim().take(ConversationTaskPolicy.MAX_NOTE_CHARS)
        if (target == AgentGoalStatus.COMPLETE && summary.isEmpty()) {
            return failure("INVALID_ARGUMENTS", "summary is required when marking complete: write the verification evidence")
        }
        if (target == AgentGoalStatus.BLOCKED && summary.isEmpty()) {
            return failure("INVALID_ARGUMENTS", "summary is required when marking blocked: write what the user must do")
        }
        val now = clock()
        var rejection: String? = null
        val next = store.update(conversationId) { current ->
            val goal = current.goal
            val error = when {
                goal == null -> failure("NO_GOAL", "This conversation has no goal")
                goal.status == AgentGoalStatus.COMPLETE ->
                    failure("GOAL_ALREADY_COMPLETE", "The goal is already complete; its status cannot be changed")
                target == AgentGoalStatus.BLOCKED && goal.status != AgentGoalStatus.ACTIVE ->
                    failure("GOAL_NOT_ACTIVE", "Only an active goal can be marked blocked")
                target == AgentGoalStatus.BLOCKED && goal.turnsSinceActivation < BLOCKED_MIN_TURNS ->
                    failure(
                        "BLOCKED_TOO_EARLY",
                        "The same obstacle must survive $BLOCKED_MIN_TURNS goal turns before marking blocked " +
                            "(currently turn ${goal.turnsSinceActivation}); try another approach first, and tell " +
                            "the user what you need if it truly cannot progress.",
                    )
                else -> null
            }
            if (error != null || goal == null) {
                rejection = error
                current
            } else {
                current.copy(
                    goal = goal.copy(
                        status = target,
                        statusNote = if (target == AgentGoalStatus.PAUSED) goal.statusNote else summary,
                        updatedAtMs = now,
                    ),
                )
            }
        }
        rejection?.let { return it }
        val goal = next.goal ?: return failure("NO_GOAL", "This conversation has no goal")
        val message = when (target) {
            AgentGoalStatus.COMPLETE -> "Goal marked complete; briefly report the result and the verification evidence to the user."
            AgentGoalStatus.BLOCKED -> "Goal marked blocked; tell the user what they need to do next."
            else -> "Goal paused; it will not continue automatically."
        }
        return JSONObject()
            .put("ok", true)
            .put("goal", goalJson(goal))
            .put("message", message)
            .toString()
    }

    private fun goalJson(goal: AgentGoal): JSONObject = JSONObject()
        .put("id", goal.id)
        .put("objective", goal.objective)
        .put("status", goal.status.wireValue)
        .put("revision", goal.revision)
        .put("continuation_turns", goal.continuationTurns)
        .put("turns_since_activation", goal.turnsSinceActivation)
        .put("status_note", goal.statusNote)
        .put("created_at_ms", goal.createdAtMs)
        .put("updated_at_ms", goal.updatedAtMs)

    private fun failure(code: String, message: String): String =
        JSONObject().put("ok", false).put("code", code).put("message", message).toString()

    companion object {
        /** 用户触发的一轮加两次自动续跑：同一阻碍至少连续三轮才允许标记受阻。 */
        const val BLOCKED_MIN_TURNS = 3
    }
}
