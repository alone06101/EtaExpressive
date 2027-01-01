package io.github.mangi.eta.hook.dynamic

import org.json.JSONArray
import org.json.JSONObject

/** 动态规则的动作。只看「这个方法的返回值由谁决定」。 */
internal enum class DynamicHookAction(val wire: String) {
    RETURN_TRUE("return_true"),
    RETURN_FALSE("return_false"),
    RETURN_NULL("return_null"),
    RETURN_CONST("return_const"),

    /** 先取原返回值，命中 value 里的 from 常量（`类#静态字段`）就换成 to。 */
    REMAP_FIELD("remap_field"),

    /** 把第 N 个入参从 from 静态字段常量换成 to 后再 proceed。value 形如 `1:p4#e=>p4#f`。 */
    REMAP_ARG("remap_arg"),

    /** 直接返回第 N 个入参（getter 转发常用）。value 是参数下标。 */
    RETURN_ARG("return_arg"),

    /** 返回 this（或静态）上的某个字段值。value 是字段名。 */
    RETURN_FIELD("return_field"),

    /** 取原返回值，对 String 做字面替换。value 形如 `旧串=>新串`。 */
    REPLACE_STRING("replace_string"),

    /** 只观察不拦截：记一次命中后原样 proceed。 */
    OBSERVE("observe"),

    /** 跳过原方法：不调用原实现，直接返回 value（缺省按返回类型给默认值 0/false/null）。 */
    SKIP_ORIGINAL("skip_original"),

    /** 改写入参后继续原方法：value 是 JSON 数组，null=不改、@类#字段=静态字段值、其余按字面量。 */
    REPLACE_ARGS("replace_args"),

    /** 只枚举不挂 hook：把该类的 declaredMethods / declaredFields 写进模块日志，value 可给名字正则过滤。 */
    LOOKUP("lookup");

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
    val enabled: Boolean = true,
    val condition: DynamicHookCondition? = null,
    /** 只在该进程生效：`"pkg:play"` 全名，或 `":play"` 这类以冒号开头的子进程后缀；null 表示该包所有进程。 */
    val process: String? = null,
)

/**
 * 规则触发条件：取第 arg 个实参的 toString()，按 equals / notEquals / matches（正则包含）判断；
 * 多个条件同时给时必须全部成立。
 */
internal data class DynamicHookCondition(
    val argIndex: Int,
    val equals: String? = null,
    val notEquals: String? = null,
    val matches: String? = null,
) {
    private val pattern: Regex? by lazy {
        matches?.let { source -> runCatching { Regex(source) }.getOrNull() }
    }

    fun matches(chainArgs: List<Any?>): Boolean {
        if (equals == null && notEquals == null && matches == null) return true
        val actual = chainArgs.getOrNull(argIndex)?.toString() ?: return false
        if (equals != null && actual != equals) return false
        if (notEquals != null && actual == notEquals) return false
        if (matches != null) {
            val regex = pattern ?: return false
            if (!regex.containsMatchIn(actual)) return false
        }
        return true
    }
}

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

    /** 只解析一条规则（对象或数组首个对象）；`{"rules":[...]}` 包裹或非法条目返回 null。 */
    fun parseSingle(raw: String): DynamicHookRule? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return null
        val obj = runCatching { JSONObject(trimmed) }.getOrNull()
            ?: runCatching { JSONArray(trimmed).optJSONObject(0) }.getOrNull()
            ?: return null
        if (obj.has("rules")) return null
        return parseOne(obj)
    }

    private fun parseOne(obj: JSONObject?): DynamicHookRule? {
        if (obj == null) return null
        val pkg = obj.optString("pkg").trim()
        val className = obj.optString("class").trim()
        val method = obj.optString("method").trim()
        val action = DynamicHookAction.fromWire(obj.optString("action")) ?: return null
        if (pkg.isEmpty() || className.isEmpty()) return null
        if (action == DynamicHookAction.LOOKUP) {
            // lookup 按类工作，method 允许留空或 "*"
            val filter = method.takeIf { it.isNotEmpty() && it != "*" }
            return DynamicHookRule(
                pkg = pkg,
                className = className,
                method = filter ?: "*",
                params = emptyList(),
                action = action,
                value = obj.optString("value").trim().takeIf { it.isNotEmpty() },
                enabled = obj.optBoolean("enabled", true),
                process = obj.optString("process").trim().takeIf { it.isNotEmpty() },
            )
        }
        if (method.isEmpty()) return null
        val params = obj.optJSONArray("params")
        val paramTypes = if (params == null) {
            emptyList()
        } else {
            (0 until params.length()).map { params.optString(it).trim() }.filter { it.isNotEmpty() }
        }
        val value = obj.optString("value").trim().takeIf { it.isNotEmpty() }
        if (action == DynamicHookAction.RETURN_CONST && value == null) return null
        if (action == DynamicHookAction.REMAP_FIELD && value?.contains("=>") != true) return null
        if (action == DynamicHookAction.REMAP_ARG && value?.contains("=>") != true) return null
        if (action == DynamicHookAction.RETURN_ARG && value?.toIntOrNull() == null) return null
        if (action == DynamicHookAction.RETURN_FIELD && value == null) return null
        if (action == DynamicHookAction.REPLACE_STRING && value?.contains("=>") != true) return null
        if (action == DynamicHookAction.REPLACE_ARGS && DynamicHookArgsPatch.parse(value) == null) return null
        val condition = obj.optJSONObject("when")?.let { whenObj ->
            val arg = whenObj.optInt("arg", -1)
            val equals = whenObj.optString("equals").takeIf { it.isNotEmpty() }
            val notEquals = whenObj.optString("notEquals").takeIf { it.isNotEmpty() }
            val matches = whenObj.optString("matches").takeIf { it.isNotEmpty() }
            if (arg >= 0 && (equals != null || notEquals != null || matches != null)) {
                DynamicHookCondition(arg, equals, notEquals, matches)
            } else {
                null
            }
        }
        val process = obj.optString("process").trim().takeIf { it.isNotEmpty() }
        return DynamicHookRule(
            pkg = pkg,
            className = className,
            method = method,
            params = paramTypes,
            action = action,
            value = value,
            enabled = obj.optBoolean("enabled", true),
            condition = condition,
            process = process,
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

/**
 * `replace_args` 的值：JSON 数组，按入参下标逐位覆盖。
 * 元素 `null` 表示该位不改；`"@类#字段"` 表示用该类的静态字段值；其余字符串按字面量（按形参类型 coerce）。
 */
internal data class DynamicHookArgsPatch(val entries: List<Entry>) {
    sealed interface Entry {
        object Keep : Entry
        data class Literal(val text: String) : Entry
        data class StaticField(val className: String, val fieldName: String) : Entry
    }

    companion object {
        fun parse(raw: String?): DynamicHookArgsPatch? {
            if (raw.isNullOrBlank()) return null
            val array = runCatching { JSONArray(raw) }.getOrNull() ?: return null
            if (array.length() == 0) return null
            val entries = (0 until array.length()).map { index ->
                when (val item = array.opt(index)) {
                    null, JSONObject.NULL -> Entry.Keep
                    is String -> parseString(item.trim())
                    else -> Entry.Literal(item.toString())
                }
            }
            if (entries.all { it is Entry.Keep }) return null
            return DynamicHookArgsPatch(entries)
        }

        private fun parseString(text: String): Entry {
            if (text.startsWith("@")) {
                val sharp = text.lastIndexOf('#')
                if (sharp > 1 && sharp < text.length - 1) {
                    return Entry.StaticField(text.substring(1, sharp).trim(), text.substring(sharp + 1).trim())
                }
            }
            return Entry.Literal(text)
        }
    }
}

/** `remap_field` 的值：`fromClass#FIELD=>toClass#FIELD`，两侧都是同类型静态字段。 */
internal data class DynamicHookFieldRemap(
    val fromClass: String,
    val fromField: String,
    val toClass: String,
    val toField: String,
) {
    companion object {
        fun parse(raw: String): DynamicHookFieldRemap? {
            val sides = raw.split("=>")
            if (sides.size != 2) return null
            val from = splitField(sides[0]) ?: return null
            val to = splitField(sides[1]) ?: return null
            return DynamicHookFieldRemap(from.first, from.second, to.first, to.second)
        }

        private fun splitField(side: String): Pair<String, String>? {
            val index = side.lastIndexOf('#')
            if (index <= 0 || index == side.length - 1) return null
            return side.substring(0, index).trim() to side.substring(index + 1).trim()
        }
    }
}

/** `remap_arg` 的值：`<参数下标>:fromClass#FIELD=>toClass#FIELD`。 */
internal data class DynamicHookArgRemap(
    val argIndex: Int,
    val fromClass: String,
    val fromField: String,
    val toClass: String,
    val toField: String,
) {
    companion object {
        fun parse(raw: String): DynamicHookArgRemap? {
            val colon = raw.indexOf(':')
            if (colon <= 0) return null
            val index = raw.substring(0, colon).trim().toIntOrNull() ?: return null
            if (index < 0) return null
            val remap = DynamicHookFieldRemap.parse(raw.substring(colon + 1)) ?: return null
            return DynamicHookArgRemap(index, remap.fromClass, remap.fromField, remap.toClass, remap.toField)
        }
    }
}
