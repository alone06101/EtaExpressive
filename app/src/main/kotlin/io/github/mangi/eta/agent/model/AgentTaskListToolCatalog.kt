package io.github.mangi.eta.agent.model

import org.json.JSONArray
import org.json.JSONObject

/**
 * update_task_list：把多步任务拆成清单上报，前端在输入框上方显示实时进度。
 *
 * 只影响界面状态，不触达设备，因此归基础组、无需 Root 或无障碍。
 */
internal object AgentTaskListToolCatalog {
    const val NAME = "update_task_list"

    fun appendTo(tools: JSONArray) {
        tools.put(
            AgentToolSchema.function(
                name = NAME,
                description = "Publish the current multi-step task list so the user can see live progress. " +
                    "Call it when starting a task, and again whenever a step starts or finishes. " +
                    "Each item needs a short title and status: pending, running or done. " +
                    "Send the whole list every time (it replaces the previous one), and mark every item done when finished.",
                parameters = JSONObject()
                    .put("type", "object")
                    .put(
                        "properties",
                        JSONObject().put(
                            "items",
                            JSONObject()
                                .put("type", "array")
                                .put("minItems", 1)
                                .put("maxItems", 20)
                                .put(
                                    "items",
                                    JSONObject()
                                        .put("type", "object")
                                        .put(
                                            "properties",
                                            JSONObject()
                                                .put(
                                                    "title",
                                                    JSONObject().put("type", "string").put("maxLength", 80)
                                                        .put("description", "Short step title."),
                                                )
                                                .put(
                                                    "status",
                                                    JSONObject().put("type", "string")
                                                        .put("enum", JSONArray(listOf("pending", "running", "done")))
                                                        .put("description", "Step status."),
                                                ),
                                        )
                                        .put("required", JSONArray(listOf("title", "status"))),
                                ),
                        ),
                    )
                    .put("required", JSONArray(listOf("items"))),
            ),
        )
    }
}
