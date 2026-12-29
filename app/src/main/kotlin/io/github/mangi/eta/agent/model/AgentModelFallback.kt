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
    private val lastSwitchAt = mutableMapOf<String, Long>()
    private val cooldownReasons = mutableMapOf<String, AgentModelFailure.PermanentReason>()
    private var cooldownsLoaded = false

    /** 同一服务商两次备用切换的最小间隔：防一条链里同一家多个模型连续抖动。 */
    const val SWITCH_INTERVAL_MS = 60 * 1000L

    /** 该服务商是否已过切换节流窗口。 */
    fun canSwitch(providerId: String, now: Long = System.currentTimeMillis()): Boolean {
        val last = lastSwitchAt[providerId] ?: 0L
        return last <= 0L || now - last >= SWITCH_INTERVAL_MS
    }

    /** 记一次成功的备用切换，进入 60 秒节流窗口。 */
    fun markSwitch(providerId: String, now: Long = System.currentTimeMillis()) {
        lastSwitchAt[providerId] = now
    }

    /** 该服务商距节流窗口结束还剩多少毫秒；窗口已过返回 0。 */
    fun switchThrottleRemaining(providerId: String, now: Long = System.currentTimeMillis()): Long {
        val last = lastSwitchAt[providerId] ?: 0L
        if (last <= 0L) return 0L
        return (last + SWITCH_INTERVAL_MS - now).coerceAtLeast(0L)
    }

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
    fun eligible(chain: List<FallbackTarget>, now: Long = System.currentTimeMillis()): List<FallbackTarget> {
        ensureCooldownsLoaded()
        return chain.filter { target -> (cooldownUntil[key(target)] ?: 0L) <= now }
    }

    /** 冷启动时把上次进程落盘的冷却表读回来；只做一次。 */
    private fun ensureCooldownsLoaded() {
        if (cooldownsLoaded) return
        cooldownsLoaded = true
        val raw = runCatching {
            Prefs.localAgentPreferences()?.getString(Prefs.Keys.MODEL_FALLBACK_COOLDOWNS, null)
        }.getOrNull() ?: return
        AgentModelFallbackCooldownStore.parse(raw).forEach { (key, record) ->
            cooldownUntil[key] = record.until
            record.reason.takeIf { it.isNotBlank() }?.let { name ->
                runCatching { AgentModelFailure.PermanentReason.valueOf(name) }.getOrNull()
                    ?.let { cooldownReasons[key] = it }
            }
        }
    }

    /** 冷却表写回 prefs，进程被杀后仍保留（5 分钟窗口内不再撞主模型）。 */
    private fun persistCooldowns() {
        runCatching {
            val entries = cooldownUntil.mapValues { (key, until) ->
                FallbackCooldownRecord(until = until, reason = cooldownReasons[key]?.name ?: "")
            }
            Prefs.localAgentPreferences()
                ?.edit()
                ?.putString(
                    Prefs.Keys.MODEL_FALLBACK_COOLDOWNS,
                    AgentModelFallbackCooldownStore.encode(entries),
                )
                ?.commit()
        }
    }

    fun markFailed(
        target: FallbackTarget,
        now: Long = System.currentTimeMillis(),
        reason: AgentModelFailure.PermanentReason? = null,
    ) {
        ensureCooldownsLoaded()
        cooldownUntil[key(target)] = now + COOLDOWN_MS
        if (reason != null) cooldownReasons[key(target)] = reason else cooldownReasons.remove(key(target))
        persistCooldowns()
    }

    fun markSucceeded(target: FallbackTarget) {
        ensureCooldownsLoaded()
        cooldownUntil.remove(key(target))
        cooldownReasons.remove(key(target))
        persistCooldowns()
    }

    /** 冷却中且记过原因时返回原因（主模型预切只用它）；无冷却或无原因返回 null。 */
    fun coolingReason(
        target: FallbackTarget,
        now: Long = System.currentTimeMillis(),
    ): AgentModelFailure.PermanentReason? {
        ensureCooldownsLoaded()
        val until = cooldownUntil[key(target)] ?: return null
        if (until <= now) return null
        return cooldownReasons[key(target)]
    }

    internal fun resetCooldownsForTests() {
        cooldownUntil.clear()
        cooldownReasons.clear()
        lastSwitchAt.clear()
        cooldownsLoaded = true
        persistCooldowns()
    }

    fun key(providerId: String, modelId: String): String = "$providerId|$modelId"

    fun key(target: FallbackTarget): String = key(target.providerId, target.modelId)

    /** 目标还剩多少毫秒冷却；不在冷却里返回 0。 */
    fun cooldownRemaining(target: FallbackTarget, now: Long = System.currentTimeMillis()): Long {
        ensureCooldownsLoaded()
        val until = cooldownUntil[key(target)] ?: 0L
        return (until - now).coerceAtLeast(0L)
    }

    /** 清掉全部冷却，下一次请求立即重新按顺位尝试。 */
    fun resetAllCooldowns() {
        ensureCooldownsLoaded()
        cooldownUntil.clear()
        cooldownReasons.clear()
        persistCooldowns()
    }

    /** 清掉最近一次切换记录（设置页「清除最近一次切换记录」）。 */
    fun clearLastUse() {
        runCatching {
            Prefs.localAgentPreferences()
                ?.edit()
                ?.remove(Prefs.Keys.MODEL_FALLBACK_LAST_USED)
                ?.commit()
        }
    }

    /** 从整条异常链里找出可切换的永久原因：QUOTA / NOT_FOUND 才切。 */
    fun switchReason(error: Throwable): AgentModelFailure.PermanentReason? {
        var cursor: Throwable? = error
        var depth = 0
        while (cursor != null && depth++ < 16) {
            val reason = (cursor as? AgentModelFailure)?.permanentReason
            if (reason == AgentModelFailure.PermanentReason.QUOTA ||
                reason == AgentModelFailure.PermanentReason.NOT_FOUND
            ) {
                return reason
            }
            cursor = cursor.cause
        }
        return null
    }

    /**
     * 用备用目标的 provider/model 重建配置，但沿用主模型的人格提示词与工具开关。
     * 解析失败（provider 被删/禁用、模型被禁用、Keystore 解密失败）返回 null，跳过该项。
     */
    fun resolveConfig(
        target: FallbackTarget,
        primary: AgentModelClient.ModelConfig,
    ): AgentModelClient.ModelConfig? = runCatching {
        kotlinx.coroutines.runBlocking {
            io.github.mangi.eta.data.repository.RuntimeConfigRepository
                .configForProviderAndModel(target.providerId, target.modelId)
        }
    }.getOrNull()?.copy(
        systemPrompt = primary.systemPrompt,
        assistantId = primary.assistantId,
        terminalTools = primary.terminalTools,
        browserTools = primary.browserTools,
        screenTools = primary.screenTools,
        deviceTools = primary.deviceTools,
        personalTools = primary.personalTools,
    )


    fun recordUse(from: String, to: String, reason: String, now: Long = System.currentTimeMillis()) {
        val entry = FallbackLastUse(ts = now, from = from, to = to, reason = reason)
        runCatching {
            Prefs.localAgentPreferences()
                ?.edit()
                ?.putString(Prefs.Keys.MODEL_FALLBACK_LAST_USED, AgentModelFallbackLastUseStore.encode(entry))
                ?.commit()
        }
    }

    fun lastUse(): FallbackLastUse? =
        AgentModelFallbackLastUseStore.parse(Prefs.getString(Prefs.Keys.MODEL_FALLBACK_LAST_USED, ""))
}

/** 最近一次切换记录：用于设置页的「最近一次切换」与日志/诊断。 */
internal data class FallbackLastUse(
    val ts: Long,
    val from: String,
    val to: String,
    val reason: String,
)

internal object AgentModelFallbackLastUseStore {
    fun parse(raw: String): FallbackLastUse? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return null
        val obj = runCatching { JSONObject(trimmed) }.getOrNull() ?: return null
        val from = obj.optString("from").trim()
        val to = obj.optString("to").trim()
        if (from.isEmpty() || to.isEmpty()) return null
        return FallbackLastUse(
            ts = obj.optLong("ts", 0L),
            from = from,
            to = to,
            reason = obj.optString("reason").trim(),
        )
    }

    fun encode(entry: FallbackLastUse): String = JSONObject()
        .put("ts", entry.ts)
        .put("from", entry.from)
        .put("to", entry.to)
        .put("reason", entry.reason)
        .toString()
}

/** 落盘的一条冷却记录（reason 可能为空串）。 */
internal data class FallbackCooldownRecord(
    val until: Long,
    val reason: String = "",
)

internal object AgentModelFallbackCooldownStore {
    fun parse(raw: String): Map<String, FallbackCooldownRecord> {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return emptyMap()
        val obj = runCatching { JSONObject(trimmed) }.getOrNull() ?: return emptyMap()
        val out = linkedMapOf<String, FallbackCooldownRecord>()
        for (key in obj.keys()) {
            val entry = obj.optJSONObject(key) ?: continue
            val until = entry.optLong("until", 0L)
            if (until <= 0L) continue
            out[key] = FallbackCooldownRecord(
                until = until,
                reason = entry.optString("reason").trim(),
            )
        }
        return out
    }

    fun encode(entries: Map<String, FallbackCooldownRecord>): String {
        val obj = JSONObject()
        entries.forEach { (key, record) ->
            obj.put(key, JSONObject().put("until", record.until).put("reason", record.reason))
        }
        return obj.toString()
    }
}
