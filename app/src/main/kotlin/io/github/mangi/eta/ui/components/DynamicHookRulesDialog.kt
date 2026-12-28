package io.github.mangi.eta.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text as M3Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import io.github.mangi.eta.EtaApp
import io.github.mangi.eta.config.Prefs
import io.github.mangi.eta.hook.dynamic.DynamicHookAction
import io.github.mangi.eta.hook.dynamic.DynamicHookRule
import io.github.mangi.eta.hook.dynamic.DynamicHookRuleParser
import io.github.mangi.eta.ui.adaptive.EtaDimens
import org.json.JSONArray
import org.json.JSONObject

/**
 * 动态 hook 规则管理弹窗：顶部一行汇总（条数/同步状态/快照数），
 * 每条规则可「启用/禁用」或「删除」，底部可「回滚上一版」。
 *
 * 读写都走 `Prefs.Keys.DYNAMIC_HOOK_RULES` + `DYNAMIC_HOOK_RULES_HISTORY`，改完立刻
 * `Prefs.reconcileAgentPreferences` 推 RemotePreferences（目标进程热重载）。
 */
@Composable
internal fun DynamicHookRulesDialog(onDismiss: () -> Unit) {
    var refresh by remember { mutableStateOf(0) }
    var status by remember { mutableStateOf<String?>(null) }

    val prefs = Prefs.localAgentPreferences()
    val raw = remember(refresh) { prefs?.getString(Prefs.Keys.DYNAMIC_HOOK_RULES, null).orEmpty() }
    val remoteRaw = remember(refresh) {
        Prefs.remotePreferencesForUi(EtaApp.serviceInstance)?.getString(Prefs.Keys.DYNAMIC_HOOK_RULES, null)
    }
    val rules = remember(refresh) { DynamicHookRuleParser.parse(raw) }
    val history = remember(refresh) { historyOf(prefs?.getString(Prefs.Keys.DYNAMIC_HOOK_RULES_HISTORY, null)) }
    val inSync = raw.isNotBlank() && remoteRaw == raw

    fun commit(newRaw: String, message: String) {
        val p = prefs ?: return
        val ok = runCatching {
            p.edit().putString(Prefs.Keys.DYNAMIC_HOOK_RULES, newRaw).commit()
        }.getOrDefault(false)
        if (ok) runCatching { Prefs.reconcileAgentPreferences(EtaApp.serviceInstance) }
        status = if (ok) message else "写入失败"
        refresh += 1
    }

    fun writeRules(list: List<DynamicHookRule>, message: String) {
        val array = JSONArray()
        list.forEach { array.put(ruleToJson(it)) }
        pushHistory(prefs, raw)
        commit(JSONObject().put("rules", array).toString(), message)
    }

    fun removeAt(index: Int) = writeRules(rules.filterIndexed { i, _ -> i != index }, "已删除规则")

    fun toggleAt(index: Int) {
        val updated = rules.mapIndexed { i, rule -> if (i == index) rule.copy(enabled = !rule.enabled) else rule }
        val target = updated.getOrNull(index)
        writeRules(updated, if (target?.enabled == true) "已启用" else "已禁用")
    }

    fun restore() {
        val p = prefs ?: return
        val historyArray = historyOf(p.getString(Prefs.Keys.DYNAMIC_HOOK_RULES_HISTORY, null))
        if (historyArray.length() == 0) {
            status = "没有可回滚的快照"
            return
        }
        val last = historyArray.optJSONObject(historyArray.length() - 1)?.optString("rules").orEmpty()
        if (last.isBlank()) {
            status = "快照为空"
            return
        }
        val remaining = JSONArray()
        for (i in 0 until historyArray.length() - 1) remaining.put(historyArray.opt(i))
        p.edit()
            .putString(Prefs.Keys.DYNAMIC_HOOK_RULES, last)
            .putString(Prefs.Keys.DYNAMIC_HOOK_RULES_HISTORY, remaining.toString())
            .commit()
        runCatching { Prefs.reconcileAgentPreferences(EtaApp.serviceInstance) }
        status = "已回滚上一版"
        refresh += 1
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { M3Text(text = "动态 hook 规则") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(vertical = EtaDimens.SpaceSm),
            ) {
                M3Text(
                    text = "共 ${rules.size} 条 · " + (if (inSync) "已同步" else "未同步") +
                        " · 快照 ${history.length()}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                status?.let { line ->
                    M3Text(
                        text = line,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (rules.isEmpty()) {
                    M3Text(
                        text = "还没有动态规则。可在对话里让 AI 调 lsp_hook rules_set 写入。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                rules.forEachIndexed { index, rule ->
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = EtaDimens.SpaceSm),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            M3Text(
                                text = "${rule.pkg} · ${rule.className}.${rule.method}",
                                style = MaterialTheme.typography.bodyMedium,
                                maxLines = 2,
                            )
                            val value = rule.value?.let { " · $it" }.orEmpty()
                            val condition = rule.condition?.let { c ->
                                val parts = listOfNotNull(
                                    c.equals?.let { "=${it}" },
                                    c.notEquals?.let { "≠$it" },
                                    c.matches?.let { "≈/$it/" },
                                )
                                " · 当 arg${c.argIndex}" + parts.joinToString(",")
                            }.orEmpty()
                            val process = rule.process?.let { " · 仅进程 $it" }.orEmpty()
                            val state = if (rule.enabled) "" else " · 已禁用"
                            M3Text(
                                text = actionLabel(rule.action) + value + condition + process + state,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 3,
                            )
                        }
                        TextButton(onClick = { toggleAt(index) }) {
                            M3Text(
                                text = if (rule.enabled) "禁用" else "启用",
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                        TextButton(onClick = { removeAt(index) }) {
                            M3Text(text = "删除", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
                if (history.length() > 0) {
                    TextButton(onClick = { restore() }, modifier = Modifier.fillMaxWidth()) {
                        M3Text(text = "回滚上一版（快照 ${history.length()} 条）", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { M3Text(text = "关闭") } },
    )
}

private fun actionLabel(action: DynamicHookAction): String = when (action) {
    DynamicHookAction.RETURN_TRUE -> "返回 true"
    DynamicHookAction.RETURN_FALSE -> "返回 false"
    DynamicHookAction.RETURN_NULL -> "返回 null"
    DynamicHookAction.RETURN_CONST -> "返回常量"
    DynamicHookAction.REMAP_FIELD -> "返回值枚举替换"
    DynamicHookAction.REMAP_ARG -> "入参枚举替换"
    DynamicHookAction.RETURN_ARG -> "返回入参"
    DynamicHookAction.RETURN_FIELD -> "返回字段"
    DynamicHookAction.REPLACE_STRING -> "字符串替换"
    DynamicHookAction.OBSERVE -> "仅观察"
}

private fun historyOf(raw: String?): JSONArray =
    runCatching { JSONArray(raw ?: "[]") }.getOrDefault(JSONArray())

private fun ruleToJson(rule: DynamicHookRule): JSONObject {
    val obj = JSONObject()
        .put("pkg", rule.pkg)
        .put("class", rule.className)
        .put("method", rule.method)
        .put("action", rule.action.wire)
    if (rule.params.isNotEmpty()) {
        val params = JSONArray()
        rule.params.forEach { params.put(it) }
        obj.put("params", params)
    }
    rule.value?.let { obj.put("value", it) }
    if (!rule.enabled) obj.put("enabled", false)
    rule.process?.let { obj.put("process", it) }
    rule.condition?.let { c ->
        val whenObj = JSONObject().put("arg", c.argIndex)
        c.equals?.let { whenObj.put("equals", it) }
        c.notEquals?.let { whenObj.put("notEquals", it) }
        c.matches?.let { whenObj.put("matches", it) }
        obj.put("when", whenObj)
    }
    return obj
}

private fun pushHistory(prefs: android.content.SharedPreferences?, previous: String) {
    if (prefs == null || previous.isBlank()) return
    val history = historyOf(prefs.getString(Prefs.Keys.DYNAMIC_HOOK_RULES_HISTORY, null))
    history.put(JSONObject().put("ts", System.currentTimeMillis()).put("rules", previous))
    val start = (history.length() - 5).coerceAtLeast(0)
    val trimmed = JSONArray()
    for (i in start until history.length()) trimmed.put(history.opt(i))
    prefs.edit().putString(Prefs.Keys.DYNAMIC_HOOK_RULES_HISTORY, trimmed.toString()).apply()
}
