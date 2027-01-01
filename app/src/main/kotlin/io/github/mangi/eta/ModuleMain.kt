package io.github.mangi.eta

import android.content.SharedPreferences
import io.github.libxposed.api.XposedModule
import io.github.libxposed.api.XposedInterface.HookHandle
import io.github.libxposed.api.XposedModuleInterface.ModuleLoadedParam
import io.github.libxposed.api.XposedModuleInterface.PackageReadyParam
import io.github.libxposed.api.XposedModuleInterface.SystemServerStartingParam
import io.github.mangi.eta.config.Prefs
import io.github.mangi.eta.core.HookInstallation
import io.github.mangi.eta.core.HookInstallReport
import io.github.mangi.eta.core.ModuleConfig
import io.github.mangi.eta.core.ModuleLogger
import io.github.mangi.eta.core.safeLogType
import io.github.mangi.eta.hook.dynamic.DynamicHookRule
import io.github.mangi.eta.hook.dynamic.DynamicHookRuleParser
import io.github.mangi.eta.hook.dynamic.DynamicHookScript
import io.github.mangi.eta.hook.dynamic.DynamicHookScriptParser
import io.github.mangi.eta.hook.dynamic.DynamicHookScripts
import io.github.mangi.eta.hook.dynamic.DynamicRuleHooks
import io.github.mangi.eta.hook.aimemory.ColorOsMemoryHooks
import io.github.mangi.eta.hook.breeno.BreenoHooks
import io.github.mangi.eta.hook.colordirect.ColorDirectHooks
import io.github.mangi.eta.hook.google.GoogleAppHooks
import io.github.mangi.eta.hook.google.GoogleEligibilityHooks
import io.github.mangi.eta.hook.hyperos.HyperOsLauncherHooks
import io.github.mangi.eta.hook.hyperos.HyperOsScreenSearchHooks
import io.github.mangi.eta.hook.system.SystemServerHooks
import io.github.mangi.eta.hook.system.SystemUiHooks
import io.github.mangi.eta.hook.xiaoai.XiaoAiHooks

class ModuleMain : XposedModule() {

    private val logger = ModuleLogger(this)
    private var currentProcessName: String? = null
    // 保留句柄用于显式 unhook/replace：动态规则热重载要靠它们卸载旧链再装新链。
    private val hookHandles = mutableListOf<HookHandle>()
    private var dynamicHandles: List<HookHandle> = emptyList()
    private var scriptHandles: List<HookHandle> = emptyList()
    private var dynamicPackage: String? = null
    private var dynamicClassLoader: ClassLoader? = null
    private var dynamicListener: SharedPreferences.OnSharedPreferenceChangeListener? = null
    private var startupRetryHandle: HookHandle? = null
    private var dynamicGeneration: Int = 0

    override fun onModuleLoaded(param: ModuleLoadedParam) {
        currentProcessName = param.processName
        // 先挂 remote preferences：动态规则是否覆盖当前进程要读配置才能判断。
        // 调用失败时保留历史默认行为，但必须留下可诊断日志，不能伪装成配置同步正常。
        val remotePreferences = try {
            getRemotePreferences(Prefs.GROUP)
        } catch (exception: Exception) {
            logger.warn("RemotePreferences 不可用，将使用兼容默认值: ${exception.safeLogType()}")
            null
        }
        Prefs.attachRemote(remotePreferences)
        if (!shouldKeepLifecycleCallbacks(param)) {
            detach()
            return
        }
        logger.debug {
            "模块已加载 process=${param.processName}, framework=$frameworkName($frameworkVersionCode), api=$apiVersion"
        }
    }

    override fun onSystemServerStarting(param: SystemServerStartingParam) {
        recordInstallation(SystemServerHooks.install(this, logger, param.classLoader))
    }

    override fun onPackageReady(param: PackageReadyParam) {
        when (param.packageName) {
            in ModuleConfig.XIAOMI_LAUNCHER_PACKAGES -> {
                if (param.isFirstPackage && currentProcessName == param.packageName) {
                    recordInstallation(HyperOsLauncherHooks.install(this, logger, param.classLoader))
                }
            }

            ModuleConfig.SYSTEM_UI_PACKAGE -> {
                if (currentProcessName == ModuleConfig.SYSTEM_UI_PACKAGE) {
                    recordInstallation(SystemUiHooks.install(this, logger, param.classLoader))
                }
            }

            ModuleConfig.GOOGLE_PACKAGE -> {
                if (isCurrentPackageProcess(ModuleConfig.GOOGLE_PACKAGE)) {
                    recordInstallation(
                        HookInstallation.combine(
                            group = "Google",
                            installations = listOf(
                                GoogleEligibilityHooks.install(this, logger, param.classLoader),
                                GoogleAppHooks.install(this, logger, param.classLoader)
                            )
                        )
                    )
                }
            }

            ModuleConfig.COLOR_DIRECT_PACKAGE -> {
                if (isCurrentPackageProcess(ModuleConfig.COLOR_DIRECT_PACKAGE)) {
                    recordInstallation(ColorDirectHooks.install(this, logger, param.classLoader))
                }
            }

            ModuleConfig.BREENO_PACKAGE -> {
                if (isCurrentPackageProcess(ModuleConfig.BREENO_PACKAGE)) {
                    recordInstallation(BreenoHooks.install(this, logger, param.classLoader))
                }
            }

            ModuleConfig.COLOROS_MEMORY_PACKAGE -> {
                if (currentProcessName == ModuleConfig.COLOROS_MEMORY_PACKAGE) {
                    recordInstallation(ColorOsMemoryHooks.install(this, logger, param.classLoader))
                }
            }

            ModuleConfig.XIAOAI_PACKAGE -> {
                if (isCurrentPackageProcess(ModuleConfig.XIAOAI_PACKAGE)) {
                    recordInstallation(HyperOsScreenSearchHooks.install(this, logger, param.classLoader))
                }
                if (isCurrentXiaoAiProcess()) {
                    recordInstallation(
                        XiaoAiHooks.install(
                            module = this,
                            rootLogger = logger,
                            classLoader = param.classLoader,
                            // ToolsBridge 宿主只在主小爱进程 prepare；:core 只装对话 hook。
                            enableToolsBridge = currentProcessName == ModuleConfig.XIAOAI_PACKAGE,
                        )
                    )
                }
            }

            else -> installDynamicHooks(param)
        }
    }

    private fun dynamicRules(): List<DynamicHookRule> =
        DynamicHookRuleParser.parse(Prefs.getString(Prefs.Keys.DYNAMIC_HOOK_RULES, ""))

    /**
     * 动态规则安装（ontPackageReady 的 else 分支）。只有包名被规则命中才装；
     * 装完挂一个 RemotePreferences 监听：规则被改（rules_set 经 XposedService 推送）时
     * 卸载旧链、按新规则重装，不必重启目标应用。
     */
    private fun installDynamicHooks(param: PackageReadyParam) {
        val rules = dynamicRules()
        val scripts = dynamicScripts()
        val ruleHit = DynamicRuleHooks.rulesForProcess(rules, param.packageName, currentProcessName).isNotEmpty()
        val scriptHit = DynamicHookScripts.scriptsForPackage(scripts, param.packageName).isNotEmpty()
        if (!ruleHit && !scriptHit) return
        dynamicPackage = param.packageName
        dynamicClassLoader = param.classLoader
        val installation = reloadDynamicHooks(install = true)
        recordInstallation(installation)
        scheduleStartupRetry(installation.report)
        ensureDynamicRuleListener()
    }

    /**
     * 启动阶段补装：packageReady 时有规则没找到类/方法（missing>0），就挂一次
     * Application.attachBaseContext（Application 创建完成前最后一步）再装一遍，
     * 把晚加载的类补上；补装完立刻卸掉这条临时 hook。
     */
    private fun scheduleStartupRetry(report: HookInstallReport) {
        if (report.missingCount <= 0) return
        if (startupRetryHandle != null) return
        // attachBaseContext 声明在 ContextWrapper（Application 继承它），不在 Application 自己身上；
        // 找不到就退回 Application.onCreate —— 两个都找不到就不补装。
        val attach = runCatching {
            android.content.ContextWrapper::class.java
                .getDeclaredMethod("attachBaseContext", android.content.Context::class.java)
        }.getOrNull() ?: runCatching {
            android.app.Application::class.java.getDeclaredMethod("onCreate")
        }.getOrNull()
        if (attach == null) {
            logger.warn("启动补装：找不到 attachBaseContext/onCreate，跳过")
            return
        }
        logger.scoped("Dynamic").info("启动补装：挂点 ${attach.declaringClass.simpleName}.${attach.name}")
        val handle = runCatching {
            hook(attach)
                .setPriority(io.github.libxposed.api.XposedInterface.PRIORITY_DEFAULT)
                .setExceptionMode(io.github.libxposed.api.XposedInterface.ExceptionMode.PROTECTIVE)
                .setId("eta.dynamic.startup.retry")
                .intercept { chain ->
                    val result = chain.proceed()
                    startupRetryHandle?.let { old -> runCatching { old.unhook() } }
                    startupRetryHandle = null
                    runCatching { reloadDynamicHooks(install = false) }
                        .onFailure { error -> logger.warn("启动阶段补装失败: ${error.javaClass.simpleName}") }
                    result
                }
        }.getOrNull()
        if (handle != null) {
            startupRetryHandle = handle
            logger.scoped("Dynamic").info("启动补装：${report.missingCount} 条规则待 Application 启动时重试")
        }
    }

    private fun dynamicScripts(): List<DynamicHookScript> =
        DynamicHookScriptParser.parse(Prefs.getString(Prefs.Keys.DYNAMIC_HOOK_SCRIPTS, ""))

    private fun ensureDynamicRuleListener() {
        if (dynamicListener != null) return
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (key == null || key == Prefs.Keys.DYNAMIC_HOOK_RULES || key == Prefs.Keys.DYNAMIC_HOOK_SCRIPTS) {
                runCatching { reloadDynamicHooks(install = false) }
                    .onFailure { error -> logger.error("动态规则热重载失败", error) }
            }
        }
        if (Prefs.registerRemoteListener(listener)) {
            dynamicListener = listener
        }
    }

    private fun reloadDynamicHooks(install: Boolean): HookInstallation {
        val packageName = dynamicPackage ?: return emptyDynamicInstallation()
        val classLoader = dynamicClassLoader ?: return emptyDynamicInstallation()
        dynamicHandles.forEach { handle ->
            runCatching { handle.unhook() }
                .onFailure { error -> logger.warn("卸载旧动态 hook 失败: ${error.javaClass.simpleName}") }
        }
        hookHandles.removeAll(dynamicHandles.toSet())
        dynamicHandles = emptyList()
        scriptHandles.forEach { handle -> runCatching { handle.unhook() } }
        hookHandles.removeAll(scriptHandles.toSet())
        scriptHandles = emptyList()
        val rules = dynamicRules()
        val scripts = dynamicScripts()
        if (DynamicRuleHooks.rulesForProcess(rules, packageName, currentProcessName).isNotEmpty() ||
            DynamicHookScripts.scriptsForPackage(scripts, packageName).isNotEmpty()
        ) {
            dynamicGeneration += 1
            if (DynamicHookScripts.scriptsForPackage(scripts, packageName).isNotEmpty()) {
                runCatching {
                    DynamicHookScripts.install(
                        module = this,
                        rootLogger = logger,
                        classLoader = classLoader,
                        packageName = packageName,
                        scripts = scripts,
                        generation = dynamicGeneration,
                    )
                }.onSuccess { scriptInstall ->
                    scriptHandles = scriptInstall.handles
                    hookHandles += scriptInstall.handles
                    logger.scoped(scriptInstall.report.group).info(scriptInstall.report.summary())
                }.onFailure { error ->
                    logger.error("脚本组安装失败（已跳过，不影响规则）", error)
                }
            }
        }
        if (DynamicRuleHooks.rulesForProcess(rules, packageName, currentProcessName).isEmpty()) {
            logger.scoped("Dynamic").info("规则已清空，动态 hook 已全部卸载")
            return emptyDynamicInstallation()
        }
        dynamicGeneration += 1
        val installation = DynamicRuleHooks.install(
            module = this,
            rootLogger = logger,
            classLoader = classLoader,
            packageName = packageName,
            rules = rules,
            generation = dynamicGeneration,
            processName = currentProcessName,
        )
        dynamicHandles = installation.handles
        if (!install) {
            hookHandles += installation.handles
            logger.scoped(installation.report.group).info(installation.report.summary())
        }
        return installation
    }

    private fun emptyDynamicInstallation(): HookInstallation =
        HookInstallation(HookInstallReport("Dynamic", emptyList()), emptyList())

    private fun recordInstallation(installation: HookInstallation) {
        hookHandles += installation.handles
        logger.scoped(installation.report.group).info(installation.report.summary())
    }

    private fun isCurrentPackageProcess(packageName: String): Boolean {
        val processName = currentProcessName ?: return false
        return isPackageProcess(processName, packageName)
    }

    private fun shouldKeepLifecycleCallbacks(param: ModuleLoadedParam): Boolean {
        if (param.isSystemServer) return true
        val processName = param.processName
        return processName in ModuleConfig.XIAOMI_LAUNCHER_PACKAGES ||
            processName == ModuleConfig.SYSTEM_UI_PACKAGE ||
            isPackageProcess(processName, ModuleConfig.GOOGLE_PACKAGE) ||
            isPackageProcess(processName, ModuleConfig.COLOR_DIRECT_PACKAGE) ||
            isPackageProcess(processName, ModuleConfig.BREENO_PACKAGE) ||
            processName == ModuleConfig.COLOROS_MEMORY_PACKAGE ||
            isPackageProcess(processName, ModuleConfig.XIAOAI_PACKAGE) ||
            DynamicRuleHooks.matchesProcess(processName, dynamicRules()) ||
            DynamicHookScripts.matchesProcess(processName, dynamicScripts())
    }

    private fun isCurrentXiaoAiProcess(): Boolean {
        val processName = currentProcessName ?: return false
        return processName == ModuleConfig.XIAOAI_PACKAGE ||
            processName == ModuleConfig.XIAOAI_CORE_PROCESS
    }

    private fun isPackageProcess(processName: String, packageName: String): Boolean =
        processName == packageName || processName.startsWith("$packageName:")
}
