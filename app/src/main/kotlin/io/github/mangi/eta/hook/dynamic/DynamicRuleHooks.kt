package io.github.mangi.eta.hook.dynamic

import io.github.libxposed.api.XposedModule
import io.github.mangi.eta.core.HookInstallation
import io.github.mangi.eta.core.HookRegistrar
import io.github.mangi.eta.core.HookSupport
import io.github.mangi.eta.core.ModuleLogger
import java.lang.reflect.Method
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

/**
 * 动态规则 hook：规则来自 RemotePreferences（key 见 Prefs.Keys.DYNAMIC_HOOK_RULES），
 * 模块进程启动时按包名过滤安装。找不到类 / 方法只记 missing，不影响内置 hook 组。
 */
internal object DynamicRuleHooks {

    private const val HIT_COUNT_LIMIT = 10_000

    /** `replace_args` 的占位符：该位不改 / 静态字段没找到。用引用比较区分，不会和真实入参冲突。 */
    private val KEEP_ARG = Any()
    private val MISSING_FIELD = Any()

    /**
     * `skip_original` 的返回值：给了 value 就按返回类型 coerce（失败退回默认值）；
     * 缺省按返回类型给零值（boolean=false、数值=0、引用类型=null）。
     */
    private fun skipOriginalReturn(value: String?, returnTypeName: String): Any? {
        if (!value.isNullOrBlank()) {
            val coerced = DynamicHookValueCoercer.coerce(value, returnTypeName)
            if (coerced != null) return coerced
        }
        return when (returnTypeName) {
            "boolean" -> false
            "byte" -> 0.toByte()
            "short" -> 0.toShort()
            "int" -> 0
            "long" -> 0L
            "float" -> 0f
            "double" -> 0.0
            "char" -> '\u0000'
            else -> null
        }
    }

    /** `observe` 规则的实参样本（每条最多记 3 种不同组合），用于看清方法实际收到什么。 */
    private val observedArgs = ConcurrentHashMap<String, MutableSet<String>>()

    /** `observe` 的返回值样本（最多 3 种不同结果），便于确认方法返回什么。 */
    private val observedResults = ConcurrentHashMap<String, MutableSet<String>>()

    private fun noteObserveResult(logger: ModuleLogger, key: String, description: String, result: Any?) {
        val seen = observedResults.computeIfAbsent(key) {
            java.util.Collections.synchronizedSet(LinkedHashSet())
        }
        if (seen.size >= 3) return
        val text = (result?.javaClass?.simpleName ?: "null") + "=" + (result?.toString()?.take(40) ?: "null")
        if (seen.add(text)) {
            logger.info("观察 $description 返回样本：$text")
        }
    }

    private fun noteObserve(logger: ModuleLogger, key: String, description: String, args: List<Any?>) {
        val seen = observedArgs.computeIfAbsent(key) {
            java.util.Collections.synchronizedSet(LinkedHashSet())
        }
        if (seen.size >= 3) return
        val signature = args.joinToString(",") { value ->
            val type = value?.javaClass?.simpleName ?: "null"
            val text = value?.toString()?.take(40) ?: "null"
            "$type=$text"
        }
        if (seen.add(signature)) {
            logger.info("观察 $description 实参样本：$signature")
        }
    }

    /** 每条规则在当前进程的命中计数；用于「安装了但没生效」的诊断（首次命中 + 每 100 次打一条日志）。 */
    private val hitCounts = ConcurrentHashMap<String, AtomicInteger>()

    private fun noteHit(logger: ModuleLogger, key: String, description: String) {
        val counter = hitCounts.computeIfAbsent(key) { AtomicInteger() }
        // 高频方法（如 StateFlow.getValue）热路径上不再无休止自增：超过 10000 次后停表。
        if (counter.get() >= HIT_COUNT_LIMIT) return
        val count = counter.incrementAndGet()
        if (count == 1 || count % 100 == 0) {
            logger.info("命中 $description（第 $count 次）")
        }
    }

    /** 当前进程是否被某条动态规则覆盖（`pkg` 或其子进程 `pkg:xxx`）。 */
    fun matchesProcess(processName: String?, rules: List<DynamicHookRule>): Boolean {
        if (processName.isNullOrBlank()) return false
        return rules.any { rule ->
            processName == rule.pkg || processName.startsWith(rule.pkg + ":")
        }
    }

    fun rulesForPackage(rules: List<DynamicHookRule>, packageName: String): List<DynamicHookRule> =
        rules.filter { it.pkg == packageName }

    /** 在包匹配基础上再按 `process` 过滤：null 表示全进程，`:xxx` 表示子进程后缀。 */
    fun rulesForProcess(
        rules: List<DynamicHookRule>,
        packageName: String,
        processName: String?,
    ): List<DynamicHookRule> = rulesForPackage(rules, packageName).filter { rule ->
        val target = rule.process ?: return@filter true
        val current = processName ?: return@filter false
        when {
            target == current -> true
            target.startsWith(":") -> current == packageName + target
            else -> current == target
        }
    }

    fun install(
        module: XposedModule,
        rootLogger: ModuleLogger,
        classLoader: ClassLoader,
        packageName: String,
        rules: List<DynamicHookRule>,
        generation: Int = 0,
        processName: String? = null,
    ): HookInstallation {
        val hooks = HookRegistrar(module, rootLogger, "Dynamic")
        return hooks.install {
            rulesForProcess(rules, packageName, processName).forEachIndexed { index, rule ->
                val description = "${rule.className}.${rule.method} -> ${rule.action.wire}"
                val id = "dynamic.g$generation.rule$index"
                if (!rule.enabled) {
                    hooks.skipped(id, description, "规则已禁用（enabled=false）")
                    return@forEachIndexed
                }
                val clazz = HookSupport.findClassOrNull(classLoader, rule.className)
                if (clazz == null) {
                    hooks.missing(id, description, "未找到类 ${rule.className}")
                    return@forEachIndexed
                }
                if (rule.action == DynamicHookAction.LOOKUP) {
                    val detail = lookupClass(hooks.logger, clazz, rule)
                    hooks.skipped(id, description, detail)
                    return@forEachIndexed
                }
                val targets = runCatching {
                    clazz.declaredMethods.filter { method -> method.name == rule.method && paramMatches(method, rule.params) }
                }.getOrDefault(emptyList())
                if (targets.isEmpty()) {
                    val signature = rule.params.joinToString(", ")
                    hooks.missing(id, description, "未找到方法 ${rule.method}($signature)")
                    return@forEachIndexed
                }
                if (rule.action == DynamicHookAction.SKIP_ORIGINAL) {
                    targets.forEachIndexed { methodIndex, method ->
                        hooks.intercept(
                            id = "$id.m$methodIndex",
                            executable = method,
                            description = "$description (${method.parameterCount} args)",
                        ) { chain ->
                            if (!conditionPasses(rule, chain.args)) return@intercept chain.proceed()
                            noteHit(hooks.logger, "$description#m$methodIndex", description)
                            skipOriginalReturn(rule.value, method.returnType.name)
                        }
                    }
                    return@forEachIndexed
                }
                if (rule.action == DynamicHookAction.REPLACE_ARGS) {
                    val patch = DynamicHookArgsPatch.parse(rule.value)
                    if (patch == null) {
                        hooks.missing(id, description, "replace_args 需要 JSON 数组，如 [\"@类#字段\", null, \"字面量\"]")
                        return@forEachIndexed
                    }
                    val resolved = patch.entries.map { entry ->
                        when (entry) {
                            DynamicHookArgsPatch.Entry.Keep -> KEEP_ARG
                            is DynamicHookArgsPatch.Entry.Literal -> entry.text
                            is DynamicHookArgsPatch.Entry.StaticField ->
                                staticFieldValue(classLoader, entry.className, entry.fieldName) ?: MISSING_FIELD
                        }
                    }
                    if (resolved.any { it === MISSING_FIELD }) {
                        hooks.missing(id, description, "未找到静态字段 ${rule.value}")
                        return@forEachIndexed
                    }
                    targets.forEachIndexed { methodIndex, method ->
                        hooks.intercept(
                            id = "$id.m$methodIndex",
                            executable = method,
                            description = "$description (${method.parameterCount} args)",
                        ) { chain ->
                            val args = chain.args
                            if (!conditionPasses(rule, args)) return@intercept chain.proceed()
                            noteHit(hooks.logger, "$description#m$methodIndex", description)
                            val patched = args.toMutableList()
                            var changed = false
                            resolved.forEachIndexed { argIndex, value ->
                                if (value === KEEP_ARG || argIndex >= patched.size) return@forEachIndexed
                                val typed = if (value is String) {
                                    DynamicHookValueCoercer.coerce(value, method.parameterTypes.getOrNull(argIndex)?.name)
                                } else {
                                    value
                                }
                                patched[argIndex] = typed
                                changed = true
                            }
                            if (changed) chain.proceed(patched.toTypedArray()) else chain.proceed()
                        }
                    }
                    return@forEachIndexed
                }
                if (rule.action == DynamicHookAction.REMAP_ARG) {
                    val remap = DynamicHookArgRemap.parse(rule.value.orEmpty())
                    val fromValue = remap?.let { staticFieldValue(classLoader, it.fromClass, it.fromField) }
                    val toValue = remap?.let { staticFieldValue(classLoader, it.toClass, it.toField) }
                    if (remap == null || fromValue == null || toValue == null) {
                        hooks.missing(id, description, "未找到静态字段 ${rule.value}")
                        return@forEachIndexed
                    }
                    targets.forEachIndexed { methodIndex, method ->
                        hooks.intercept(
                            id = "$id.m$methodIndex",
                            executable = method,
                            description = "$description (${method.parameterCount} args)",
                        ) { chain ->
                            val args = chain.args
                            if (!conditionPasses(rule, args)) return@intercept chain.proceed()
                            noteHit(hooks.logger, "$description#m$methodIndex", description)
                            val index = remap.argIndex
                            if (index >= args.size || args[index] != fromValue) {
                                chain.proceed()
                            } else {
                                val patched = args.toMutableList()
                                patched[index] = toValue
                                chain.proceed(patched.toTypedArray())
                            }
                        }
                    }
                    return@forEachIndexed
                }
                if (rule.action == DynamicHookAction.REMAP_FIELD) {
                    val remap = DynamicHookFieldRemap.parse(rule.value.orEmpty())
                    val fromValue = remap?.let { staticFieldValue(classLoader, it.fromClass, it.fromField) }
                    val toValue = remap?.let { staticFieldValue(classLoader, it.toClass, it.toField) }
                    if (remap == null || fromValue == null || toValue == null) {
                        hooks.missing(id, description, "未找到静态字段 ${rule.value}")
                        return@forEachIndexed
                    }
                    targets.forEachIndexed { methodIndex, method ->
                        hooks.intercept(
                            id = "$id.m$methodIndex",
                            executable = method,
                            description = "$description (${method.parameterCount} args)",
                        ) { chain ->
                            if (!conditionPasses(rule, chain.args)) return@intercept chain.proceed()
                            noteHit(hooks.logger, "$description#m$methodIndex", description)
                            val original = chain.proceed()
                            if (original != null && original == fromValue) toValue else original
                        }
                    }
                    return@forEachIndexed
                }
                targets.forEachIndexed { methodIndex, method ->
                    hooks.intercept(
                        id = "$id.m$methodIndex",
                        executable = method,
                        description = "$description (${method.parameterCount} args)",
                    ) { chain ->
                        if (!conditionPasses(rule, chain.args)) return@intercept chain.proceed()
                        noteHit(hooks.logger, "$description#m$methodIndex", description)
                        when (rule.action) {
                            DynamicHookAction.RETURN_TRUE -> true
                            DynamicHookAction.RETURN_FALSE -> false
                            DynamicHookAction.RETURN_NULL -> null
                            DynamicHookAction.RETURN_CONST ->
                                DynamicHookValueCoercer.coerce(rule.value, method.returnType.name)
                            DynamicHookAction.RETURN_ARG ->
                                chain.args.getOrNull(rule.value?.toIntOrNull() ?: -1)
                            DynamicHookAction.RETURN_FIELD ->
                                readField(chain, method.declaringClass, rule.value.orEmpty())
                            DynamicHookAction.REPLACE_STRING -> {
                                val original = chain.proceed()
                                replaceLiteral(original, rule.value.orEmpty())
                            }
                            DynamicHookAction.OBSERVE -> {
                                val key = "$description#m$methodIndex"
                                noteObserve(hooks.logger, key, description, chain.args)
                                val result = chain.proceed()
                                noteObserveResult(hooks.logger, key, description, result)
                                result
                            }
                            DynamicHookAction.REMAP_FIELD -> null
                            DynamicHookAction.REMAP_ARG -> null
                            DynamicHookAction.SKIP_ORIGINAL -> null
                            DynamicHookAction.REPLACE_ARGS -> null
                            DynamicHookAction.LOOKUP -> null
                        }
                    }
                }
            }
        }
    }


    /** `lookup`：把类的 declaredMethods / declaredFields 写进模块日志（限 120 行），不挂 hook。 */
    private fun lookupClass(
        logger: ModuleLogger,
        clazz: Class<*>,
        rule: DynamicHookRule,
    ): String {
        val pattern = rule.value?.takeIf { it.isNotBlank() }?.let { raw ->
            runCatching { Regex(raw) }.getOrNull()
        }
        fun keep(name: String): Boolean = pattern == null || pattern.containsMatchIn(name)
        val methods = runCatching { clazz.declaredMethods.toList() }.getOrDefault(emptyList())
            .filter { keep(it.name) }
            .sortedWith(compareBy({ it.name }, { it.parameterCount }))
            .take(80)
        val fields = runCatching { clazz.declaredFields.toList() }.getOrDefault(emptyList())
            .filter { keep(it.name) }
            .sortedBy { it.name }
            .take(40)
        logger.info("lookup ${clazz.name}: methods=${methods.size} fields=${fields.size} filter=${rule.value ?: "*"}")
        methods.forEach { method ->
            logger.info(
                "  m ${method.name}(${method.parameterTypes.joinToString(",") { it.name }}) -> ${method.returnType.name}",
            )
        }
        fields.forEach { field -> logger.info("  f ${field.type.name} ${field.name}") }
        return "lookup 已输出 ${methods.size} 个方法 / ${fields.size} 个字段到模块日志"
    }

    private fun conditionPasses(rule: DynamicHookRule, args: List<Any?>): Boolean =
        rule.condition?.matches(args) ?: true

    /** `replace_string` 的 `旧=>新` 字面替换；返回值不是 String 时原样返回。 */
    private fun replaceLiteral(original: Any?, spec: String): Any? {
        if (original !is String) return original
        val index = spec.indexOf("=>")
        if (index < 0) return original
        val from = spec.substring(0, index)
        val to = spec.substring(index + 2)
        if (from.isEmpty()) return original
        return original.replace(from, to)
    }

    /** `return_field`：优先读 this 的实例字段，读不到再按静态字段读。 */
    private fun readField(chain: io.github.libxposed.api.XposedInterface.Chain, declaring: Class<*>, name: String): Any? {
        if (name.isBlank()) return null
        val target = chain.thisObject
        val candidates = listOfNotNull(target?.javaClass, declaring)
        for (clazz in candidates) {
            val field = runCatching { clazz.getDeclaredField(name).apply { isAccessible = true } }.getOrNull() ?: continue
            val receiver = if (java.lang.reflect.Modifier.isStatic(field.modifiers)) null else target
            if (!java.lang.reflect.Modifier.isStatic(field.modifiers) && receiver == null) continue
            runCatching { field.get(receiver) }.getOrNull()?.let { return it }
            if (field.type.isPrimitive) return runCatching { field.get(receiver) }.getOrNull()
        }
        return null
    }

    private fun paramMatches(method: Method, params: List<String>): Boolean =
        params.isEmpty() || method.parameterTypes.map { it.name } == params

    private fun staticFieldValue(classLoader: ClassLoader, className: String, fieldName: String): Any? {
        val clazz = HookSupport.findClassOrNull(classLoader, className) ?: return null
        return runCatching {
            clazz.getDeclaredField(fieldName).apply { isAccessible = true }.get(null)
        }.getOrNull()
    }
}
