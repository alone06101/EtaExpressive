package io.github.mangi.eta.hook.system

import io.github.mangi.eta.config.PowerAssistantTarget
import io.github.mangi.eta.core.ModuleConfig

internal data class AssistantBinding(
    val target: PowerAssistantTarget,
    val packageName: String,
    val componentName: String,
    val displayName: String,
)

internal fun extractPackageFromComponent(component: String?): String? =
    normalizeComponentName(component)?.substringBefore('/')

/**
 * 启用自动接管默认助理且目标为非系统默认时，拦截 HyperOS/超级小爱把
 * `assistant` / `voice_interaction_service` 改回小爱的写入，直接改写为当前托管目标组件。
 */
internal fun rewriteManagedAssistantSettingIfOverwritten(
    autoConfigEnabled: Boolean,
    target: PowerAssistantTarget,
    key: String?,
    value: String?,
): String? {
    if (!shouldConfigureAssistant(autoConfigEnabled, target)) return null
    if (key != ModuleConfig.SECURE_ASSISTANT &&
        key != ModuleConfig.SECURE_VOICE_INTERACTION_SERVICE
    ) {
        return null
    }
    val binding = assistantBindingFor(target) ?: return null
    if (isSameComponentName(binding.componentName, value)) return null
    if (extractPackageFromComponent(value) != ModuleConfig.XIAOAI_PACKAGE) return null
    return binding.shortComponentName
}

internal fun assistantBindingFor(target: PowerAssistantTarget): AssistantBinding? = when (target) {
    PowerAssistantTarget.OEM -> null
    PowerAssistantTarget.GEMINI -> AssistantBinding(
        target = target,
        packageName = ModuleConfig.GOOGLE_PACKAGE,
        componentName = ModuleConfig.GOOGLE_ASSISTANT_COMPONENT,
        displayName = "Gemini",
    )
    PowerAssistantTarget.ETA -> AssistantBinding(
        target = target,
        packageName = ModuleConfig.ETA_PACKAGE,
        componentName = ModuleConfig.ETA_VOICE_INTERACTION_COMPONENT,
        displayName = "Eta",
    )
}

internal fun shouldConfigureAssistant(
    autoConfigEnabled: Boolean,
    target: PowerAssistantTarget,
): Boolean = autoConfigEnabled && target != PowerAssistantTarget.OEM

internal enum class AssistantSelectionAction {
    NONE,
    CONFIGURE_MANAGED,
    RESTORE_OEM,
}

internal fun assistantSelectionAction(
    autoConfigEnabled: Boolean,
    target: PowerAssistantTarget,
): AssistantSelectionAction = when {
    target == PowerAssistantTarget.OEM -> AssistantSelectionAction.RESTORE_OEM
    shouldConfigureAssistant(autoConfigEnabled, target) ->
        AssistantSelectionAction.CONFIGURE_MANAGED
    else -> AssistantSelectionAction.NONE
}

internal fun isAssistantConfigurationCurrent(
    autoConfigEnabled: Boolean,
    expectedTarget: PowerAssistantTarget,
    currentTarget: PowerAssistantTarget,
): Boolean = shouldConfigureAssistant(autoConfigEnabled, currentTarget) &&
    expectedTarget == currentTarget

/** 把 pkg/.Cls 展开成 pkg/pkg.Cls；没有类名时原样返回。 */
internal fun normalizeComponentName(component: String?): String? {
    val raw = component?.trim().orEmpty()
    if (raw.isEmpty()) return null
    val pkg = raw.substringBefore('/')
    if (pkg.isEmpty()) return null
    val cls = raw.substringAfter('/', "")
    if (cls.isEmpty()) return raw
    return pkg + "/" + (if (cls.startsWith(".")) pkg + cls else cls)
}

/** 两个组件名是否指向同一组件：先展开再比较，忽略大小写。 */
internal fun isSameComponentName(a: String?, b: String?): Boolean {
    val left = normalizeComponentName(a) ?: return false
    val right = normalizeComponentName(b) ?: return false
    return left.equals(right, ignoreCase = true)
}

/** 写入 Settings.Secure 时使用缩写形式 pkg/.Cls。 */
internal val AssistantBinding.shortComponentName: String
    get() {
        val pkg = componentName.substringBefore('/')
        val cls = componentName.substringAfter('/', "")
        if (pkg.isEmpty() || cls.isEmpty()) return componentName
        val full = if (cls.startsWith(".")) pkg + cls else cls
        return if (full.startsWith(pkg + ".")) pkg + "/." + full.removePrefix(pkg + ".")
        else pkg + "/" + full
    }
