package io.github.mangi.eta.hook.dynamic

import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule
import io.github.mangi.eta.core.HookInstallation
import io.github.mangi.eta.core.HookRegistrar
import io.github.mangi.eta.core.HookSupport
import io.github.mangi.eta.core.ModuleLogger
import org.json.JSONArray
import org.json.JSONObject
import org.luaj.vm2.LuaTable
import org.luaj.vm2.LuaValue
import org.luaj.vm2.Varargs
import org.luaj.vm2.lib.OneArgFunction
import org.luaj.vm2.lib.VarArgFunction
import org.luaj.vm2.lib.jse.CoerceJavaToLua
import org.luaj.vm2.lib.jse.CoerceLuaToJava
import org.luaj.vm2.lib.jse.JsePlatform
import java.lang.reflect.Method

/**
 * Lua 动态脚本（LuaHook 风格）：`hook { class=..., method=..., params={...}, before=..., after=... }`。
 *
 * 脚本存于 `Prefs.Keys.DYNAMIC_HOOK_SCRIPTS`（JSON：`{"scripts":[{pkg,name,code,enabled}]}`），
 * 目标进程启动/热重载时由 LuaJ 解释执行；`it` 表包含 thisObject / args / result，
 * after 回调返回值非 nil 时替换原返回值。脚本异常只记日志，不影响规则与内置 hook。
 */
internal data class DynamicHookScript(
    val pkg: String,
    val name: String,
    val code: String,
    val enabled: Boolean = true,
    /** 脚本语言：`lua`（默认，LuaJ）或 `js`（Rhino）。 */
    val lang: String = "lua",
)

internal object DynamicHookScriptParser {
    fun parse(raw: String): List<DynamicHookScript> {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return emptyList()
        val array = if (trimmed.startsWith("{")) {
            runCatching { JSONObject(trimmed).optJSONArray("scripts") }.getOrNull()
        } else {
            runCatching { JSONArray(trimmed) }.getOrNull()
        } ?: return emptyList()
        val scripts = mutableListOf<DynamicHookScript>()
        for (i in 0 until array.length()) {
            val obj = array.optJSONObject(i) ?: continue
            val pkg = obj.optString("pkg").trim()
            val code = obj.optString("code")
            if (pkg.isEmpty() || code.isBlank()) continue
            scripts += DynamicHookScript(
                pkg = pkg,
                name = obj.optString("name").trim().ifEmpty { "script" },
                code = code,
                enabled = obj.optBoolean("enabled", true),
                lang = obj.optString("lang").trim().lowercase().ifEmpty { "lua" },
            )
        }
        return scripts
    }
}

internal object DynamicHookScripts {
    fun scriptsForPackage(scripts: List<DynamicHookScript>, packageName: String): List<DynamicHookScript> =
        scripts.filter { it.pkg == packageName && it.enabled }

    fun matchesProcess(processName: String?, scripts: List<DynamicHookScript>): Boolean {
        if (processName.isNullOrBlank()) return false
        return scripts.any { script ->
            script.enabled && (processName == script.pkg || processName.startsWith(script.pkg + ":"))
        }
    }

    fun install(
        module: XposedModule,
        rootLogger: ModuleLogger,
        classLoader: ClassLoader,
        packageName: String,
        scripts: List<DynamicHookScript>,
        generation: Int = 0,
    ): HookInstallation {
        val registrar = HookRegistrar(module, rootLogger, "Script")
        return registrar.install {
            val mine = scriptsForPackage(scripts, packageName)
            if (mine.isEmpty()) return@install
            val logger = registrar.logger
            var hookSeq = 0
            var methodSeq = 0

            fun log(prefix: String, message: String) = logger.info("$prefix$message")

            val globals = runCatching { JsePlatform.standardGlobals() }.getOrElse { error ->
                logger.warn("Lua 引擎初始化失败: ${error.javaClass.simpleName}: ${error.message}")
                null
            }
            if (globals != null) runCatching {
            globals.set("log", object : VarArgFunction() {
                override fun invoke(args: Varargs): Varargs {
                    val text = buildString {
                        for (i in 1..args.narg()) {
                            if (isNotEmpty()) append(' ')
                            append(args.arg(i).tojstring())
                        }
                    }
                    logger.info("Lua: $text")
                    return LuaValue.NIL
                }
            })
            globals.set("print", globals.get("log"))
            globals.set("findClass", object : OneArgFunction() {
                override fun call(arg: LuaValue): LuaValue {
                    val clazz = HookSupport.findClassOrNull(classLoader, arg.tojstring())
                    return if (clazz == null) LuaValue.NIL else CoerceJavaToLua.coerce(clazz)
                }
            })
            val lpparam = LuaTable()
            lpparam.set("packageName", packageName)
            lpparam.set("classLoader", CoerceJavaToLua.coerce(classLoader))
            globals.set("lpparam", lpparam)

            globals.set("hook", object : OneArgFunction() {
                override fun call(table: LuaValue): LuaValue {
                    if (!table.istable()) {
                        logger.warn("Lua hook: 参数必须是 table")
                        return LuaValue.NIL
                    }
                    val t = table.checktable()
                    val className = t.get("class").tojstring()
                    val methodName = t.get("method").tojstring()
                    if (className.isBlank() || methodName.isBlank()) {
                        logger.warn("Lua hook: class/method 不能为空")
                        return LuaValue.NIL
                    }
                    val params = mutableListOf<String>()
                    val paramsTable = t.get("params")
                    if (paramsTable.istable()) {
                        val pt = paramsTable.checktable()
                        for (i in 1..pt.length()) {
                            val item = pt.get(i)
                            params += if (item.isstring()) item.tojstring() else item.tojstring()
                        }
                    }
                    val before = t.get("before").takeIf { it.isfunction() }
                    val after = t.get("after").takeIf { it.isfunction() }
                    val replaceFn = t.get("replace").takeIf { it.isfunction() }
                    val clazz = HookSupport.findClassOrNull(classLoader, className)
                    if (clazz == null) {
                        logger.warn("Lua hook: 找不到类 $className")
                        return LuaValue.NIL
                    }
                    val targets = runCatching {
                        clazz.declaredMethods.filter { method ->
                            method.name == methodName &&
                                (params.isEmpty() || method.parameterTypes.map { it.name } == params)
                        }
                    }.getOrDefault(emptyList())
                    if (targets.isEmpty()) {
                        logger.warn("Lua hook: 找不到方法 $methodName(${params.joinToString(",")})")
                        return LuaValue.NIL
                    }
                    val seq = hookSeq++
                    targets.forEachIndexed { idx, method ->
                        val id = "script.g$generation.h$seq.m$idx"
                        registrar.intercept(id, method, "Lua $className.$methodName") { chain ->
                            val it = buildParamTable(chain)
                            try {
                                if (replaceFn != null) {
                                    val replaced = replaceFn.call(it)
                                    coerceBack(replaced, method)
                                } else {
                                before?.call(it)
                                val result = chain.proceed()
                                it.set("result", if (result == null) LuaValue.NIL else CoerceJavaToLua.coerce(result))
                                val returned = after?.call(it) ?: LuaValue.NIL
                                if (!returned.isnil()) {
                                    coerceBack(returned, method)
                                } else {
                                    result
                                }
                                }
                            } catch (error: Throwable) {
                                logger.warn("Lua hook 执行异常: ${error.javaClass.simpleName}: ${error.message}")
                                chain.proceed()
                            }
                        }
                        methodSeq++
                    }
                    log("Lua 脚本已装 hook：", "$className.$methodName（${targets.size} 个重载）")
                    return LuaValue.NIL
                }
            })
            globals.set("replace", globals.get("hook"))

            // hookAll：和 hook 一样，只是不传 params（按方法名命中所有重载）。
            globals.set("hookAll", object : OneArgFunction() {
                override fun call(table: LuaValue): LuaValue {
                    if (!table.istable()) return LuaValue.NIL
                    val src = table.checktable()
                    val copy = LuaTable()
                    var key: LuaValue = LuaValue.NIL
                    while (true) {
                        val entry = src.next(key)
                        val nextKey = entry.arg1()
                        if (nextKey.isnil()) break
                        if (nextKey.tojstring() != "params") copy.set(nextKey, entry.arg(2))
                        key = nextKey
                    }
                    return globals.get("hook").call(copy)
                }
            })
            // imports：把 Java 类按简单名挂到全局（供 Lua 用 Facade 调用）。
            globals.set("imports", object : VarArgFunction() {
                override fun invoke(args: Varargs): Varargs {
                    for (i in 1..args.narg()) {
                        val full = args.arg(i).tojstring()
                        val simple = full.substringAfterLast('.')
                        val clazz = HookSupport.findClassOrNull(classLoader, full)
                        if (clazz == null) {
                            logger.warn("Lua imports: 找不到类 $full")
                            continue
                        }
                        runCatching { globals.set(simple, CoerceJavaToLua.coerce(clazz)) }
                            .onFailure { logger.warn("Lua imports: 挂载 $full 失败") }
                    }
                    return LuaValue.NIL
                }
            })

            // hookctor：Hook 构造方法（params 省略则命中所有重载）。
            globals.set("hookctor", object : OneArgFunction() {
                override fun call(table: LuaValue): LuaValue {
                    if (!table.istable()) return LuaValue.NIL
                    val t = table.checktable()
                    val className = t.get("class").tojstring()
                    val params = mutableListOf<String>()
                    val paramsTable = t.get("params")
                    if (paramsTable.istable()) {
                        val pt = paramsTable.checktable()
                        for (i in 1..pt.length()) params += pt.get(i).tojstring()
                    }
                    val before = t.get("before").takeIf { it.isfunction() }
                    val after = t.get("after").takeIf { it.isfunction() }
                    val clazz = HookSupport.findClassOrNull(classLoader, className)
                    if (clazz == null) {
                        logger.warn("Lua hookctor: 找不到类 $className")
                        return LuaValue.NIL
                    }
                    val ctors: List<java.lang.reflect.Constructor<*>> = runCatching {
                        clazz.declaredConstructors.filter { ctor ->
                            params.isEmpty() || ctor.parameterTypes.map { it.name } == params
                        }
                    }.getOrDefault(emptyList())
                    if (ctors.isEmpty()) {
                        logger.warn("Lua hookctor: 找不到构造方法 $className(${params.joinToString(",")})")
                        return LuaValue.NIL
                    }
                    val seq = hookSeq++
                    ctors.forEachIndexed { idx, ctor ->
                        registrar.intercept(
                            "script.g$generation.ctor$seq.m$idx",
                            ctor,
                            "Lua <init> $className(${params.joinToString(",")})",
                        ) { chain ->
                            val paramTable = buildParamTable(chain)
                            try {
                                before?.call(paramTable)
                                val result = chain.proceed()
                                after?.call(paramTable)
                                result
                            } catch (error: Throwable) {
                                logger.warn("Lua hookctor 执行异常: ${error.javaClass.simpleName}: ${error.message}")
                                chain.proceed()
                            }
                        }
                    }
                    logger.info("Lua 脚本已装 hookctor：$className（${ctors.size} 个重载）")
                    return LuaValue.NIL
                }
            })
            }.onFailure { error -> logger.warn("Lua 桥初始化失败: ${error.javaClass.simpleName}: ${error.message}") }

            val luaHookSeq = java.util.concurrent.atomic.AtomicInteger(0)
            val luaMethodSeq = java.util.concurrent.atomic.AtomicInteger(0)

            mine.forEachIndexed { index, script ->
                if (script.lang == "js") {
                    runCatching {
                        DynamicHookJs.run(
                            code = script.code,
                            name = script.name,
                            classLoader = classLoader,
                            packageName = packageName,
                            registrar = registrar,
                            logger = logger,
                            generation = generation,
                            hookSeq = luaHookSeq,
                            methodSeq = luaMethodSeq,
                        )
                    }.onFailure { error ->
                        logger.warn("JS 脚本 ${script.name} 执行失败: ${error.javaClass.simpleName}: ${error.message}")
                    }
                    return@forEachIndexed
                }
                val luaGlobals = globals
                if (luaGlobals == null) {
                    logger.warn("Lua 引擎不可用，跳过脚本 ${script.name}")
                    return@forEachIndexed
                }
                val chunk = runCatching { luaGlobals.load(script.code, script.name) }.getOrNull()
                if (chunk == null) {
                    logger.warn("Lua 脚本 ${script.name} load 失败")
                    return@forEachIndexed
                }
                runCatching { chunk.call() }.onFailure { error ->
                    logger.warn("Lua 脚本 ${script.name} 执行失败: ${error.javaClass.simpleName}: ${error.message}")
                }
            }
        }
    }

    private fun buildParamTable(chain: XposedInterface.Chain): LuaTable {
        val it = LuaTable()
        it.set("thisObject", chain.thisObject?.let { obj -> CoerceJavaToLua.coerce(obj) } ?: LuaValue.NIL)
        val args = LuaTable()
        val list = chain.args
        for (i in list.indices) {
            val value = list[i]
            args.set(i + 1, if (value == null) LuaValue.NIL else CoerceJavaToLua.coerce(value))
        }
        it.set("args", args)
        return it
    }

    /** Lua 返回值按方法返回类型转回 Java；类型不匹配时退回原结果由调用方处理。 */
    private fun coerceBack(value: LuaValue, method: Method): Any? {
        val returnType = method.returnType
        return runCatching { CoerceLuaToJava.coerce(value, returnType) }.getOrNull()
    }
}
