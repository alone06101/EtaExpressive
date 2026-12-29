package io.github.mangi.eta.hook.dynamic

import io.github.mangi.eta.core.HookRegistrar
import io.github.mangi.eta.core.HookSupport
import io.github.mangi.eta.core.ModuleLogger
import org.mozilla.javascript.BaseFunction
import org.mozilla.javascript.Context
import org.mozilla.javascript.Function
import org.mozilla.javascript.Scriptable
import org.mozilla.javascript.ScriptableObject
import org.mozilla.javascript.Undefined
import java.util.concurrent.atomic.AtomicInteger

/**
 * JS 版动态脚本（纯 JVM 的 Rhino 引擎，不依赖 native 库，所以能在目标应用进程里跑）。
 *
 * 语法：`hook({class:"t4", method:"e", params:["android.content.Context"],
 * before:function(it){...}, after:function(it){ return 9223372036854775807 }})`
 * `it` 含 thisObject / args / result；after 返回值非 undefined 时替换原返回值。
 * 全局可用 `log` / `print` / `findClass` / `lpparam`。
 */
internal object DynamicHookJs {

    fun run(
        code: String,
        name: String,
        classLoader: ClassLoader,
        packageName: String,
        registrar: HookRegistrar,
        logger: ModuleLogger,
        generation: Int,
        hookSeq: AtomicInteger,
        methodSeq: AtomicInteger,
    ) {
        val cx = Context.enter()
        try {
            cx.optimizationLevel = -1
            cx.languageVersion = Context.VERSION_ES6
            val scope = cx.initSafeStandardObjects()

            fun put(name: String, value: Any?) {
                ScriptableObject.putProperty(scope, name, value)
            }

            val logFn = object : BaseFunction() {
                override fun call(cx: Context?, scope: Scriptable?, thisObj: Scriptable?, args: Array<Any?>?): Any? {
                    val text = (args ?: emptyArray()).joinToString(" ") { Context.toString(it) }
                    logger.info("JS: $text")
                    return Undefined.instance
                }
            }
            put("log", logFn)
            put("print", logFn)
            put("findClass", object : BaseFunction() {
                override fun call(cx: Context?, scope: Scriptable?, thisObj: Scriptable?, args: Array<Any?>?): Any? {
                    val clazz = HookSupport.findClassOrNull(classLoader, Context.toString(args?.getOrNull(0)))
                    return if (clazz == null) null else thisObjOr(cx, scope, clazz)
                }
            })
            val param = cx.newObject(scope)
            ScriptableObject.putProperty(param, "packageName", packageName)
            ScriptableObject.putProperty(param, "classLoader", Context.javaToJS(classLoader, scope))
            put("lpparam", param)

            put("hookAll", object : BaseFunction() {
                override fun call(cx: Context?, scope: Scriptable?, thisObj: Scriptable?, args: Array<Any?>?): Any? {
                    val src = args?.getOrNull(0) as? Scriptable ?: return Undefined.instance
                    val copy = cx!!.newObject(scope)
                    for (id in src.ids) {
                        val key = id.toString()
                        if (key == "params") continue
                        ScriptableObject.putProperty(copy, key, ScriptableObject.getProperty(src, key))
                    }
                    return (ScriptableObject.getProperty(scope ?: copy, "hook") as? Function)
                        ?.call(cx, scope, thisObj, arrayOf(copy))
                }
            })
            put("imports", object : BaseFunction() {
                override fun call(cx: Context?, scope: Scriptable?, thisObj: Scriptable?, args: Array<Any?>?): Any? {
                    for (arg in args ?: emptyArray()) {
                        val full = Context.toString(arg)
                        val simple = full.substringAfterLast('.')
                        val clazz = HookSupport.findClassOrNull(classLoader, full)
                        if (clazz == null) {
                            logger.warn("JS imports: 找不到类 $full")
                            continue
                        }
                        val target = scope ?: thisObj
                        if (target != null) {
                            ScriptableObject.putProperty(target, simple, Context.javaToJS(clazz, scope))
                        }
                    }
                    return Undefined.instance
                }
            })
            put("hookctor", object : BaseFunction() {
                override fun call(cx: Context?, scope: Scriptable?, thisObj: Scriptable?, args: Array<Any?>?): Any? {
                    val obj = args?.getOrNull(0) as? Scriptable ?: run {
                        logger.warn("JS hookctor: 参数必须是对象")
                        return Undefined.instance
                    }
                    val classProp = ScriptableObject.getProperty(obj, "class")
                    if (classProp === Scriptable.NOT_FOUND) {
                        logger.warn("JS hookctor: class 不能为空")
                        return Undefined.instance
                    }
                    val className = Context.toString(classProp)
                    val params = mutableListOf<String>()
                    val paramsValue = ScriptableObject.getProperty(obj, "params")
                    if (paramsValue is Scriptable) {
                        val length = Context.toNumber(ScriptableObject.getProperty(paramsValue, "length")).toInt()
                        for (i in 0 until length) {
                            val item = ScriptableObject.getProperty(paramsValue, i)
                            if (item === Scriptable.NOT_FOUND || item == null) continue
                            params += Context.toString(item)
                        }
                    }
                    val before = (ScriptableObject.getProperty(obj, "before") as? Function)
                        ?.takeIf { it !== Scriptable.NOT_FOUND }
                    val after = (ScriptableObject.getProperty(obj, "after") as? Function)
                        ?.takeIf { it !== Scriptable.NOT_FOUND }
                    val clazz = HookSupport.findClassOrNull(classLoader, className)
                    if (clazz == null) {
                        logger.warn("JS hookctor: 找不到类 $className")
                        return Undefined.instance
                    }
                    val ctors = clazz.declaredConstructors.filter { ctor ->
                        params.isEmpty() || ctor.parameterTypes.map { it.name } == params
                    }
                    if (ctors.isEmpty()) {
                        logger.warn("JS hookctor: 找不到构造方法 $className(${params.joinToString(",")})")
                        return Undefined.instance
                    }
                    val seq = hookSeq.incrementAndGet()
                    ctors.forEachIndexed { idx, ctor ->
                        val id = "js.g$generation.ctor$seq.m$idx"
                        registrar.intercept(id, ctor, "JS <init> $className") { chain ->
                            val ctx = Context.enter()
                            try {
                                val holder = ctx.newObject(scope)
                                ScriptableObject.putProperty(
                                    holder, "thisObject",
                                    chain.thisObject?.let { Context.javaToJS(it, scope) } ?: null,
                                )
                                val chainArgs = chain.args
                                val jsArgs = arrayOfNulls<Any?>(chainArgs.size)
                                for (i in chainArgs.indices) {
                                    jsArgs[i] = chainArgs[i]?.let { Context.javaToJS(it, scope) }
                                }
                                ScriptableObject.putProperty(holder, "args", ctx.newArray(scope, jsArgs))
                                before?.call(ctx, scope, scope, arrayOf(holder))
                                val result = chain.proceed()
                                after?.call(ctx, scope, scope, arrayOf(holder))
                                result
                            } catch (error: Throwable) {
                                logger.warn("JS hookctor 执行异常: ${error.javaClass.simpleName}: ${error.message}")
                                chain.proceed()
                            } finally {
                                Context.exit()
                            }
                        }
                        methodSeq.incrementAndGet()
                    }
                    logger.info("JS 脚本已装 hookctor：$className（${ctors.size} 个重载）")
                    return Undefined.instance
                }
            })
            put("replace", object : BaseFunction() {
                override fun call(cx: Context?, scope: Scriptable?, thisObj: Scriptable?, args: Array<Any?>?): Any? {
                    val hookFn = ScriptableObject.getProperty(scope ?: thisObj ?: return Undefined.instance, "hook") as? Function
                        ?: return Undefined.instance
                    return hookFn.call(cx, scope, thisObj, args)
                }
            })
            put("hook", object : BaseFunction() {
                override fun call(cx: Context?, scope: Scriptable?, thisObj: Scriptable?, args: Array<Any?>?): Any? {
                    val obj = args?.getOrNull(0) as? Scriptable ?: run {
                        logger.warn("JS hook: 参数必须是对象")
                        return Undefined.instance
                    }
                    val classProp = ScriptableObject.getProperty(obj, "class")
                    val methodProp = ScriptableObject.getProperty(obj, "method")
                    if (classProp === Scriptable.NOT_FOUND || methodProp === Scriptable.NOT_FOUND) {
                        logger.warn("JS hook: class/method 不能为空")
                        return Undefined.instance
                    }
                    val className = Context.toString(classProp)
                    val methodName = Context.toString(methodProp)
                    if (className.isBlank() || className == "undefined" ||
                        methodName.isBlank() || methodName == "undefined"
                    ) {
                        logger.warn("JS hook: class/method 不能为空")
                        return Undefined.instance
                    }
                    val params = mutableListOf<String>()
                    val paramsValue = ScriptableObject.getProperty(obj, "params")
                    if (paramsValue is Scriptable) {
                        val length = Context.toNumber(ScriptableObject.getProperty(paramsValue, "length")).toInt()
                        for (i in 0 until length) {
                            val item = ScriptableObject.getProperty(paramsValue, i)
                            if (item === Scriptable.NOT_FOUND || item == null) continue
                            params += Context.toString(item)
                        }
                    }
                    val before = (ScriptableObject.getProperty(obj, "before") as? Function)
                        ?.takeIf { it !== Scriptable.NOT_FOUND }
                    val after = (ScriptableObject.getProperty(obj, "after") as? Function)
                        ?.takeIf { it !== Scriptable.NOT_FOUND }
                    val replaceFn = (ScriptableObject.getProperty(obj, "replace") as? Function)
                        ?.takeIf { it !== Scriptable.NOT_FOUND }
                    val clazz = HookSupport.findClassOrNull(classLoader, className)
                    if (clazz == null) {
                        logger.warn("JS hook: 找不到类 $className")
                        return Undefined.instance
                    }
                    val targets = runCatching {
                        clazz.declaredMethods.filter { method ->
                            method.name == methodName &&
                                (params.isEmpty() || method.parameterTypes.map { it.name } == params)
                        }
                    }.getOrDefault(emptyList())
                    if (targets.isEmpty()) {
                        logger.warn("JS hook: 找不到方法 $methodName(${params.joinToString(",")})")
                        return Undefined.instance
                    }
                    val seq = hookSeq.incrementAndGet()
                    targets.forEachIndexed { idx, method ->
                        val id = "js.g$generation.h$seq.m$idx"
                        registrar.intercept(id, method, "JS $className.$methodName") { chain ->
                            val ctx = Context.enter()
                            try {
                                val holder = ctx.newObject(scope)
                                ScriptableObject.putProperty(
                                    holder, "thisObject",
                                    chain.thisObject?.let { Context.javaToJS(it, scope) } ?: null,
                                )
                                val chainArgs = chain.args
                                val jsArgs = arrayOfNulls<Any?>(chainArgs.size)
                                for (i in chainArgs.indices) {
                                    jsArgs[i] = chainArgs[i]?.let { Context.javaToJS(it, scope) }
                                }
                                ScriptableObject.putProperty(holder, "args", ctx.newArray(scope, jsArgs))
                                if (replaceFn != null) {
                                    val replaced = replaceFn.call(ctx, scope, scope, arrayOf(holder))
                                    if (replaced != null && replaced !== Undefined.instance) {
                                        runCatching { Context.jsToJava(replaced, method.returnType) }.getOrNull()
                                    } else {
                                        null
                                    }
                                } else {
                                if (before != null) before.call(ctx, scope, scope, arrayOf(holder))
                                val result = chain.proceed()
                                ScriptableObject.putProperty(
                                    holder, "result",
                                    result?.let { Context.javaToJS(it, scope) } ?: null,
                                )
                                val returned = after?.call(ctx, scope, scope, arrayOf(holder))
                                if (returned != null && returned !== Undefined.instance && returned.toString() != "undefined") {
                                    runCatching { Context.jsToJava(returned, method.returnType) }.getOrNull() ?: result
                                } else {
                                    result
                                }
                                }
                            } catch (error: Throwable) {
                                logger.warn("JS hook 执行异常: ${error.javaClass.simpleName}: ${error.message}")
                                chain.proceed()
                            } finally {
                                Context.exit()
                            }
                        }
                        methodSeq.incrementAndGet()
                    }
                    logger.info("JS 脚本已装 hook：$className.$methodName（${targets.size} 个重载）")
                    return Undefined.instance
                }
            })

            runCatching { cx.evaluateString(scope, code, name, 1, null) }
                .onFailure { error ->
                    logger.warn("JS 脚本 $name 执行失败: ${error.javaClass.simpleName}: ${error.message}")
                }
        } finally {
            Context.exit()
        }
    }

    private fun thisObjOr(cx: Context?, scope: Scriptable?, value: Any): Any =
        if (cx != null) Context.javaToJS(value, scope) else value
}
