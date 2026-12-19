package io.github.mangi.eta.agent.meeting

import io.github.mangi.eta.agent.model.AgentModelClient
import io.github.mangi.eta.agent.model.ModelFeatureCompletion
import io.github.mangi.eta.agent.runtime.AgentRunController
import java.util.UUID
import org.json.JSONArray
import org.json.JSONObject

/**
 * 把会议运行器接到真实模型上：speak 回调由 [speakFor] 生成。
 *
 * [configFor] 决定每位参与人用哪个 ModelConfig（参与人没填模型时由调用方回落全局默认）；
 * 返回 null 直接报错——静默用一个「别人的模型」发言比报错更糟。
 */
internal class MeetingModelSpeaker(
    private val configFor: (MeetingParticipant) -> AgentModelClient.ModelConfig?,
    private val controller: AgentRunController = AgentRunController(),
) {
    fun speakFor(participant: MeetingParticipant): (MeetingPrompt) -> String = { prompt ->
        val config = configFor(participant)
            ?: error("参与人「${participant.name}」没有可用模型")
        val messages = JSONArray()
            .put(JSONObject().put("role", "system").put("content", prompt.system))
            .put(JSONObject().put("role", "user").put("content", prompt.user))
        ModelFeatureCompletion.complete(
            config = config,
            messages = messages,
            controller = controller,
            sessionId = "meeting-${UUID.randomUUID()}",
            timeoutMs = 60_000,
            outputLimit = 1024,
        ).trim()
    }
}
