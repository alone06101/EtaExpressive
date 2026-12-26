package io.github.mangi.eta.hook.dynamic

import org.json.JSONArray
import org.json.JSONObject

/** 动态规则的动作。只看「这个方法的返回值由谁决定」。 */
internal enum class DynamicHookAction(val wire: String) {
    RETURN_TRUE("return_true"),
    RETURN_FALSE("return_false"),
    RETURN_NULL("return_null"),
    RETURN_CONST("return_const");

    companion object {
        fun fromWire(value: String): DynamicHookAction? =
            entries.firstOrNull { it.wire == value.trim().lowercase() }
    }
}

/** 一条由 AI（或用户）写入 RemotePreferences 的动态 hook 规则。 */
internal data class DynamicHookRule(
    val pkg: String,
    val className: String,
    val method: String,
    val params: List<String>,
    val action: DynamicHookAction,
    val value: String? = null,
)

internal object DynamicHookRuleParser {
    /** 接受 `{ "rules": [...] }` 或裸数组；空串与空白串视为没有规则。 */
    fun parse(raw: String): List<DynamicHookRule> {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return emptyList()
        val array = if (trimmed.startsWith("{")) {
            runCatching { JSONObject(trimmed).optJSONArray("rules") }.getOrNull()
        } else {
            runCatching { JSONArray(trimmed) }.getOrNull()
        } ?: return emptyList()
        val rules = mutableListOf<DynamicHookRule>()
        for (index in 0 until array.length()) {
            parseOne(array.optJSONObject(index))?.let { rules += it }
        }
        return rules
    }

    private fun parseOne(obj: JSONObject?): DynamicHookRule? {
        if (obj == null) return null
        val pkg = obj.optString("pkg").trim()
        val className = obj.optString("class").trim()
        val method = obj.optString("method").trim()
        val action = DynamicHookAction.fromWire(obj.optString("action")) ?: return null
        if (pkg.isEmpty() || className.isEmpty() || method.isEmpty()) return null
        val params = obj.optJSONArray("params")
        val paramTypes = if (params == null) {
            emptyList()
        } else {
            (0 until params.length()).map { params.optString(it).trim() }.filter { it.isNotEmpty() }
        }
        val value = obj.optString("value").trim().takeIf { it.isNotEmpty() }
        if (action == DynamicHookAction.RETURN_CONST && value == null) return null
        return DynamicHookRule(
            pkg = pkg,
            className = className,
            method = method,
            params = paramTypes,
            action = action,
            value = value,
        )
    }
}

/** 把规则里的字面量按方法返回类型翻译成真实返回值。 */
internal object DynamicHookValueCoercer {
    fun coerce(value: String?, returnTypeName: String?): Any? {
        if (value == null) return null
        val name = returnTypeName?.trim()
        return when (name) {
            "long", "java.lang.Long" -> value.toLongOrNull()
            "int", "java.lang.Integer" -> value.toIntOrNull()
            "short", "java.lang.Short" -> value.toShortOrNull()
            "byte", "java.lang.Byte" -> value.toByteOrNull()
            "double", "java.lang.Double" -> value.toDoubleOrNull()
            "float", "java.lang.Float" -> value.toFloatOrNull()
            "boolean", "java.lang.Boolean" -> value.toBooleanStrictOrNull()
            "char", "java.lang.Character" -> value.firstOrNull()
            null -> value
            else -> value
        }
    }
}
