package io.github.mangi.eta.agent.runtime

import android.content.SharedPreferences
import io.github.mangi.eta.agent.model.AgentModelClient
import io.github.mangi.eta.agent.model.AgentToolProfile
import io.github.mangi.eta.config.Prefs
import io.github.mangi.eta.data.model.ReasoningEffort
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import org.json.JSONObject

/** Runtime 自己裁决可选能力，不能把入口进程提交的布尔值当作授权。 */
internal object AgentRuntimePolicy {
    private val COMPRESSION_EFFORT_PROBE = listOf(
        ReasoningEffort.MINIMAL,
        ReasoningEffort.LOW,
        ReasoningEffort.MEDIUM,
        ReasoningEffort.HIGH,
        ReasoningEffort.XHIGH,
        ReasoningEffort.MAX,
    )

    data class Permissions(
        val terminalTools: Boolean,
        val browserTools: Boolean,
        val screenTools: Boolean = true,
        val deviceTools: Boolean = false,
        val personalTools: Boolean = false,
        val virtualDisplay: Boolean = Prefs.Keys.BOOLEAN_DEFAULTS.getValue(Prefs.Keys.AGENT_VIRTUAL_DISPLAY_ENABLED),
    )

    fun permissions(preferences: SharedPreferences?): Permissions =
        Permissions(
            terminalTools = preferences.allowed(Prefs.Keys.AGENT_TERMINAL_TOOLS),
            browserTools = preferences.allowed(Prefs.Keys.AGENT_BROWSER_TOOLS),
            screenTools = preferences.allowed(Prefs.Keys.AGENT_SCREEN_TOOLS),
            deviceTools = preferences.allowed(Prefs.Keys.AGENT_DEVICE_TOOLS),
            personalTools = preferences.allowed(Prefs.Keys.AGENT_PERSONAL_TOOLS),
            virtualDisplay = preferences.allowed(Prefs.Keys.AGENT_VIRTUAL_DISPLAY_ENABLED),
        )

    fun withoutOptionalThinking(config: AgentModelClient.ModelConfig): AgentModelClient.ModelConfig {
        if (config.reasoningCapabilities?.mandatory == true) return config
        return constrain(
            config.copy(reasoningEffort = ReasoningEffort.OFF, thinkingEnabled = false),
            Permissions(
                terminalTools = true,
                browserTools = true,
                screenTools = true,
                deviceTools = true,
                personalTools = true,
            ),
            forceThinkingOff = true,
        )
    }

    /**
     * 压缩思考探测顺序：能关先关；否则从 minimal 一档档往上，不沿用对话里的 high/max。
     */
    fun compressionEffortLadder(config: AgentModelClient.ModelConfig): List<ReasoningEffort> {
        val capabilities = config.reasoningCapabilities
        val steps = ArrayList<ReasoningEffort>()
        if (capabilities == null || (capabilities.canDisable && !capabilities.mandatory)) {
            steps += ReasoningEffort.OFF
        }
        steps += COMPRESSION_EFFORT_PROBE
        if (steps.isEmpty()) {
            steps += if (capabilities?.mandatory == true) ReasoningEffort.DEFAULT else ReasoningEffort.OFF
        }
        return steps.distinct()
    }

    fun forCompression(
        config: AgentModelClient.ModelConfig,
        effort: ReasoningEffort = compressionEffortLadder(config).first(),
    ): AgentModelClient.ModelConfig {
        val disabled = constrain(
            config.copy(reasoningEffort = effort, thinkingEnabled = effort.enablesReasoning),
            Permissions(
                terminalTools = true,
                browserTools = true,
                screenTools = true,
                deviceTools = true,
                personalTools = true,
            ),
        )
        return disabled.copy(reasoningEffort = effort, thinkingEnabled = effort.enablesReasoning)
    }

    /**
     * @param forceThinkingOff 探针类调用（压缩前探测）用：无论对话里选了什么档位都强制关闭。
     *   常规路径不要传，交给 [Permissions.thinking] 与对话自身的选择共同决定。
     */
    fun constrain(
        config: AgentModelClient.ModelConfig,
        permissions: Permissions,
        forceThinkingOff: Boolean = false,
        toolProfile: AgentToolProfile? = null,
    ): AgentModelClient.ModelConfig {
        // 工具档只做收窄：用户关掉的工具不会被任何档位打开。
        val profile = toolProfile ?: Prefs.toolProfile(config.providerId, config.model)
        val narrowing = profile.narrowing
        if (!forceThinkingOff) {
            // 工具档是否命中「服务商 + 模型」这条 key，只有日志能看出来：
            // 真机现场出现过「切到纯聊天仍能执行命令」，就是 key 对不上（读回 ALL）。
            io.github.mangi.eta.core.AndroidAgentLogger.warn(
                "tool profile applied: profile=" + profile.name +
                    " provider=" + config.providerId +
                    " model=" + config.model +
                    " terminal=" + (config.terminalTools && permissions.terminalTools && narrowing.terminalTools),
            )
        }
        val requestedEffort = config.effectiveReasoningEffort
        // 全局「启用思考」关闭时，只对没有显式档位的对话生效。
        //
        // 旧行为是「全局关 → 一律 OFF」，结果是在设置里关掉默认思考后，
        // 对话里手动选 high/xhigh 也点不动，看起来像开关坏了（上游 issue 现场）。
        // 现在：对话显式选择的档位优先，全局开关只决定 DEFAULT 的落地值。
        // DEFAULT 表示「跟随模型」：上游 Permissions 已无 thinking 字段，这里只保留
        // 探针类调用（forceThinkingOff）的强制关闭，不再把 DEFAULT 压成 OFF。
        val effectiveEffort = when {
            forceThinkingOff -> ReasoningEffort.OFF
            // 模型的思考开关是关的，且对话没有显式选档（DEFAULT=跟随模型）时落到 OFF；
            // 显式 high/xhigh 仍然生效，避免「设置里关掉默认思考后对话里点不动」。
            !config.thinkingEnabled && requestedEffort == ReasoningEffort.DEFAULT -> ReasoningEffort.OFF
            else -> requestedEffort
        }
        val thinkingEnabled = effectiveEffort.enablesReasoning
        val constrained = config.copy(
            terminalTools = config.terminalTools && permissions.terminalTools && narrowing.terminalTools,
            browserTools = config.browserTools && permissions.browserTools && narrowing.browserTools,
            screenTools = config.screenTools && permissions.screenTools && narrowing.screenTools,
            deviceTools = config.deviceTools && permissions.deviceTools && narrowing.deviceTools,
            personalTools = config.personalTools && permissions.personalTools && narrowing.personalTools,
            thinkingEnabled = thinkingEnabled,
            reasoningEffort = effectiveEffort,
        )
        if (thinkingEnabled) return constrained
        return constrained.copy(
            extraBodyJson = stripThinkingOverrides(constrained.extraBodyJson),
            customBody = constrained.customBody.mapNotNull { body ->
                if (body.key.isThinkingKey()) return@mapNotNull null
                body.copy(value = body.value.stripThinkingOverrides())
            },
        )
    }

    private fun SharedPreferences?.allowed(key: String): Boolean {
        if (this == null) return false
        val default = Prefs.Keys.BOOLEAN_DEFAULTS[key] ?: false
        return runCatching { getBoolean(key, default) }.getOrDefault(false)
    }

    private fun stripThinkingOverrides(raw: String): String {
        if (raw.isBlank()) return raw
        return runCatching {
            JSONObject(raw).also { it.stripThinkingOverrides() }.toString()
        }.getOrDefault(raw)
    }

    private fun JSONObject.stripThinkingOverrides() {
        val keys = keys().asSequence().toList()
        keys.forEach { key ->
            if (key.isThinkingKey()) {
                remove(key)
                return@forEach
            }
            when (val child = opt(key)) {
                is JSONObject -> child.stripThinkingOverrides()
                is org.json.JSONArray -> {
                    for (index in 0 until child.length()) {
                        (child.opt(index) as? JSONObject)?.stripThinkingOverrides()
                    }
                }
            }
        }
    }

    private fun JsonElement.stripThinkingOverrides(): JsonElement =
        when (this) {
            is JsonObject -> JsonObject(
                entries
                    .filterNot { (key, _) -> key.isThinkingKey() }
                    .associate { (key, value) -> key to value.stripThinkingOverrides() }
            )
            is JsonArray -> JsonArray(map { it.stripThinkingOverrides() })
            else -> this
        }

    private fun String.isThinkingKey(): Boolean =
        lowercase().replace('-', '_') in THINKING_OVERRIDE_KEYS

    private val THINKING_OVERRIDE_KEYS = setOf(
        "thinking",
        "thinking_budget",
        "reasoning",
        "reasoning_effort",
        "reasoning_budget",
        "reasoning_max_tokens",
        "enable_thinking",
    )
}
