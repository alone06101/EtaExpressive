package io.github.mangi.eta.agent.lsp

import org.json.JSONObject

/**
 * `lspctl status` 文本的纯解析层（无 Android 依赖，可单测）。
 *
 * 真实输出样例（2026-12-30，LSPosed 2.2.3 (7995)）：
 *
 *   LSPosed 2.2.3 (7995)
 *   API: 102
 *   Developer mode: yes
 *   Safe mode: no
 *   System server: connected
 *   Hook debug: enabled
 *   Modules: 31 installed, 31 enabled user states
 */
object LspLsposedStatus {
    private val MODULES_LINE = Regex("""Modules:\s*(\d+)\s+installed,\s*(\d+)\s+enabled""")

    fun parseCliStatus(text: String): JSONObject {
        val payload = JSONObject()
        val lines = text.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.toList()
        lines.firstOrNull { it.startsWith("LSPosed ") }?.let { payload.put("version", it) }
        lines.firstOrNull { it.startsWith("API:") }
            ?.substringAfter("API:")
            ?.trim()
            ?.toIntOrNull()
            ?.let { payload.put("api", it) }
        lines.firstOrNull { it.startsWith("Developer mode:") }
            ?.substringAfter(":")
            ?.trim()
            ?.let { payload.put("developerMode", it.equals("yes", ignoreCase = true)) }
        lines.firstOrNull { it.startsWith("Safe mode:") }
            ?.substringAfter(":")
            ?.trim()
            ?.let { payload.put("safeMode", it.equals("yes", ignoreCase = true)) }
        lines.firstOrNull { it.startsWith("System server:") }
            ?.substringAfter(":")
            ?.trim()
            ?.let { payload.put("systemServer", it) }
        lines.firstOrNull { it.startsWith("Hook debug:") }
            ?.substringAfter(":")
            ?.trim()
            ?.let { payload.put("hookDebug", it.equals("enabled", ignoreCase = true)) }
        MODULES_LINE.find(text)?.let { match ->
            payload.put("modulesInstalled", match.groupValues[1].toInt())
            payload.put("modulesEnabledStates", match.groupValues[2].toInt())
        }
        return payload
    }
}
