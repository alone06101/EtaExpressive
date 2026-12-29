package io.github.mangi.eta.agent.model

import io.github.mangi.eta.config.Prefs
import org.json.JSONArray
import org.json.JSONObject

/** 备用模型链的一项：某个 provider 下的某个 model。 */
internal data class FallbackTarget(
    val providerId: String,
    val modelId: String,
)

/**
 * 对话模型备用链：主模型抛 `PermanentReason.QUOTA`（余额/配额用尽）或 `NOT_FOUND`（模型下线）时，
 * 按配置顺序换下一家再试一次。
 *
 * 链以 JSON 存 `Prefs.Keys.MODEL_FALLBACK_CHAIN`：`[{"provider":"…","model":"…"}]`。
 * 失败过的目标进 5 分钟冷却，避免每条消息都先撞一次不可用的那一项。
 * 只负责「选下一个 + 冷却」，真正的重试由 `AgentModelClient` 调 [eligible] / [markFailed] 完成。
 */
internal object AgentModelFallback {
    const val COOLDOWN_MS = 5 * 60 * 1000L

    private val cooldownUntil = mutableMapOf<String, Long>()

    fun parse(raw: String): List<FallbackTarget> {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return emptyList()
        val array = runCatching { JSONArray(trimmed) }.getOrNull() ?: return emptyList()
        val targets = mutableListOf<FallbackTarget>()
        for (i in 0 until array.length()) {
            val obj = array.optJSONObject(i) ?: continue
            val provider = obj.optString("provider").trim()
            val model = obj.optString("model").trim()
            if (provider.isNotEmpty() && model.isNotEmpty()) {
                targets += FallbackTarget(provider, model)
            }
        }
        return targets
    }

    fun encode(targets: List<FallbackTarget>): String {
        val array = JSONArray()
        targets.forEach { t ->
            array.put(JSONObject().put("provider", t.providerId).put("model", t.modelId))
        }
        return array.toString()
    }

    fun chain(): List<FallbackTarget> =
        parse(Prefs.getString(Prefs.Keys.MODEL_FALLBACK_CHAIN, ""))

    fun saveChain(targets: List<FallbackTarget>): Boolean = runCatching {
        Prefs.localAgentPreferences()
            ?.edit()
            ?.putString(Prefs.Keys.MODEL_FALLBACK_CHAIN, encode(targets))
            ?.commit() == true
    }.getOrDefault(false)

    /** 当前可尝试的备用目标（跳过还在冷却里的）。 */
    fun eligible(chain: List<FallbackTarget>, now: Long = System.currentTimeMillis()): List<FallbackTarget> =
        chain.filter { target -> (cooldownUntil[key(target)] ?: 0L) <= now }

    fun markFailed(target: FallbackTarget, now: Long = System.currentTimeMillis()) {
        cooldownUntil[key(target)] = now + COOLDOWN_MS
    }

    fun markSucceeded(target: FallbackTarget) {
        cooldownUntil.remove(key(target))
    }

    internal fun resetCooldownsForTests() {
        cooldownUntil.clear()
    }

    private fun key(target: FallbackTarget): String = "${target.providerId}/${target.modelId}"
}
