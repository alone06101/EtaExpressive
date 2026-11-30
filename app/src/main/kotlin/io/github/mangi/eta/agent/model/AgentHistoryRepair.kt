package io.github.mangi.eta.agent.model

import org.json.JSONArray
import org.json.JSONObject

/**
 * 发送前的历史自洽化：把「后面没有紧跟工具结果」的 tool_calls 声明降级成普通正文。
 *
 * 现场：同一轮 assistant 被写了两遍（同 id、同正文），第一条声明后面紧跟的仍是一条
 * assistant，上游判 `An assistant message with 'tool_calls' must be followed by tool
 * messages`，之后每次提问都是 HTTP 400，界面上表现为一直重连失败。
 *
 * 只删 tool_calls 字段，正文与其它字段原样保留；不改消息数量与顺序，所以 UI 的定位、
 * 编辑与消息 id 都不受影响。
 */
internal object AgentHistoryRepair {

    fun apply(messages: JSONArray, startExclusive: Int = 0): Int {
        val start = startExclusive.coerceIn(0, messages.length())
        var pending: MutableSet<String> = mutableSetOf()
        var owner = -1
        var cleared = 0

        fun settle() {
            if (pending.isNotEmpty() && owner in 0 until messages.length()) {
                val row = messages.optJSONObject(owner)
                if (row != null && row.has("tool_calls")) {
                    row.remove("tool_calls")
                    cleared += 1
                }
            }
            pending = mutableSetOf()
            owner = -1
        }

        for (index in start until messages.length()) {
            val row = messages.optJSONObject(index) ?: continue
            val role = row.optString("role")
            if (role != "tool" && pending.isNotEmpty()) settle()
            if (role == "assistant") {
                val ids = callIds(row)
                if (ids.isNotEmpty()) {
                    pending = LinkedHashSet(ids)
                    owner = index
                }
            } else if (role == "tool") {
                val id = row.optString("tool_call_id").ifBlank { row.optString("toolCallId") }
                if (id.isNotBlank()) {
                    pending.remove(id)
                } else {
                    // 没有 id 的结果无法对应任何声明，按整批结束处理，交给 settle 收口。
                    pending.clear()
                }
                if (pending.isEmpty()) owner = -1
            }
        }
        settle()
        return cleared
    }

    private fun callIds(row: JSONObject): List<String> {
        val raw = row.opt("tool_calls")
        var array: JSONArray? = when (raw) {
            is JSONArray -> raw
            is String -> if (raw.isBlank()) null else runCatching { JSONArray(raw) }.getOrNull()
            else -> null
        }
        if (array == null) {
            val blob = row.optString("toolCallsJson")
            array = if (blob.isBlank()) null else runCatching { JSONArray(blob) }.getOrNull()
        }
        val resolved = array ?: return emptyList()
        val ids = ArrayList<String>(resolved.length())
        for (index in 0 until resolved.length()) {
            val id = resolved.optJSONObject(index)?.optString("id").orEmpty()
            if (id.isNotBlank()) ids += id
        }
        return ids
    }
}
