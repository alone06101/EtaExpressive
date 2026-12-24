package io.github.mangi.eta.agent.goal

import io.github.mangi.eta.agent.model.AgentToolSchema
import org.json.JSONArray
import org.json.JSONObject

/** 会话目标工具（get_goal / create_goal / update_goal）。只作用于当前会话，模型不能指定其他会话。 */
internal object AgentGoalToolCatalog {
    const val GET_GOAL = "get_goal"
    const val CREATE_GOAL = "create_goal"
    const val UPDATE_GOAL = "update_goal"

    val names: Set<String> = setOf(GET_GOAL, CREATE_GOAL, UPDATE_GOAL)

    fun appendTo(tools: JSONArray) {
        tools.put(getGoalSchema())
        tools.put(createGoalSchema())
        tools.put(updateGoalSchema())
    }

    private fun getGoalSchema(): JSONObject = AgentToolSchema.function(
        name = GET_GOAL,
        description = "Read the current conversation's goal: its full objective and status " +
            "(active = in progress, paused = paused by the user, blocked = needs the user, " +
            "complete = done). Returns goal=null when this conversation has no goal.",
        parameters = JSONObject().put("type", "object").put("properties", JSONObject()),
    )

    private fun createGoalSchema(): JSONObject = AgentToolSchema.function(
        name = CREATE_GOAL,
        description = "Create a persistent goal for this conversation only when the user explicitly asks to " +
            "set something as an ongoing goal. Fails when an unfinished goal already exists; then use " +
            "update_goal or ask the user. Once created the goal is active: after each of your answers the " +
            "system will automatically prompt you to keep working on it until you mark it complete with update_goal.",
        parameters = JSONObject()
            .put("type", "object")
            .put(
                "properties",
                JSONObject().put(
                    "objective",
                    JSONObject()
                        .put("type", "string")
                        .put("maxLength", ConversationTaskPolicy.MAX_OBJECTIVE_CHARS)
                        .put("description", "The full goal and acceptance criteria, keeping the user's own wording where possible."),
                ),
            )
            .put("required", JSONArray().put("objective")),
    )

    private fun updateGoalSchema(): JSONObject = AgentToolSchema.function(
        name = UPDATE_GOAL,
        description = "Update this conversation's goal status. complete: only after checking each requirement " +
            "in the goal has direct evidence of being met; put the evidence in summary. blocked: only when the " +
            "same obstacle has survived three goal turns in a row and the user must provide something; put what " +
            "you need from the user in summary. paused: only when the user explicitly asks to pause. " +
            "Do not change status just because the task is hard, slow or near a limit.",
        parameters = JSONObject()
            .put("type", "object")
            .put(
                "properties",
                JSONObject()
                    .put(
                        "status",
                        JSONObject()
                            .put("type", "string")
                            .put("enum", JSONArray().put("complete").put("blocked").put("paused")),
                    )
                    .put(
                        "summary",
                        JSONObject()
                            .put("type", "string")
                            .put("maxLength", ConversationTaskPolicy.MAX_NOTE_CHARS)
                            .put("description", "Required for complete/blocked: verification evidence, or what the user must do."),
                    ),
            )
            .put("required", JSONArray().put("status")),
    )
}
