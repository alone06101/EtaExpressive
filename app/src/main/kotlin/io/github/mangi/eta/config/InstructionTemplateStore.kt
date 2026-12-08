package io.github.mangi.eta.config

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/**
 * 附加指令模板（指令注入工作台的数据层）。
 *
 * 用途：让用户把「每次都要跟模型说的话」存成模板，按作用域拼进系统提示，
 * 不必每次都打一遍、也不改内置提示词。
 *
 * 作用域：
 *  - [Scope.GLOBAL] 作用于所有会话；
 *  - [Scope.SESSION] 只作用于指定会话（sessionId 非空时生效）。
 *
 * 安全/行为约定：
 *  - 只有 [Template.enabled] 的模板才会被拼接；
 *  - 拼接位置固定在系统提示末尾，不改写内置规则与工具声明；
 *  - 单条上限 [MAX_CONTENT_CHARS]，总量上限 [MAX_TOTAL_CHARS]，避免把上下文塞满。
 */
internal object InstructionTemplateStore {

    private const val PREFS = "instruction_templates"
    private const val KEY = "items"
    private const val MAX_TEMPLATES = 20
    private const val MAX_CONTENT_CHARS = 2_000
    const val MAX_TOTAL_CHARS = 4_000

    enum class Scope { GLOBAL, SESSION }

    data class Template(
        val id: String,
        val title: String,
        val content: String,
        val scope: Scope,
        val sessionId: String,
        val enabled: Boolean,
        val createdAt: Long,
    )

    /** 进程级句柄：提示词构建侧拿不到 Context，靠 [initLocal] 在 Application 启动时注入。 */
    private var prefsHandle: android.content.SharedPreferences? = null

    fun initLocal(context: Context) {
        if (prefsHandle == null) {
            synchronized(this) {
                if (prefsHandle == null) {
                    prefsHandle = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                }
            }
        }
    }

    private fun prefs(context: Context) =
        prefsHandle ?: context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /**
     * 提示词侧入口：不需要 Context。返回本轮要注入的附加指令文本。
     * [sessionId] 为空时只注入全局模板。
     */
    fun composeForSession(sessionId: String?): String {
        val handle = prefsHandle ?: return ""
        val raw = runCatching { handle.getString(KEY, null) }.getOrNull() ?: return ""
        val array = runCatching { JSONArray(raw) }.getOrNull() ?: return ""
        val tokens = ArrayList<String>()
        for (index in 0 until array.length()) {
            val item = array.optJSONObject(index) ?: continue
            if (!item.optBoolean("enabled", true)) continue
            val content = item.optString("content").trim()
            if (content.isEmpty()) continue
            val scope = item.optString("scope")
            if (scope == "SESSION") {
                val target = item.optString("sessionId").trim()
                if (sessionId == null || target.isEmpty() || target != sessionId) continue
            }
            val title = item.optString("title").ifBlank { "附加指令" }
            tokens += "### " + title + "\n" + content
        }
        return joinTemplates(tokens)
    }

    private fun joinTemplates(tokens: List<String>): String {
        if (tokens.isEmpty()) return ""
        val builder = StringBuilder("## 用户附加指令\n")
        for (token in tokens) {
            if (builder.length + token.length > MAX_TOTAL_CHARS) break
            builder.append(token).append('\n')
        }
        return if (builder.length <= "## 用户附加指令\n".length) "" else builder.toString()
    }

    fun list(context: Context): List<Template> {
        val raw = runCatching { prefs(context).getString(KEY, null) }.getOrNull() ?: return emptyList()
        val array = runCatching { JSONArray(raw) }.getOrNull() ?: return emptyList()
        return buildList {
            for (index in 0 until array.length()) {
                val item = array.optJSONObject(index) ?: continue
                val content = item.optString("content")
                if (content.isBlank()) continue
                add(
                    Template(
                        id = item.optString("id").ifBlank { "tpl-" + index },
                        title = item.optString("title").ifBlank { "未命名指令" },
                        content = content,
                        scope = if (item.optString("scope") == "SESSION") Scope.SESSION else Scope.GLOBAL,
                        sessionId = item.optString("sessionId"),
                        enabled = item.optBoolean("enabled", true),
                        createdAt = item.optLong("createdAt", 0L),
                    ),
                )
            }
        }
    }

    fun save(
        context: Context,
        id: String?,
        title: String,
        content: String,
        scope: Scope,
        sessionId: String,
        enabled: Boolean,
    ): Boolean {
        val trimmedContent = content.trim().take(MAX_CONTENT_CHARS)
        if (trimmedContent.isEmpty()) return false
        val current = list(context)
        val existing = id?.let { key -> current.firstOrNull { it.id == key } }
        val template = Template(
            id = existing?.id ?: UUID.randomUUID().toString(),
            title = title.trim().ifEmpty { "未命名指令" }.take(60),
            content = trimmedContent,
            scope = scope,
            sessionId = if (scope == Scope.SESSION) sessionId.trim() else "",
            enabled = enabled,
            createdAt = existing?.createdAt ?: System.currentTimeMillis(),
        )
        val next = current.filterNot { it.id == template.id } + template
        return write(context, next.takeLast(MAX_TEMPLATES))
    }

    fun setEnabled(context: Context, id: String, enabled: Boolean): Boolean =
        write(context, list(context).map { if (it.id == id) it.copy(enabled = enabled) else it })

    fun remove(context: Context, id: String): Boolean =
        write(context, list(context).filterNot { it.id == id })

    /**
     * 组装要拼进系统提示的文本：只取启用的模板，全局的永远进，
     * 会话作用域的仅在 sessionId 匹配时进；总量按 [MAX_TOTAL_CHARS] 截断。
     */
    fun composeFor(context: Context, sessionId: String?): String {
        val enabled = list(context).filter { it.enabled }
        if (enabled.isEmpty()) return ""
        val applicable = enabled.filter { template ->
            template.scope == Scope.GLOBAL ||
                (sessionId != null && template.sessionId.isNotBlank() && template.sessionId == sessionId)
        }
        if (applicable.isEmpty()) return ""
        val builder = StringBuilder()
        builder.append("## 用户附加指令\n")
        for (template in applicable) {
            val block = "### " + template.title + "\n" + template.content + "\n"
            if (builder.length + block.length > MAX_TOTAL_CHARS) break
            builder.append(block)
        }
        return if (builder.length <= "## 用户附加指令\n".length) "" else builder.toString()
    }

    private fun write(context: Context, templates: List<Template>): Boolean = runCatching {
        val array = JSONArray()
        templates.forEach { template ->
            array.put(
                JSONObject()
                    .put("id", template.id)
                    .put("title", template.title)
                    .put("content", template.content)
                    .put("scope", template.scope.name)
                    .put("sessionId", template.sessionId)
                    .put("enabled", template.enabled)
                    .put("createdAt", template.createdAt),
            )
        }
        prefs(context).edit().putString(KEY, array.toString()).apply()
        true
    }.getOrDefault(false)
}
