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

    /** 每条规则在当前进程的命中计数；用于「安装了但没生效」的诊断（首次命中 + 每 100 次打一条日志）。 */
    private val hitCounts = ConcurrentHashMap<String, AtomicInteger>()

    private fun noteHit(logger: ModuleLogger, key: String, description: String) {
        val count = hitCounts.computeIfAbsent(key) { AtomicInteger() }.incrementAndGet()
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

    fun install(
        module: XposedModule,
        rootLogger: ModuleLogger,
        classLoader: ClassLoader,
        packageName: String,
        rules: List<DynamicHookRule>,
        generation: Int = 0,
    ): HookInstallation {
        val hooks = HookRegistrar(module, rootLogger, "Dynamic")
        return hooks.install {
            rulesForPackage(rules, packageName).forEachIndexed { index, rule ->
                val description = "${rule.className}.${rule.method} -> ${rule.action.wire}"
                val id = "dynamic.g$generation.rule$index"
                val clazz = HookSupport.findClassOrNull(classLoader, rule.className)
                if (clazz == null) {
                    hooks.missing(id, description, "未找到类 ${rule.className}")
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
                            noteHit(hooks.logger, "$description#m$methodIndex", description)
                            val args = chain.args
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
                    ) {
                        noteHit(hooks.logger, "$description#m$methodIndex", description)
                        when (rule.action) {
                            DynamicHookAction.RETURN_TRUE -> true
                            DynamicHookAction.RETURN_FALSE -> false
                            DynamicHookAction.RETURN_NULL -> null
                            DynamicHookAction.RETURN_CONST ->
                                DynamicHookValueCoercer.coerce(rule.value, method.returnType.name)
                            DynamicHookAction.REMAP_FIELD -> null
                            DynamicHookAction.REMAP_ARG -> null
                        }
                    }
                }
            }
        }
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
