package io.github.mangi.eta.agent.tool

import android.content.Context
import io.github.mangi.eta.EtaApp
import io.github.mangi.eta.agent.device.BoundedRootCommandExecutor
import io.github.mangi.eta.agent.lsp.LspHookLog
import io.github.mangi.eta.agent.lsp.LspSqliteBackend
import io.github.mangi.eta.hook.dynamic.DynamicHookArgsPatch
import io.github.mangi.eta.agent.lsp.LspLsposedStatus
import io.github.mangi.eta.agent.model.AgentModelClient
import io.github.mangi.eta.config.Prefs
import io.github.mangi.eta.hook.dynamic.DynamicHookAction
import io.github.mangi.eta.hook.dynamic.DynamicHookRuleParser
import io.github.mangi.eta.hook.dynamic.DynamicHookScriptParser
import io.github.libxposed.service.XposedService
import org.json.JSONArray
import org.json.JSONObject

/**
 * LSPosed 动态 hook 工具：给 AI 用的作用域与规则入口。
 *
 * - `scope_list` / `scope_add` / `scope_remove`：走 Eta 自带的 `LspLsposedCli`（root 侧 app_process
 *   直连 `/data/adb/lspd/config/modules_config.db`），因为 `lspctl` 的 module/scope 子命令只在 adb root shell 可用。
 * - `rules_get` / `rules_set`：规则存 `Prefs.Keys.DYNAMIC_HOOK_RULES`（本地键），写入后立刻
 *   `Prefs.reconcileAgentPreferences` 经 XposedService 推 RemotePreferences —— 目标进程下次启动就读到新规则，
 *   不必重启手机。
 * - `restart_app`：`am force-stop` 目标包，让它下次启动时用上新规则。
 *
 * 写库（scope）仍然要让 lspd 重载，只有重启手机才生效；`rules_set` 走 XposedService 不需要。
 */
internal class AgentLspHookTools(
    private val context: Context,
    private val root: BoundedRootCommandExecutor,
    private val rootAvailable: () -> Boolean,
) {
    fun execute(name: String, args: JSONObject): AgentModelClient.ToolResult? {
        if (name != "lsp_hook") return null
        return AgentModelClient.ToolResult(content = lspHook(args), sensitive = true)
    }

    private fun lspHook(args: JSONObject): String {
        val action = args.optString("action").trim().lowercase()
        if (!rootAvailable()) {
            return error("ROOT_REQUIRED", "LSPosed 规则与作用域管理需要 Root；不要重复调用本工具")
        }
        return when (action) {
            "status", "lsp_status" -> lspStatus()
            "logs", "hook_log" -> hookLog(args)
            "scope_list" -> scopeList()
            "scope_add" -> scopeChange(args, add = true)
            "scope_request" -> scopeRequest(args)
            "scope_remove" -> scopeChange(args, add = false)
            "rules_get" -> rulesGet()
            "rules_set" -> rulesSet(args)
            "rules_restore" -> rulesRestore()
            "rules_add" -> rulesAdd(args)
            "rules_remove" -> rulesRemove(args)
            "rules_validate" -> rulesValidate(args)
            "scripts_get" -> scriptsGet()
            "scripts_set" -> scriptsSet(args)
            "scripts_remove" -> scriptsRemove(args)
            "upgrade_check" -> upgradeCheck()
            "restart_app" -> restartApp(args)
            else -> error(
                "INVALID_ARGUMENT",
                "action 仅支持 status / logs / scope_list / scope_add / scope_remove / scope_request / rules_get / rules_set / rules_add / rules_remove / rules_validate / rules_restore / scripts_get / scripts_set / scripts_remove / upgrade_check / restart_app",
            )
        }
    }

    // ---------------------------------------------------------------- scope

    /**
     * M1 只读探测：LSPosed 配置库三表（modules / modules_state / scope）+ `lspctl status` 的 daemon 状态。
     * 两个来源都只读，不改任何 LSPosed 状态；`lspctl` 只有 status 子命令在 Eta 的 su shell 里放行。
     */
    private fun lspStatus(): String {
        val dbResult = runCli("status $MODULE_PACKAGE")
        if (!dbResult.ok) return rootFailure("STATUS_FAILED", dbResult)
        val db = runCatching {
            JSONObject(dbResult.stdout.lineSequence().map { it.trim() }.first { it.startsWith("{") })
        }.getOrElse { failure ->
            return error(
                "STATUS_PARSE_FAILED",
                "LSPosed 配置库状态输出不是 JSON：${failure.message ?: failure.javaClass.simpleName}",
            )
        }
        val payload = JSONObject().put("module", MODULE_PACKAGE).put("db", db)
        val statusResult = root.execute("$LSPCTL status", timeoutMillis = COMMAND_TIMEOUT_MS)
        if (statusResult.ok) {
            payload.put("daemon", LspLsposedStatus.parseCliStatus(statusResult.stdout))
        } else {
            payload.put(
                "daemonError",
                listOf(statusResult.stdout.trim(), statusResult.stderr.trim())
                    .filter { it.isNotEmpty() }
                    .joinToString(" | ")
                    .take(200)
                    .ifEmpty { "exit=${statusResult.exitCode}" },
            )
        }
        payload.put("note", "只读探测：LSPosed 配置库三表 + lspctl status，不改任何状态")
        return ok(payload)
    }

    /**
     * M4 只读回证：读最新一份 LSPosed 模块日志里本模块的安装/命中事件，给「hook 是否生效」一个直接答案。
     */
    private fun hookLog(args: JSONObject): String {
        val limit = args.optInt("lines", 400).coerceIn(20, 2000)
        val listing = root.execute(LOG_NEWEST_COMMAND, timeoutMillis = COMMAND_TIMEOUT_MS)
        if (!listing.ok) return rootFailure("LOG_LIST_FAILED", listing)
        val path = listing.stdout.trim()
        if (!LSP_LOG_PATH.matches(path)) {
            return error("LOG_NOT_FOUND", "没有找到 LSPosed 模块日志（输出：${path.ifEmpty { "空" }}）")
        }
        val grep = root.execute(
            "grep -h \"\\[$MODULE_PACKAGE\" \"$path\" | tail -n $limit",
            timeoutMillis = COMMAND_TIMEOUT_MS,
            maxOutputBytes = 64 * 1024,
        )
        if (!grep.ok) return rootFailure("LOG_READ_FAILED", grep)
        return ok(
            JSONObject()
                .put("log", path)
                .put("lines", grep.stdout.lineSequence().count { it.isNotBlank() })
                .put("parsed", LspHookLog.parse(grep.stdout))
                .put("note", "只读：最新 LSPosed 模块日志的安装与命中事件汇总"),
        )
    }

    private fun scopeList(): String {
        val result = runCli("scope-list ${MODULE_PACKAGE}")
        if (!result.ok) return rootFailure("SCOPE_LIST_FAILED", result)
        val packages = result.stdout.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.toList()
        return ok(
            JSONObject()
                .put("module", MODULE_PACKAGE)
                .put("scopes", JSONArray(packages)),
        )
    }

    /**
     * 走 XposedService.requestScope 申请自适应作用域（approve 后 LSPosed 侧即时生效，不用重启手机）。
     * 只有框架服务在线时可用；框架不支持或未就绪时退回 scope_add（写库，需要重启）。
     */
    private fun scopeRequest(args: JSONObject): String {
        val pkg = args.optString("package").trim()
        if (!PACKAGE_PATTERN.matches(pkg)) {
            return error("INVALID_ARGUMENT", "package 必须是合法的应用包名")
        }
        if (pkg == MODULE_PACKAGE) {
            return error("INVALID_ARGUMENT", "不能把模块自身写进自己的作用域")
        }
        val service = EtaApp.serviceInstance
            ?: return error(
                "SERVICE_UNAVAILABLE",
                "XposedService 尚未就绪；改用 scope_add（写库，需要重启手机后生效）",
            )
        val listener = object : XposedService.OnScopeEventListener {
            override fun onScopeRequestApproved(packages: List<String>) = Unit
            override fun onScopeRequestFailed(message: String) = Unit
        }
        return runCatching {
            service.requestScope(listOf(pkg), listener)
            ok(
                JSONObject()
                    .put("package", pkg)
                    .put("requested", true)
                    .put("note", "已发起自适应作用域请求；LSPosed 侧同意后无需重启手机，restart_app 重开目标包即可加载模块"),
            )
        }.getOrElse { error ->
            error("SCOPE_REQUEST_FAILED", "发起作用域请求失败：${error.message ?: error.javaClass.simpleName}")
        }
    }

    private fun scopeChange(args: JSONObject, add: Boolean): String {
        val pkg = args.optString("package").trim()
        if (!PACKAGE_PATTERN.matches(pkg)) {
            return error("INVALID_ARGUMENT", "package 必须是合法的应用包名，如 io.github.hyperisland")
        }
        if (pkg == MODULE_PACKAGE) {
            return error("INVALID_ARGUMENT", "不能把模块自身写进自己的作用域")
        }
        val backend = args.optString("backend").trim().lowercase().ifEmpty { BACKEND_AUTO }
        if (backend !in BACKENDS) {
            return error("INVALID_ARGUMENT", "backend 仅支持 auto / app_process / sqlite3")
        }
        val userId = userOf(args)
        val subcommand = if (add) "scope-add" else "scope-remove"
        val note = "scope 改的是 LSPosed 配置库，需要重启手机后 lspd 才会重载；规则本身可用 rules_set 免重启下发"
        var appProcessFailure: String? = null
        if (backend != BACKEND_SQLITE3) {
            val result = runCli("$subcommand $MODULE_PACKAGE $pkg $userId")
            if (result.ok) {
                return ok(
                    JSONObject()
                        .put("action", subcommand)
                        .put("package", pkg)
                        .put("backend", BACKEND_APP_PROCESS)
                        .put("note", note),
                )
            }
            if (backend == BACKEND_APP_PROCESS) return rootFailure("SCOPE_WRITE_FAILED", result)
            appProcessFailure = listOf(result.stdout.trim(), result.stderr.trim())
                .filter { it.isNotEmpty() }
                .joinToString(" | ")
                .take(200)
                .ifEmpty { if (result.timedOut) "命令超时" else "exit=${result.exitCode}" }
        }
        val sqlite = LspSqliteBackend.ensureInstalled(context)
            ?: return error("SQLITE_ASSET_FAILED", "随包 sqlite3 资产缺失或 SHA-256 校验失败")
        val sql = if (add) {
            LspSqliteBackend.scopeUpsertSql(MODULE_PACKAGE, pkg, userId)
        } else {
            LspSqliteBackend.scopeDeleteSql(MODULE_PACKAGE, pkg, userId)
        }
        val result = root.execute(
            LspSqliteBackend.commandFor(sqlite, sql),
            timeoutMillis = COMMAND_TIMEOUT_MS,
            maxOutputBytes = 16 * 1024,
        )
        if (!result.ok) return rootFailure("SCOPE_WRITE_FAILED", result)
        val payload = JSONObject()
            .put("action", subcommand)
            .put("package", pkg)
            .put("backend", BACKEND_SQLITE3)
            .put("scopes", scopeReadBack(sqlite))
            .put("note", note)
        if (appProcessFailure != null) payload.put("appProcessFailure", appProcessFailure)
        return ok(payload)
    }

    /** 用随包 sqlite3 读回当前模块作用域（写后校验）。 */
    private fun scopeReadBack(sqlitePath: String): JSONArray {
        val scopes = JSONArray()
        val result = root.execute(
            LspSqliteBackend.commandFor(sqlitePath, LspSqliteBackend.scopeListSql(MODULE_PACKAGE)),
            timeoutMillis = COMMAND_TIMEOUT_MS,
            maxOutputBytes = 16 * 1024,
        )
        if (!result.ok) return scopes
        result.stdout.lineSequence().map { it.trim() }.filter { it.isNotEmpty() && !it.contains(' ') }
            .forEach { scopes.put(it) }
        return scopes
    }

    // ---------------------------------------------------------------- rules

    private fun rulesGet(): String {
        val local = Prefs.localAgentPreferences()?.getString(Prefs.Keys.DYNAMIC_HOOK_RULES, null)
        val remote = Prefs.remotePreferencesForUi(EtaApp.serviceInstance)
            ?.getString(Prefs.Keys.DYNAMIC_HOOK_RULES, null)
        val history = runCatching {
            JSONArray(Prefs.localAgentPreferences()?.getString(Prefs.Keys.DYNAMIC_HOOK_RULES_HISTORY, null) ?: "[]")
        }.getOrDefault(JSONArray())
        return ok(
            JSONObject()
                .put("local", local ?: JSONObject.NULL)
                .put("remote", remote ?: JSONObject.NULL)
                .put("inSync", local != null && local == remote)
                .put("historyCount", history.length()),
        )
    }

    private fun rulesSet(args: JSONObject): String {
        val raw = args.optString("rules").trim()
        if (raw.isEmpty()) return error("INVALID_ARGUMENT", "rules 不能为空")
        val parsed = runCatching { DynamicHookRuleParser.parse(raw) }.getOrNull() ?: emptyList()
        if (parsed.isEmpty()) {
            return error("INVALID_RULE", "规则解析失败：需要 {\"rules\":[{pkg,class,method,action,value?}]} 或裸数组")
        }
        val prefs = Prefs.localAgentPreferences()
            ?: return error("PREFS_UNAVAILABLE", "本地 Agent 配置尚未初始化")
        val previous = prefs.getString(Prefs.Keys.DYNAMIC_HOOK_RULES, null)
        if (!previous.isNullOrBlank() && previous != raw) pushHistory(prefs, previous)
        val committed = runCatching {
            prefs.edit().putString(Prefs.Keys.DYNAMIC_HOOK_RULES, raw).commit()
        }.getOrDefault(false)
        if (!committed) return error("WRITE_FAILED", "本地规则写入失败")
        runCatching { Prefs.reconcileAgentPreferences(EtaApp.serviceInstance) }
        val remote = Prefs.remotePreferencesForUi(EtaApp.serviceInstance)
            ?.getString(Prefs.Keys.DYNAMIC_HOOK_RULES, null)
        val synced = remote == raw
        return ok(
            JSONObject()
                .put("ruleCount", parsed.size)
                .put("remoteSynced", synced)
                .put(
                    "note",
                    if (synced) {
                        "规则已推到 RemotePreferences，目标应用下次启动即生效（restart_app 可让已装好规则的目标重启）；不需要重启手机"
                    } else {
                        "规则已写本地，但 XposedService 暂不可用未能推远端：等框架服务就绪或重启手机后生效"
                    },
                ),
        )
    }

    /** 把原始 JSON 走一遍：快照旧值 → 写本地 → 推远端，返回 remoteSynced。 */
    private fun commitRules(
        prefs: android.content.SharedPreferences,
        raw: String,
    ): Pair<Boolean, String?> {
        val previous = prefs.getString(Prefs.Keys.DYNAMIC_HOOK_RULES, null)
        if (!previous.isNullOrBlank() && previous != raw) pushHistory(prefs, previous)
        val committed = runCatching {
            prefs.edit().putString(Prefs.Keys.DYNAMIC_HOOK_RULES, raw).commit()
        }.getOrDefault(false)
        if (!committed) return false to null
        runCatching { Prefs.reconcileAgentPreferences(EtaApp.serviceInstance) }
        val remote = Prefs.remotePreferencesForUi(EtaApp.serviceInstance)
            ?.getString(Prefs.Keys.DYNAMIC_HOOK_RULES, null)
        return true to remote
    }

    private fun currentRuleArray(prefs: android.content.SharedPreferences): JSONArray {
        val raw = prefs.getString(Prefs.Keys.DYNAMIC_HOOK_RULES, null)?.trim().orEmpty()
        if (raw.isEmpty()) return JSONArray()
        runCatching { JSONArray(raw) }.getOrNull()?.let { return it }
        return runCatching { JSONObject(raw).optJSONArray("rules") }.getOrNull() ?: JSONArray()
    }

    private fun rulesAdd(args: JSONObject): String {
        val raw = args.optString("rules").trim()
        if (raw.isEmpty()) return error("INVALID_ARGUMENT", "rules 需要是单条规则对象（{pkg,class,method,action,value?}）")
        val one = runCatching { JSONObject(raw) }.getOrNull()
            ?: runCatching { JSONArray(raw).optJSONObject(0) }.getOrNull()
            ?: return error("INVALID_RULE", "rules 需要是单条规则对象（{pkg,class,method,action,value?}）")
        if (one.has("rules")) {
            return error("INVALID_ARGUMENT", "rules_add 只接受单条规则对象；批量请用 rules_set")
        }
        if (DynamicHookRuleParser.parseSingle(one.toString()) == null) {
            return error("INVALID_RULE", "新规则解析失败（检查 pkg/class/method/action/value 是否合法）")
        }
        val prefs = Prefs.localAgentPreferences()
            ?: return error("PREFS_UNAVAILABLE", "本地 Agent 配置尚未初始化")
        val array = JSONArray()
        val existing = currentRuleArray(prefs)
        for (i in 0 until existing.length()) {
            val entry = existing.optJSONObject(i) ?: continue
            if (DynamicHookRuleParser.parseSingle(entry.toString()) != null) array.put(entry)
        }
        array.put(one)
        val merged = JSONObject().put("rules", array).toString()
        val parsed = runCatching { DynamicHookRuleParser.parse(merged) }.getOrNull() ?: emptyList()
        if (parsed.size != array.length()) return error("INVALID_RULE", "合并后规则数不一致，未写入")
        val (written, remote) = commitRules(prefs, merged)
        if (!written) return error("WRITE_FAILED", "本地规则写入失败")
        return ok(
            JSONObject()
                .put("ruleCount", parsed.size)
                .put("remoteSynced", remote == merged),
        )
    }

    private fun rulesRemove(args: JSONObject): String {
        val prefs = Prefs.localAgentPreferences()
            ?: return error("PREFS_UNAVAILABLE", "本地 Agent 配置尚未初始化")
        val array = currentRuleArray(prefs)
        if (array.length() == 0) return error("NO_RULES", "当前没有动态规则")
        val index = args.optInt("index", -1)
        val pkg = args.optString("package").trim()
        val clazz = args.optString("class").trim()
        val method = args.optString("method").trim()
        val target = when {
            index in 0 until array.length() -> index
            pkg.isNotEmpty() && clazz.isNotEmpty() && method.isNotEmpty() -> (0 until array.length()).firstOrNull { i ->
                val o = array.optJSONObject(i) ?: return@firstOrNull false
                o.optString("pkg") == pkg && o.optString("class") == clazz && o.optString("method") == method
            } ?: return error("NOT_FOUND", "找不到匹配的规则（pkg/class/method 不一致）")
            else -> return error("INVALID_ARGUMENT", "需要 index，或 package+class+method 定位一条规则")
        }
        val rest = JSONArray()
        for (i in 0 until array.length()) if (i != target) rest.put(array.opt(i))
        val merged = JSONObject().put("rules", rest).toString()
        val (written, remote) = commitRules(prefs, merged)
        if (!written) return error("WRITE_FAILED", "本地规则写入失败")
        return ok(
            JSONObject()
                .put("removedIndex", target)
                .put("ruleCount", rest.length())
                .put("remoteSynced", remote == merged),
        )
    }

    private fun rulesValidate(args: JSONObject): String {
        val raw = args.optString("rules").trim().ifEmpty {
            Prefs.localAgentPreferences()?.getString(Prefs.Keys.DYNAMIC_HOOK_RULES, null).orEmpty()
        }
        if (raw.isBlank()) return error("INVALID_ARGUMENT", "没有可校验的规则")
        val array = runCatching { JSONArray(raw) }.getOrNull()
            ?: runCatching { JSONObject(raw).optJSONArray("rules") }.getOrNull()
            ?: return error("INVALID_RULE", "JSON 解析失败")
        val issues = JSONArray()
        val parsed = runCatching { DynamicHookRuleParser.parse(raw) }.getOrNull() ?: emptyList()
        for (i in 0 until array.length()) {
            val obj = array.optJSONObject(i) ?: run {
                issues.put("rules[$i] 不是对象")
                continue
            }
            val action = DynamicHookAction.fromWire(obj.optString("action"))
            if (action == null) issues.put("rules[$i] 未知 action：${obj.optString("action")}")
            val clazz = obj.optString("class")
            if (clazz.startsWith("defpackage.")) issues.put("rules[$i] 类名带 defpackage. 前缀（jadx 合成包名，应写默认包真实类名）")
            if (action == DynamicHookAction.REPLACE_ARGS &&
                DynamicHookArgsPatch.parse(obj.optString("value")) == null
            ) {
                issues.put("rules[$i] replace_args 的 value 需为 JSON 数组：null=不改，\"@类#字段\"=静态字段，其余按字面量")
            }
            if (action != null && action != DynamicHookAction.RETURN_TRUE &&
                action != DynamicHookAction.RETURN_FALSE && action != DynamicHookAction.RETURN_NULL &&
                action != DynamicHookAction.OBSERVE && action != DynamicHookAction.SKIP_ORIGINAL &&
                action != DynamicHookAction.LOOKUP &&
                obj.optString("value").isBlank()
            ) {
                issues.put("rules[$i] action=${action.wire} 缺 value")
            }
        }
        val seen = mutableSetOf<String>()
        parsed.forEach { r ->
            val key = "${r.pkg}|${r.className}|${r.method}|${r.params.joinToString(",")}"
            if (!seen.add(key)) issues.put("重复规则：$key")
        }
        return ok(
            JSONObject()
                .put("ruleCount", array.length())
                .put("parsedCount", parsed.size)
                .put("issues", issues),
        )
    }

    private fun rulesRestore(): String {
        val prefs = Prefs.localAgentPreferences()
            ?: return error("PREFS_UNAVAILABLE", "本地 Agent 配置尚未初始化")
        val history = historyOf(prefs)
        if (history.length() == 0) {
            return error("NO_HISTORY", "没有可回滚的规则快照（只有 rules_set 改过规则才会留快照）")
        }
        val last = history.optJSONObject(history.length() - 1)?.optString("rules").orEmpty()
        if (last.isBlank()) return error("NO_HISTORY", "最后一条快照为空")
        val committed = runCatching {
            prefs.edit()
                .putString(Prefs.Keys.DYNAMIC_HOOK_RULES, last)
                .putString(
                    Prefs.Keys.DYNAMIC_HOOK_RULES_HISTORY,
                    trimHistory(history, drop = 1).toString(),
                )
                .commit()
        }.getOrDefault(false)
        if (!committed) return error("WRITE_FAILED", "规则回滚写入失败")
        runCatching { Prefs.reconcileAgentPreferences(EtaApp.serviceInstance) }
        val remote = Prefs.remotePreferencesForUi(EtaApp.serviceInstance)
            ?.getString(Prefs.Keys.DYNAMIC_HOOK_RULES, null)
        return ok(
            JSONObject()
                .put("restored", last)
                .put("remoteSynced", remote == last)
                .put("remainingHistory", history.length() - 1),
        )
    }

    private fun historyOf(prefs: android.content.SharedPreferences): JSONArray = runCatching {
        JSONArray(prefs.getString(Prefs.Keys.DYNAMIC_HOOK_RULES_HISTORY, null) ?: "[]")
    }.getOrDefault(JSONArray())

    private fun pushHistory(prefs: android.content.SharedPreferences, previous: String) {
        val history = historyOf(prefs)
        history.put(JSONObject().put("ts", System.currentTimeMillis()).put("rules", previous))
        prefs.edit()
            .putString(
                Prefs.Keys.DYNAMIC_HOOK_RULES_HISTORY,
                trimHistory(history, drop = history.length().coerceAtLeast(0) - HISTORY_LIMIT)
                    .toString(),
            )
            .apply()
    }

    private fun trimHistory(history: JSONArray, drop: Int): JSONArray {
        val safeDrop = drop.coerceAtLeast(0)
        val trimmed = JSONArray()
        for (index in safeDrop until history.length()) trimmed.put(history.opt(index))
        return trimmed
    }

    /**
     * 目标 App 升级巡检：把当前规则覆盖到的包（不含模块自己）记下 versionCode；
     * 下次调用时和上次记录比对，列出有变化的包，提醒重新反编译并把规则里的类名改过来。
     */
    private fun upgradeCheck(): String {
        val prefs = Prefs.localAgentPreferences()
            ?: return error("PREFS_UNAVAILABLE", "本地 Agent 配置尚未初始化")
        val rules = DynamicHookRuleParser.parse(
            prefs.getString(Prefs.Keys.DYNAMIC_HOOK_RULES, null) ?: return error("NO_RULES", "本地没有规则，先 rules_set"),
        )
        val packages = rules.map { it.pkg }.filter { it != context.packageName }.distinct()
        if (packages.isEmpty()) return error("NO_RULES", "规则里没有目标包")
        val previous = runCatching {
            JSONObject(prefs.getString(Prefs.Keys.DYNAMIC_HOOK_PACKAGE_VERSIONS, null) ?: "{}")
        }.getOrDefault(JSONObject())
        val current = JSONObject()
        val changed = JSONArray()
        for (pkg in packages) {
            val version = installedVersionCode(pkg) ?: continue
            current.put(pkg, version)
            val before = previous.optLong(pkg, -1L)
            if (before > 0 && before != version) {
                val ruleHints = JSONArray()
                rules.filter { it.pkg == pkg }.forEach { r ->
                    ruleHints.put("${r.className}.${r.method} (${r.action.wire})")
                }
                changed.put(
                    JSONObject()
                        .put("package", pkg)
                        .put("was", before)
                        .put("now", version)
                        .put("rules", ruleHints)
                        .put(
                            "hint",
                            "重新反编译该 app（python3 tools/locate_lsp_gate.py <apk>），确认类/方法名是否变了，再 rules_set 换规则 + restart_app",
                        ),
                )
            }
        }
        prefs.edit()
            .putString(Prefs.Keys.DYNAMIC_HOOK_PACKAGE_VERSIONS, current.toString())
            .apply()
        return ok(
            JSONObject()
                .put("checked", JSONArray(packages))
                .put("changed", changed)
                .put(
                    "note",
                    if (changed.length() > 0) {
                        "有目标 App 升级了：重新反编译它（tools/locate_lsp_gate.py），把规则里的类/方法名改对再 rules_set"
                    } else {
                        "目标 App 版本没变"
                    },
                ),
        )
    }

    private fun installedVersionCode(packageName: String): Long? {
        if (!PACKAGE_PATTERN.matches(packageName)) return null
        val result = root.execute("dumpsys package $packageName", timeoutMillis = COMMAND_TIMEOUT_MS)
        if (!result.ok) return null
        return Regex("versionCode=(\\d+)").find(result.stdout)?.groupValues?.getOrNull(1)?.toLongOrNull()
    }

    // ---------------------------------------------------------------- scripts

    private fun scriptsGet(): String {
        val local = Prefs.localAgentPreferences()?.getString(Prefs.Keys.DYNAMIC_HOOK_SCRIPTS, null)
        val remote = Prefs.remotePreferencesForUi(EtaApp.serviceInstance)
            ?.getString(Prefs.Keys.DYNAMIC_HOOK_SCRIPTS, null)
        val parsed = DynamicHookScriptParser.parse(local ?: remote ?: "")
        val summary = JSONArray()
        parsed.forEach { s ->
            summary.put(JSONObject().put("pkg", s.pkg).put("name", s.name).put("lang", s.lang).put("enabled", s.enabled))
        }
        return ok(
            JSONObject()
                .put("local", local ?: JSONObject.NULL)
                .put("remote", remote ?: JSONObject.NULL)
                .put("inSync", local != null && local == remote)
                .put("scripts", summary),
        )
    }

    private fun scriptsSet(args: JSONObject): String {
        val raw = args.optString("scripts").trim()
        if (raw.isEmpty()) return error("INVALID_ARGUMENT", "scripts 不能为空（{\"scripts\":[{pkg,name,lang?,code,enabled?}]}）")
        val parsed = runCatching { DynamicHookScriptParser.parse(raw) }.getOrNull() ?: emptyList()
        if (parsed.isEmpty()) return error("INVALID_SCRIPT", "脚本解析失败：需要 {pkg,name,code,lang?}")
        val prefs = Prefs.localAgentPreferences()
            ?: return error("PREFS_UNAVAILABLE", "本地 Agent 配置尚未初始化")
        val committed = runCatching {
            prefs.edit().putString(Prefs.Keys.DYNAMIC_HOOK_SCRIPTS, raw).commit()
        }.getOrDefault(false)
        if (!committed) return error("WRITE_FAILED", "本地脚本写入失败")
        runCatching { Prefs.reconcileAgentPreferences(EtaApp.serviceInstance) }
        val remote = Prefs.remotePreferencesForUi(EtaApp.serviceInstance)
            ?.getString(Prefs.Keys.DYNAMIC_HOOK_SCRIPTS, null)
        val synced = remote == raw
        return ok(
            JSONObject()
                .put("scriptCount", parsed.size)
                .put("remoteSynced", synced)
                .put(
                    "note",
                    if (synced) "脚本已推 RemotePreferences，目标进程热重载后生效（restart_app 可让目标重启）"
                    else "脚本已写本地，但 XposedService 暂不可用未能推远端",
                ),
        )
    }

    private fun scriptsRemove(args: JSONObject): String {
        val prefs = Prefs.localAgentPreferences()
            ?: return error("PREFS_UNAVAILABLE", "本地 Agent 配置尚未初始化")
        val raw = prefs.getString(Prefs.Keys.DYNAMIC_HOOK_SCRIPTS, null)
            ?: return error("NO_SCRIPTS", "当前没有动态脚本")
        val array = runCatching { JSONArray(raw) }.getOrNull()
            ?: runCatching { JSONObject(raw).optJSONArray("scripts") }.getOrNull()
            ?: return error("NO_SCRIPTS", "当前没有动态脚本")
        val name = args.optString("name").trim()
        val index = args.optInt("index", -1)
        val target = when {
            index in 0 until array.length() -> index
            name.isNotEmpty() -> (0 until array.length()).firstOrNull { i ->
                array.optJSONObject(i)?.optString("name") == name
            } ?: return error("NOT_FOUND", "找不到名为 $name 的脚本")
            else -> return error("INVALID_ARGUMENT", "需要 index 或 name")
        }
        val rest = JSONArray()
        for (i in 0 until array.length()) if (i != target) rest.put(array.opt(i))
        val merged = JSONObject().put("scripts", rest).toString()
        val committed = runCatching {
            prefs.edit().putString(Prefs.Keys.DYNAMIC_HOOK_SCRIPTS, merged).commit()
        }.getOrDefault(false)
        if (!committed) return error("WRITE_FAILED", "本地脚本写入失败")
        runCatching { Prefs.reconcileAgentPreferences(EtaApp.serviceInstance) }
        val remote = Prefs.remotePreferencesForUi(EtaApp.serviceInstance)
            ?.getString(Prefs.Keys.DYNAMIC_HOOK_SCRIPTS, null)
        return ok(JSONObject().put("removedIndex", target).put("scriptCount", rest.length()).put("remoteSynced", remote == merged))
    }

    // ---------------------------------------------------------------- restart

    private fun restartApp(args: JSONObject): String {
        val pkg = args.optString("package").trim()
        if (!PACKAGE_PATTERN.matches(pkg)) {
            return error("INVALID_ARGUMENT", "package 必须是合法的应用包名")
        }
        if (pkg == context.packageName) {
            return error("INVALID_ARGUMENT", "不能重启 Eta 自身")
        }
        val result = root.execute("am force-stop $pkg", timeoutMillis = COMMAND_TIMEOUT_MS)
        if (!result.ok) return rootFailure("RESTART_FAILED", result)
        val launched = root.execute(
            "monkey -p $pkg -c android.intent.category.LAUNCHER 1",
            timeoutMillis = COMMAND_TIMEOUT_MS,
        )
        return ok(
            JSONObject()
                .put("package", pkg)
                .put("forceStopped", true)
                .put("launched", launched.ok && !launched.stdout.contains("No activities found")),
        )
    }

    // ---------------------------------------------------------------- 基础设施

    private fun baseApkPath(): String? {
        if (baseApkCache != null) return baseApkCache
        val result = root.execute("pm path ${context.packageName}", timeoutMillis = COMMAND_TIMEOUT_MS)
        val path = result.stdout.lineSequence()
            .firstOrNull { it.startsWith("package:") }
            ?.removePrefix("package:")
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
        baseApkCache = path
        return path
    }

    private fun runCli(arguments: String): BoundedRootCommandExecutor.Result {
        val apk = baseApkPath()
            ?: return BoundedRootCommandExecutor.Result.failed("BASE_APK_NOT_FOUND")
        val command = "app_process -Djava.class.path=$apk /system/bin $CLI_CLASS $arguments"
        return root.execute(command, timeoutMillis = COMMAND_TIMEOUT_MS, maxOutputBytes = 16 * 1024)
    }

    private fun userOf(args: JSONObject): Int = args.optInt("user_id", 0).coerceAtLeast(0)

    private fun ok(payload: JSONObject): String = payload.put("ok", true).toString()

    private fun error(code: String, message: String): String =
        JSONObject().put("ok", false).put("code", code).put("message", message).toString()

    private fun rootFailure(code: String, result: BoundedRootCommandExecutor.Result): String {
        val detail = listOf(result.stdout.trim(), result.stderr.trim())
            .filter { it.isNotEmpty() }
            .joinToString(" | ")
            .take(200)
            .ifEmpty { if (result.timedOut) "命令超时" else "exit=${result.exitCode}" }
        return error(code, "执行失败：$detail")
    }

    private var baseApkCache: String? = null

    private companion object {
        const val MODULE_PACKAGE = "io.github.mangi.eta"
        const val CLI_CLASS = "io.github.mangi.eta.agent.lsp.LspLsposedCli"
        const val LSPCTL = "/data/adb/modules/zygisk_lsposed/lspctl"
        const val LOG_NEWEST_COMMAND = "ls -t /data/adb/lspd/log/modules_*.log 2>/dev/null | head -1"
        val LSP_LOG_PATH = Regex("""/data/adb/lspd/log/modules_[A-Za-z0-9_.:\-]+\.log""")
        const val COMMAND_TIMEOUT_MS = 30_000L
        const val HISTORY_LIMIT = 5
        const val BACKEND_AUTO = "auto"
        const val BACKEND_APP_PROCESS = "app_process"
        const val BACKEND_SQLITE3 = "sqlite3"
        val BACKENDS = setOf(BACKEND_AUTO, BACKEND_APP_PROCESS, BACKEND_SQLITE3)
        val PACKAGE_PATTERN = Regex("[A-Za-z0-9_]+(?:\\.[A-Za-z0-9_]+)+")
    }
}
