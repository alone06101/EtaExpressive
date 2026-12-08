package io.github.mangi.eta.agent.tool

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/**
 * 待确认的终端动作队列。
 *
 * 背景：危险操作被 [AgentDangerousOperationPolicy] 拦下时，模型只能反复请用户确认，
 * 而有些动作（例如清理 /data/local/tmp 下的副本）用户其实愿意执行，只是不想自己切终端复制命令。
 *
 * 设计取舍（重要）：这里**只存待办**，不预授权任何东西——
 *  - 模型被拦下时把命令落进来（[enqueue]），随后仍按原流程失败返回；
 *  - 用户在设置页看到完整命令与原因，点「执行」才真正跑（由 UI 侧执行并回写结果）；
 *  - 模型永远读不到「已授权」的状态，因此不会因为队列存在而获得额外权限。
 *
 * 存储用 App 私有 SharedPreferences（JSON 数组），最多保留 [MAX_ENTRIES] 条，先进先出。
 */
internal object PendingTerminalActionStore {

    private const val PREFS = "pending_terminal_actions"
    private const val KEY = "items"
    private const val MAX_ENTRIES = 30

    data class Action(
        val id: String,
        val toolName: String,
        val command: String,
        val environment: String,
        val identity: String,
        val reason: String,
        val createdAt: Long,
        val resultText: String? = null,
    )

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun list(context: Context): List<Action> {
        val raw = runCatching { prefs(context).getString(KEY, null) }.getOrNull() ?: return emptyList()
        val array = runCatching { JSONArray(raw) }.getOrNull() ?: return emptyList()
        return buildList {
            for (index in 0 until array.length()) {
                val item = array.optJSONObject(index) ?: continue
                val command = item.optString("command")
                if (command.isBlank()) continue
                add(
                    Action(
                        id = item.optString("id").ifBlank { "pending-" + index },
                        toolName = item.optString("toolName").ifBlank { "terminal" },
                        command = command,
                        environment = item.optString("environment").ifBlank { "android" },
                        identity = item.optString("identity").ifBlank { "root" },
                        reason = item.optString("reason"),
                        createdAt = item.optLong("createdAt", 0L),
                        resultText = item.optString("resultText").ifBlank { null },
                    ),
                )
            }
        }
    }

    /** 入队；同一条命令已在队列里时不重复添加。返回是否新增。 */
    fun enqueue(
        context: Context,
        toolName: String,
        command: String,
        environment: String,
        identity: String,
        reason: String,
    ): Boolean {
        val trimmed = command.trim()
        if (trimmed.isEmpty()) return false
        val current = list(context)
        if (current.any { it.command.trim() == trimmed }) return false
        val next = (current + Action(
            id = UUID.randomUUID().toString(),
            toolName = toolName.trim().ifEmpty { "terminal" },
            command = trimmed,
            environment = environment,
            identity = identity,
            reason = reason,
            createdAt = System.currentTimeMillis(),
        )).takeLast(MAX_ENTRIES)
        return write(context, next)
    }

    fun remove(context: Context, id: String): Boolean {
        val next = list(context).filterNot { it.id == id }
        return write(context, next)
    }

    fun attachResult(context: Context, id: String, resultText: String): Boolean {
        val next = list(context).map { if (it.id == id) it.copy(resultText = resultText) else it }
        return write(context, next)
    }

    fun clear(context: Context): Boolean = write(context, emptyList())

    private fun write(context: Context, actions: List<Action>): Boolean = runCatching {
        val array = JSONArray()
        actions.forEach { action ->
            array.put(
                JSONObject()
                    .put("id", action.id)
                    .put("toolName", action.toolName)
                    .put("command", action.command)
                    .put("environment", action.environment)
                    .put("identity", action.identity)
                    .put("reason", action.reason)
                    .put("createdAt", action.createdAt)
                    .put("resultText", action.resultText ?: ""),
            )
        }
        prefs(context).edit().putString(KEY, array.toString()).apply()
        true
    }.getOrDefault(false)
}
