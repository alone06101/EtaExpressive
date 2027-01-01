package io.github.mangi.eta.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text as M3Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import io.github.mangi.eta.EtaApp
import io.github.mangi.eta.config.Prefs
import io.github.mangi.eta.hook.dynamic.DynamicHookAction
import io.github.mangi.eta.hook.dynamic.DynamicHookCondition
import io.github.mangi.eta.hook.dynamic.DynamicHookRule
import io.github.mangi.eta.hook.dynamic.DynamicHookRuleParser
import io.github.mangi.eta.hook.dynamic.DynamicHookScript
import io.github.mangi.eta.hook.dynamic.DynamicHookScriptParser
import io.github.mangi.eta.ui.adaptive.EtaDimens
import org.json.JSONArray
import org.json.JSONObject

/**
 * 动态 hook 规则管理弹窗：顶部汇总（条数/同步状态/快照数），每条规则显示
 * 「应用名 + 包名 / 类.方法 / 动作与效果」，可编辑、启用/禁用、删除，底部可回滚上一版。
 *
 * 读写都走 `Prefs.Keys.DYNAMIC_HOOK_RULES` + `DYNAMIC_HOOK_RULES_HISTORY`，改完立刻
 * `Prefs.reconcileAgentPreferences` 推 RemotePreferences（目标进程热重载）。
 */
@Composable
internal fun DynamicHookRulesDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current
    var refresh by remember { mutableStateOf(0) }
    var status by remember { mutableStateOf<String?>(null) }
    var editingIndex by remember { mutableStateOf<Int?>(null) }
    var tab by remember { mutableStateOf(0) }
    var editingScriptIndex by remember { mutableStateOf<Int?>(null) }
    var creatingScript by remember { mutableStateOf(false) }

    val prefs = Prefs.localAgentPreferences()
    val raw = remember(refresh) { prefs?.getString(Prefs.Keys.DYNAMIC_HOOK_RULES, null).orEmpty() }
    val remoteRaw = remember(refresh) {
        Prefs.remotePreferencesForUi(EtaApp.serviceInstance)?.getString(Prefs.Keys.DYNAMIC_HOOK_RULES, null)
    }
    val rules = remember(refresh) { DynamicHookRuleParser.parse(raw) }
    val history = remember(refresh) { historyOf(prefs?.getString(Prefs.Keys.DYNAMIC_HOOK_RULES_HISTORY, null)) }
    val inSync = raw.isNotBlank() && remoteRaw == raw
    val appLabels = remember(refresh, rules.size) {
        rules.map { rule -> appLabel(context, rule.pkg) }
    }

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

    fun replaceAt(index: Int, updated: DynamicHookRule) {
        val list = rules.mapIndexed { i, rule -> if (i == index) updated else rule }
        writeRules(list, "已保存修改")
        editingIndex = null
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

    val scriptRaw = remember(refresh) { prefs?.getString(Prefs.Keys.DYNAMIC_HOOK_SCRIPTS, null).orEmpty() }
    val scripts = remember(refresh) { DynamicHookScriptParser.parse(scriptRaw) }

    fun commitScripts(list: List<DynamicHookScript>, message: String) {
        val p = prefs ?: return
        val array = JSONArray()
        list.forEach { array.put(scriptToJson(it)) }
        val ok = runCatching {
            p.edit().putString(
                Prefs.Keys.DYNAMIC_HOOK_SCRIPTS,
                JSONObject().put("scripts", array).toString(),
            ).commit()
        }.getOrDefault(false)
        if (ok) runCatching { Prefs.reconcileAgentPreferences(EtaApp.serviceInstance) }
        status = if (ok) message else "写入失败"
        refresh += 1
    }

    fun toggleScriptAt(index: Int) {
        val updated = scripts.mapIndexed { i, s -> if (i == index) s.copy(enabled = !s.enabled) else s }
        commitScripts(updated, if (updated.getOrNull(index)?.enabled == true) "已启用脚本" else "已禁用脚本")
    }

    fun removeScriptAt(index: Int) {
        commitScripts(scripts.filterIndexed { i, _ -> i != index }, "已删除脚本")
    }

    val editing = editingIndex?.let { rules.getOrNull(it) }

    if (editing != null) {
        DynamicHookRuleEditDialog(
            initial = editing,
            appName = appLabel(context, editing.pkg),
            onDismiss = { editingIndex = null },
            onSave = { updated -> replaceAt(editingIndex!!, updated) },
        )
        return
    }

    val editingScript = editingScriptIndex?.let { scripts.getOrNull(it) }
    if (creatingScript || editingScriptIndex != null) {
        DynamicHookScriptEditDialog(
            initial = if (creatingScript) null else editingScript,
            onDismiss = {
                creatingScript = false
                editingScriptIndex = null
            },
            onSave = { saved ->
                val next = if (editingScriptIndex == null) {
                    scripts + saved
                } else {
                    scripts.mapIndexed { i, item -> if (i == editingScriptIndex) saved else item }
                }
                creatingScript = false
                editingScriptIndex = null
                commitScripts(next, "已保存脚本")
            },
        )
        return
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { M3Text(text = if (tab == 0) "动态 hook 规则" else "动态 hook 脚本") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(vertical = EtaDimens.SpaceSm),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TextButton(onClick = { tab = 0 }) {
                        M3Text(
                            text = "规则 ${rules.size}",
                            style = MaterialTheme.typography.bodySmall,
                            color = if (tab == 0) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                        )
                    }
                    TextButton(onClick = { tab = 1 }) {
                        M3Text(
                            text = "脚本 ${scripts.size}",
                            style = MaterialTheme.typography.bodySmall,
                            color = if (tab == 1) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                        )
                    }
                }
                if (tab == 0) {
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
                    Column(modifier = Modifier.fillMaxWidth().padding(vertical = EtaDimens.SpaceSm)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                M3Text(
                                    text = "${appLabels.getOrElse(index) { rule.pkg }} · ${rule.className}.${rule.method}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    maxLines = 2,
                                )
                                M3Text(
                                    text = rule.pkg,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                )
                                M3Text(
                                    text = effectSummary(rule),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 3,
                                )
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            TextButton(onClick = { editingIndex = index }) {
                                M3Text(text = "编辑", style = MaterialTheme.typography.bodySmall)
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
                }
                if (history.length() > 0) {
                    TextButton(onClick = { restore() }, modifier = Modifier.fillMaxWidth()) {
                        M3Text(text = "回滚上一版（快照 ${history.length()} 条）", style = MaterialTheme.typography.bodySmall)
                    }
                }
                } else {
                    if (scripts.isEmpty()) {
                        M3Text(
                            text = "还没有动态脚本。点下方「新增脚本」，或在对话里让 AI 调 lsp_hook scripts_set 写入。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    scripts.forEachIndexed { index, script ->
                        Column(modifier = Modifier.fillMaxWidth().padding(vertical = EtaDimens.SpaceSm)) {
                            M3Text(
                                text = "${appLabel(context, script.pkg)} · ${script.name}（${script.lang}）" +
                                    if (script.enabled) "" else "（已禁用）",
                                style = MaterialTheme.typography.bodyMedium,
                                maxLines = 2,
                            )
                            M3Text(
                                text = script.pkg,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                TextButton(onClick = { editingScriptIndex = index }) {
                                    M3Text(text = "编辑", style = MaterialTheme.typography.bodySmall)
                                }
                                TextButton(onClick = { toggleScriptAt(index) }) {
                                    M3Text(
                                        text = if (script.enabled) "禁用" else "启用",
                                        style = MaterialTheme.typography.bodySmall,
                                    )
                                }
                                TextButton(onClick = { removeScriptAt(index) }) {
                                    M3Text(text = "删除", style = MaterialTheme.typography.bodySmall)
                                }
                            }
                        }
                    }
                    TextButton(onClick = { creatingScript = true }, modifier = Modifier.fillMaxWidth()) {
                        M3Text(text = "新增脚本", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { M3Text(text = "关闭") } },
    )
}

/** 单条规则编辑弹窗：改动作 / value / 参数类型 / 进程 / 条件 / 启用。 */
@Composable
private fun DynamicHookRuleEditDialog(
    initial: DynamicHookRule,
    appName: String,
    onDismiss: () -> Unit,
    onSave: (DynamicHookRule) -> Unit,
) {
    var action by remember { mutableStateOf(initial.action.wire) }
    var value by remember { mutableStateOf(initial.value.orEmpty()) }
    var params by remember { mutableStateOf(initial.params.joinToString(",")) }
    var process by remember { mutableStateOf(initial.process.orEmpty()) }
    var whenArg by remember { mutableStateOf(initial.condition?.argIndex?.toString().orEmpty()) }
    var whenEquals by remember { mutableStateOf(initial.condition?.equals.orEmpty()) }
    var whenNotEquals by remember { mutableStateOf(initial.condition?.notEquals.orEmpty()) }
    var whenMatches by remember { mutableStateOf(initial.condition?.matches.orEmpty()) }
    var enabled by remember { mutableStateOf(initial.enabled) }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { M3Text(text = "编辑规则 · $appName") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(vertical = EtaDimens.SpaceSm),
            ) {
                M3Text(
                    text = "${initial.pkg} · ${initial.className}.${initial.method}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedTextField(
                    value = action,
                    onValueChange = { action = it },
                    label = { M3Text("action") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = value,
                    onValueChange = { value = it },
                    label = { M3Text("value") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = params,
                    onValueChange = { params = it },
                    label = { M3Text("参数类型（逗号分隔，可空）") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = process,
                    onValueChange = { process = it },
                    label = { M3Text("只在该进程生效（可空，如 :play）") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = whenArg,
                    onValueChange = { whenArg = it },
                    label = { M3Text("when 参数字下标（可空）") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = whenEquals,
                    onValueChange = { whenEquals = it },
                    label = { M3Text("when 等于（可空）") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = whenNotEquals,
                    onValueChange = { whenNotEquals = it },
                    label = { M3Text("when 不等于（可空）") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = whenMatches,
                    onValueChange = { whenMatches = it },
                    label = { M3Text("when 正则匹配（可空）") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = EtaDimens.SpaceSm),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    M3Text(text = "启用", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                    Switch(checked = enabled, onCheckedChange = { enabled = it })
                }
                error?.let { line ->
                    M3Text(
                        text = line,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val parsedAction = DynamicHookAction.fromWire(action)
                if (parsedAction == null) {
                    error = "未知 action：$action"
                    return@TextButton
                }
                val cond = whenArg.trim().toIntOrNull()?.let { idx ->
                    if (whenEquals.isBlank() && whenNotEquals.isBlank() && whenMatches.isBlank()) {
                        null
                    } else {
                        DynamicHookCondition(
                            argIndex = idx,
                            equals = whenEquals.takeIf { it.isNotBlank() },
                            notEquals = whenNotEquals.takeIf { it.isNotBlank() },
                            matches = whenMatches.takeIf { it.isNotBlank() },
                        )
                    }
                }
                val updated = initial.copy(
                    action = parsedAction,
                    value = value.trim().takeIf { it.isNotEmpty() },
                    params = params.split(",").map { it.trim() }.filter { it.isNotEmpty() },
                    process = process.trim().takeIf { it.isNotEmpty() },
                    condition = cond,
                    enabled = enabled,
                )
                onSave(updated)
            }) { M3Text(text = "保存") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { M3Text(text = "取消") } },
    )
}

/** 单条脚本编辑/新增弹窗：改包名（仅新增可改）、名字、语言、启用与代码。 */
@Composable
private fun DynamicHookScriptEditDialog(
    initial: DynamicHookScript?,
    onDismiss: () -> Unit,
    onSave: (DynamicHookScript) -> Unit,
) {
    var pkg by remember { mutableStateOf(initial?.pkg.orEmpty()) }
    var name by remember { mutableStateOf(initial?.name ?: "script") }
    var lang by remember { mutableStateOf(initial?.lang ?: "lua") }
    var code by remember { mutableStateOf(initial?.code.orEmpty()) }
    var enabled by remember { mutableStateOf(initial?.enabled ?: true) }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { M3Text(text = if (initial == null) "新增脚本" else "编辑脚本") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(vertical = EtaDimens.SpaceSm),
            ) {
                OutlinedTextField(
                    value = pkg,
                    onValueChange = { pkg = it },
                    label = { M3Text("目标包名") },
                    singleLine = true,
                    enabled = initial == null,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { M3Text("脚本名") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = EtaDimens.SpaceSm),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TextButton(onClick = { lang = "lua" }) {
                        M3Text(
                            text = "Lua",
                            style = MaterialTheme.typography.bodySmall,
                            color = if (lang == "lua") {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                        )
                    }
                    TextButton(onClick = { lang = "js" }) {
                        M3Text(
                            text = "JS",
                            style = MaterialTheme.typography.bodySmall,
                            color = if (lang == "js") {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                        )
                    }
                    M3Text(
                        text = "启用",
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.weight(1f),
                    )
                    Switch(checked = enabled, onCheckedChange = { enabled = it })
                }
                OutlinedTextField(
                    value = code,
                    onValueChange = { code = it },
                    label = { M3Text("脚本代码") },
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 6,
                )
                error?.let { line ->
                    M3Text(
                        text = line,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val pkgTrim = pkg.trim()
                if (pkgTrim.isEmpty()) {
                    error = "包名不能为空"
                    return@TextButton
                }
                if (code.isBlank()) {
                    error = "脚本代码不能为空"
                    return@TextButton
                }
                onSave(
                    DynamicHookScript(
                        pkg = pkgTrim,
                        name = name.trim().ifEmpty { "script" },
                        code = code,
                        enabled = enabled,
                        lang = lang,
                    ),
                )
            }) { M3Text(text = "保存") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { M3Text(text = "取消") } },
    )
}

private fun scriptToJson(script: DynamicHookScript): JSONObject = JSONObject()
    .put("pkg", script.pkg)
    .put("name", script.name)
    .put("code", script.code)
    .put("lang", script.lang)
    .put("enabled", script.enabled)

private fun appLabel(context: android.content.Context, pkg: String): String = runCatching {
    val pm = context.applicationContext.packageManager
    pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString().trim().ifEmpty { pkg }
}.getOrDefault(pkg)

/** 一句话描述这条规则的效果（人类可读）。 */
private fun effectSummary(rule: DynamicHookRule): String {
    val condition = rule.condition?.let { c ->
        val parts = listOfNotNull(
            c.equals?.let { "=$it" },
            c.notEquals?.let { "≠$it" },
            c.matches?.let { "≈/$it/" },
        )
        "（当 arg${c.argIndex}${parts.joinToString(",")}）"
    }.orEmpty()
    val process = rule.process?.let { "（仅进程 $it）" }.orEmpty()
    val disabled = if (rule.enabled) "" else "（已禁用）"
    val effect = when (rule.action) {
        DynamicHookAction.RETURN_TRUE -> "调用时恒返回 true"
        DynamicHookAction.RETURN_FALSE -> "调用时恒返回 false"
        DynamicHookAction.RETURN_NULL -> "调用时直接返回 null（跳过原方法）"
        DynamicHookAction.RETURN_CONST -> "调用时恒返回 ${rule.value}"
        DynamicHookAction.REMAP_FIELD -> "返回值碰到「${rule.value?.substringBefore("=>")}」时换成「${rule.value?.substringAfter("=>")}」"
        DynamicHookAction.REMAP_ARG -> "传入「${rule.value?.substringAfter(":").orEmpty().substringBefore("=>")}」时改成「${rule.value?.substringAfter("=>")}」"
        DynamicHookAction.RETURN_ARG -> "返回第 ${rule.value} 个参数"
        DynamicHookAction.RETURN_FIELD -> "返回字段 ${rule.value}"
        DynamicHookAction.REPLACE_STRING -> "把返回值里的「${rule.value?.substringBefore("=>")}」替换成「${rule.value?.substringAfter("=>")}」"
        DynamicHookAction.OBSERVE -> "只观察不拦截（记实参/返回样本）"
        DynamicHookAction.SKIP_ORIGINAL ->
            if (rule.value.isNullOrBlank()) "跳过原方法，直接返回类型零值" else "跳过原方法，直接返回 ${rule.value}"
        DynamicHookAction.REPLACE_ARGS -> "按 ${rule.value} 改写入参后继续原方法"
        DynamicHookAction.LOOKUP -> "只枚举类的方法\/字段写进日志（不挂 hook）${rule.value?.let { "，过滤 $it" }.orEmpty()}"
    }
    return actionLabel(rule.action) + "：" + effect + condition + process + disabled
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
    DynamicHookAction.SKIP_ORIGINAL -> "跳过原方法"
    DynamicHookAction.REPLACE_ARGS -> "改写入参"
    DynamicHookAction.LOOKUP -> "类清单查找"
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
