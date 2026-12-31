package io.github.mangi.eta.agent.model

import io.github.mangi.eta.agent.tool.AgentToolCapabilities
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * lsp_hook 的 schema 闸门：模型只能按 enum 里声明的 action 调进来。
 *
 * 447 的真机实测抓到的洞——`AgentLspHookTools.lspHook` 已经接了 `status` / `logs` / `hook_log`，
 * 但目录里的 enum 还停在 14 个旧值，工具层先以 `INVALID_ARGUMENT: arguments.action 不在允许值集合中`
 * 把调用挡死，日志回证这条链路在 App 内根本走不到。这里把 enum 清单与 `when` 分支钉在一起，
 * 以后新增 action 漏改 schema 会先红在单测上。
 */
class AgentLspHookSchemaTest {
    @Test fun lspHookSchemaAdvertisesTheReadOnlyLogActions() {
        val declared = enumValues(function(deviceTools(), "lsp_hook"))
        assertEquals(
            setOf(
                "status", "logs", "hook_log",
                "scope_list", "scope_add", "scope_remove", "scope_request",
                "rules_get", "rules_set", "rules_add", "rules_remove", "rules_validate",
                "rules_restore", "scripts_get", "scripts_set", "scripts_remove",
                "upgrade_check", "restart_app",
            ),
            declared,
        )
    }

    @Test fun lspHookSchemaDeclaresTheLogLineBound() {
        val properties = parameters(function(deviceTools(), "lsp_hook"))
        val lines = properties.optJSONObject("lines")
        assertTrue("lines 参数缺失", lines != null)
        assertEquals("integer", lines!!.getString("type"))
        assertEquals(20, lines.getInt("minimum"))
        assertEquals(2000, lines.getInt("maximum"))
        assertTrue(lines.getString("description").contains("hook_log"))
    }

    @Test fun lspHookDescriptionMentionsTheReadOnlyProbes() {
        val description = function(deviceTools(), "lsp_hook").getString("description")
        assertTrue(description.contains("hook_log"))
        assertTrue(description.contains("status"))
    }

    @Test fun lspHookSchemaAdvertisesTheScopeWriteBackends() {
        val backend = parameters(function(deviceTools(), "lsp_hook")).optJSONObject("backend")
        assertTrue("backend 参数缺失", backend != null)
        assertEquals("string", backend!!.getString("type"))
        val arr = backend.getJSONArray("enum")
        assertEquals(
            setOf("auto", "app_process", "sqlite3"),
            (0 until arr.length()).map { arr.getString(it) }.toSet(),
        )
        assertTrue(backend.getString("description").contains("sqlite3"))
    }

    private fun deviceTools(): JSONArray = AgentToolCatalog.build(
        terminalTools = false,
        browserTools = false,
        screenTools = false,
        deviceTools = true,
        personalTools = false,
        extensionsTools = false,
        capabilities = AgentToolCapabilities(rootAvailable = true, lsposedAvailable = true),
        openedToolGroups = setOf(AgentToolGroups.DEVICE_GROUP.id),
    )

    private fun function(tools: JSONArray, name: String): JSONObject {
        for (index in 0 until tools.length()) {
            val fn = tools.optJSONObject(index)?.optJSONObject("function") ?: continue
            if (fn.optString("name") == name) return fn
        }
        throw AssertionError("目录里没有 " + name)
    }

    private fun parameters(fn: JSONObject): JSONObject = fn.getJSONObject("parameters").getJSONObject("properties")

    private fun enumValues(fn: JSONObject): Set<String> {
        val arr = parameters(fn).getJSONObject("action").getJSONArray("enum")
        return (0 until arr.length()).map { arr.getString(it) }.toSet()
    }
}
