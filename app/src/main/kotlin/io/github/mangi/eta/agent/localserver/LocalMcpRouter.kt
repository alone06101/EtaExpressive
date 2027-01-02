package io.github.mangi.eta.agent.localserver

import android.content.Context
import io.github.mangi.eta.EtaApp
import io.github.mangi.eta.agent.device.BoundedRootCommandExecutor
import io.github.mangi.eta.agent.device.RootAccess
import io.github.mangi.eta.agent.tool.AgentLspHookTools
import io.github.mangi.eta.config.Prefs
import io.github.mangi.eta.core.AndroidAgentLogger
import io.github.mangi.eta.hook.dynamic.DynamicHookAction
import io.github.mangi.eta.hook.dynamic.DynamicHookRuleParser
import org.json.JSONArray
import org.json.JSONObject

/**
 * 最小 MCP 端点（stateless Streamable HTTP，JSON 响应）：`POST /mcp`。
 *
 * 只暴露动态 hook 规则面：`lsp_rules_get` / `lsp_rules_validate` / `lsp_rules_set`。
 * 鉴权沿用 [LocalChatServer] 的 Bearer token（/health 除外）；notifications 通知类请求回 202 空体。
 */
internal object LocalMcpRouter {
    private const val PROTOCOL_VERSION = "2025-03-26"
    private const val HISTORY_LIMIT = 20

    /** 本地服务启动时注入的 Application context；MCP 的 lsp_* 工具复用它跑 root 命令。 */
    @Volatile private var appContext: Context? = null

    fun attach(context: Context) {
        appContext = context.applicationContext
    }

    fun handle(request: LocalHttpRequest): LocalHttpResponse {
        if (request.method != "POST") {
            return LocalHttpResponse(405, body = jsonRpcError(null, -32600, "only POST is supported"))
        }
        val obj = runCatching { JSONObject(request.body) }.getOrNull()
            ?: return LocalHttpResponse(400, body = jsonRpcError(null, -32700, "parse error"))
        val id: Any? = if (obj.has("id") && !obj.isNull("id")) obj.opt("id") else null
        val method = obj.optString("method")
        if (id == null && method.startsWith("notifications/")) {
            return LocalHttpResponse(202, body = "")
        }
        val response = when (method) {
            "initialize" -> result(id, JSONObject()
                .put("protocolVersion", PROTOCOL_VERSION)
                .put("capabilities", JSONObject().put("tools", JSONObject()))
                .put("serverInfo", JSONObject().put("name", "eta-lsp-hook").put("version", "1.0.0")))
            "tools/list" -> result(id, JSONObject().put("tools", tools()))
            "tools/call" -> callTool(id, obj.optJSONObject("params") ?: JSONObject())
            else -> jsonRpcError(id, -32601, "method not found: $method")
        }
        return LocalHttpResponse(200, body = response)
    }

    private fun tools(): JSONArray = JSONArray()
        .put(tool(
            name = "lsp_rules_get",
            description = "读取动态 hook 规则：本地规则 JSON、远端 RemotePreferences 规则 JSON、inSync 与历史快照数。",
            properties = JSONObject(),
        ))
        .put(tool(
            name = "lsp_rules_validate",
            description = "校验规则 JSON（{rules:[...]} 或裸数组）：ruleCount / parsedCount / issues；rules 留空校验当前规则。",
            properties = JSONObject().put(
                "rules",
                JSONObject().put("type", "string").put("description", "要校验的规则 JSON；留空校验当前规则"),
            ),
        ))
        .put(tool(
            name = "lsp_rules_set",
            description = "整组替换动态 hook 规则并推送到 RemotePreferences（先快照旧规则到历史）；目标应用下次启动或 restart_app 生效。",
            properties = JSONObject().put(
                "rules",
                JSONObject().put("type", "string").put("description", "{rules:[{pkg,class,method,action,value?}]} 或裸数组"),
            ),
            required = listOf("rules"),
        ))
        .put(tool(
            name = "lsp_rules_add",
            description = "追加一条动态 hook 规则（单条规则对象）；批量请用 lsp_rules_set。",
            properties = JSONObject().put(
                "rules",
                JSONObject().put("type", "string").put("description", "单条规则对象 {pkg,class,method,action,value?}"),
            ),
            required = listOf("rules"),
        ))
        .put(tool(
            name = "lsp_rules_remove",
            description = "删除一条动态 hook 规则：按 index，或按 package+class+method 定位。",
            properties = JSONObject()
                .put("index", JSONObject().put("type", "integer").put("description", "规则下标（从 0 开始）"))
                .put("package", JSONObject().put("type", "string"))
                .put("class", JSONObject().put("type", "string"))
                .put("method", JSONObject().put("type", "string")),
        ))
        .put(tool(
            name = "lsp_rules_restore",
            description = "把规则回滚到最近一次 rules_set 留下的历史快照。",
            properties = JSONObject(),
        ))
        .put(tool(
            name = "lsp_scripts_get",
            description = "读取动态 hook 脚本（Lua/JS）：本地/远端 JSON、inSync 与脚本摘要。",
            properties = JSONObject(),
        ))
        .put(tool(
            name = "lsp_scripts_set",
            description = "整组替换动态 hook 脚本并推送 RemotePreferences。",
            properties = JSONObject().put(
                "scripts",
                JSONObject().put("type", "string").put("description", "{\"scripts\":[{pkg,name,lang?,code,enabled?}]}"),
            ),
            required = listOf("scripts"),
        ))
        .put(tool(
            name = "lsp_scripts_remove",
            description = "删除一条动态 hook 脚本：按 index 或 name 定位。",
            properties = JSONObject()
                .put("index", JSONObject().put("type", "integer").put("description", "脚本下标（从 0 开始）"))
                .put("name", JSONObject().put("type", "string").put("description", "脚本名")),
        ))
        .put(tool(
            name = "lsp_scope_list",
            description = "列出模块当前在 LSPosed 配置库里的作用域包。",
            properties = JSONObject(),
        ))
        .put(tool(
            name = "lsp_scope_add",
            description = "把目标包加入模块作用域（写 LSPosed 配置库，需重启手机生效）；backend 可选 auto/app_process/sqlite3。",
            properties = JSONObject()
                .put("package", JSONObject().put("type", "string").put("description", "目标应用包名"))
                .put("user_id", JSONObject().put("type", "integer").put("description", "Android 用户 id，默认 0"))
                .put("backend", JSONObject().put("type", "string").put("description", "auto（默认）/ app_process / sqlite3")),
            required = listOf("package"),
        ))
        .put(tool(
            name = "lsp_scope_remove",
            description = "把目标包从模块作用域移除（写 LSPosed 配置库，需重启手机生效）。",
            properties = JSONObject()
                .put("package", JSONObject().put("type", "string").put("description", "目标应用包名"))
                .put("user_id", JSONObject().put("type", "integer").put("description", "Android 用户 id，默认 0"))
                .put("backend", JSONObject().put("type", "string").put("description", "auto（默认）/ app_process / sqlite3")),
            required = listOf("package"),
        ))
        .put(tool(
            name = "lsp_hook_log",
            description = "读最新一份 LSPosed 模块日志，汇总安装与命中事件（lines 默认 400，20..2000）。",
            properties = JSONObject().put(
                "lines",
                JSONObject().put("type", "integer").put("description", "读取行数上限，20..2000，默认 400"),
            ),
        ))
        .put(tool(
            name = "lsp_status",
            description = "只读探测：LSPosed 配置库三表 + lspctl daemon 状态。",
            properties = JSONObject(),
        ))
        .put(tool(
            name = "lsp_restart_app",
            description = "force-stop 并重新拉起目标包，让它用上新规则/脚本。",
            properties = JSONObject().put(
                "package",
                JSONObject().put("type", "string").put("description", "目标应用包名"),
            ),
            required = listOf("package"),
        ))

    private fun tool(
        name: String,
        description: String,
        properties: JSONObject,
        required: List<String> = emptyList(),
    ): JSONObject {
        val schema = JSONObject().put("type", "object").put("properties", properties)
        if (required.isNotEmpty()) schema.put("required", JSONArray(required))
        return JSONObject().put("name", name).put("description", description).put("inputSchema", schema)
    }

    private fun callTool(id: Any?, params: JSONObject): String {
        val name = params.optString("name")
        val args = params.optJSONObject("arguments") ?: JSONObject()
        val payload = when (name) {
            "lsp_rules_get" -> rulesGet()
            "lsp_rules_validate" -> rulesValidate(args)
            "lsp_rules_set" -> rulesSet(args)
            "lsp_rules_add" -> lspHookAction("rules_add", args, "rules")
            "lsp_rules_remove" -> lspHookAction("rules_remove", args, "index", "package", "class", "method")
            "lsp_rules_restore" -> lspHookAction("rules_restore", args)
            "lsp_scripts_get" -> lspHookAction("scripts_get", args)
            "lsp_scripts_set" -> lspHookAction("scripts_set", args, "scripts")
            "lsp_scripts_remove" -> lspHookAction("scripts_remove", args, "index", "name")
            "lsp_scope_list" -> lspHookAction("scope_list", args)
            "lsp_scope_add" -> lspHookAction("scope_add", args, "package", "user_id", "backend")
            "lsp_scope_remove" -> lspHookAction("scope_remove", args, "package", "user_id", "backend")
            "lsp_hook_log" -> lspHookAction("hook_log", args, "lines")
            "lsp_status" -> lspHookAction("status", args)
            "lsp_restart_app" -> lspHookAction("restart_app", args, "package")
            else -> JSONObject().put("ok", false).put("code", "UNKNOWN_TOOL").put("message", "unknown tool: $name")
        }
        return result(id, JSONObject()
            .put("content", JSONArray().put(JSONObject().put("type", "text").put("text", payload.toString())))
            .put("isError", !payload.optBoolean("ok", true)))
    }

    /**
     * 把 MCP 工具转成 lsp_hook 的 action 调用，复用 [AgentLspHookTools] 的同一套实现：
     * 作用域、规则增删回滚、脚本、模块日志都走同一条路径，不重复写一份。
     */
    private fun lspHookAction(action: String, args: JSONObject, vararg keys: String): JSONObject {
        val context = appContext
            ?: return JSONObject().put("ok", false).put("code", "NO_CONTEXT")
                .put("message", "本地服务尚未绑定 Application context")
        val call = JSONObject().put("action", action)
        keys.forEach { key -> if (args.has(key)) call.put(key, args.opt(key)) }
        val content = BoundedRootCommandExecutor(AndroidAgentLogger, rootAvailable = { RootAccess.isGranted })
            .use { executor ->
                AgentLspHookTools(
                    context = context,
                    root = executor,
                    rootAvailable = { RootAccess.isGranted },
                ).execute("lsp_hook", call)?.content
            }
            ?: return JSONObject().put("ok", false).put("code", "TOOL_FAILED").put("message", "lsp_hook 无返回")
        return runCatching { JSONObject(content) }.getOrElse { failure ->
            JSONObject().put("ok", true).put("raw", content)
                .put("note", "非 JSON 输出：${failure.javaClass.simpleName}")
        }
    }

    private fun rulesGet(): JSONObject {
        val local = Prefs.localAgentPreferences()?.getString(Prefs.Keys.DYNAMIC_HOOK_RULES, null)
        val remote = Prefs.remotePreferencesForUi(EtaApp.serviceInstance)
            ?.getString(Prefs.Keys.DYNAMIC_HOOK_RULES, null)
        val history = runCatching {
            JSONArray(Prefs.localAgentPreferences()?.getString(Prefs.Keys.DYNAMIC_HOOK_RULES_HISTORY, null) ?: "[]")
        }.getOrDefault(JSONArray())
        return JSONObject().put("ok", true)
            .put("local", local ?: JSONObject.NULL)
            .put("remote", remote ?: JSONObject.NULL)
            .put("inSync", local != null && local == remote)
            .put("historyCount", history.length())
    }

    private fun rulesValidate(args: JSONObject): JSONObject {
        val raw = args.optString("rules").trim().ifEmpty {
            Prefs.localAgentPreferences()?.getString(Prefs.Keys.DYNAMIC_HOOK_RULES, null).orEmpty()
        }
        if (raw.isBlank()) return JSONObject().put("ok", false).put("code", "INVALID_ARGUMENT").put("message", "没有可校验的规则")
        val array = runCatching { JSONArray(raw) }.getOrNull()
            ?: runCatching { JSONObject(raw).optJSONArray("rules") }.getOrNull()
            ?: return JSONObject().put("ok", false).put("code", "INVALID_RULE").put("message", "JSON 解析失败")
        val issues = JSONArray()
        val parsed = runCatching { DynamicHookRuleParser.parse(raw) }.getOrNull() ?: emptyList()
        for (i in 0 until array.length()) {
            val obj = array.optJSONObject(i) ?: run { issues.put("rules[$i] 不是对象"); continue }
            val action = DynamicHookAction.fromWire(obj.optString("action"))
            if (action == null) issues.put("rules[$i] 未知 action：${obj.optString("action")}")
            if (obj.optString("class").startsWith("defpackage.")) issues.put("rules[$i] 类名带 defpackage. 前缀（应写默认包真实类名）")
            if (action != null && action != DynamicHookAction.RETURN_TRUE &&
                action != DynamicHookAction.RETURN_FALSE && action != DynamicHookAction.RETURN_NULL &&
                action != DynamicHookAction.OBSERVE && action != DynamicHookAction.SKIP_ORIGINAL &&
                action != DynamicHookAction.LOOKUP && obj.optString("value").isBlank()
            ) issues.put("rules[$i] action=${action.wire} 缺 value")
        }
        val seen = mutableSetOf<String>()
        parsed.forEach { r ->
            val key = "${r.pkg}|${r.className}|${r.method}|${r.params.joinToString(",")}"
            if (!seen.add(key)) issues.put("重复规则：$key")
        }
        return JSONObject().put("ok", true)
            .put("ruleCount", array.length())
            .put("parsedCount", parsed.size)
            .put("issues", issues)
    }

    private fun rulesSet(args: JSONObject): JSONObject {
        val raw = args.optString("rules").trim()
        if (raw.isEmpty()) return JSONObject().put("ok", false).put("code", "INVALID_ARGUMENT").put("message", "rules 不能为空")
        val parsed = runCatching { DynamicHookRuleParser.parse(raw) }.getOrNull() ?: emptyList()
        if (parsed.isEmpty()) {
            return JSONObject().put("ok", false).put("code", "INVALID_RULE")
                .put("message", "规则解析失败：需要 {rules:[...]} 或裸数组")
        }
        val prefs = Prefs.localAgentPreferences()
            ?: return JSONObject().put("ok", false).put("code", "PREFS_UNAVAILABLE").put("message", "本地 Agent 配置尚未初始化")
        val previous = prefs.getString(Prefs.Keys.DYNAMIC_HOOK_RULES, null)
        if (!previous.isNullOrBlank() && previous != raw) pushHistory(prefs, previous)
        val committed = runCatching { prefs.edit().putString(Prefs.Keys.DYNAMIC_HOOK_RULES, raw).commit() }.getOrDefault(false)
        if (!committed) return JSONObject().put("ok", false).put("code", "WRITE_FAILED").put("message", "本地规则写入失败")
        runCatching { Prefs.reconcileAgentPreferences(EtaApp.serviceInstance) }
        val remote = Prefs.remotePreferencesForUi(EtaApp.serviceInstance)?.getString(Prefs.Keys.DYNAMIC_HOOK_RULES, null)
        return JSONObject().put("ok", true).put("ruleCount", parsed.size)
            .put("remoteSynced", remote == raw)
    }

    private fun pushHistory(prefs: android.content.SharedPreferences, previous: String) {
        val history = runCatching {
            JSONArray(prefs.getString(Prefs.Keys.DYNAMIC_HOOK_RULES_HISTORY, null) ?: "[]")
        }.getOrDefault(JSONArray())
        history.put(JSONObject().put("ts", System.currentTimeMillis()).put("rules", previous))
        val trimmed = JSONArray()
        val drop = (history.length() - HISTORY_LIMIT).coerceAtLeast(0)
        for (i in drop until history.length()) trimmed.put(history.opt(i))
        prefs.edit().putString(Prefs.Keys.DYNAMIC_HOOK_RULES_HISTORY, trimmed.toString()).apply()
    }

    private fun result(id: Any?, result: JSONObject): String =
        JSONObject().put("jsonrpc", "2.0").put("id", id ?: JSONObject.NULL).put("result", result).toString()

    private fun jsonRpcError(id: Any?, code: Int, message: String): String =
        JSONObject().put("jsonrpc", "2.0").put("id", id ?: JSONObject.NULL)
            .put("error", JSONObject().put("code", code).put("message", message)).toString()
}
