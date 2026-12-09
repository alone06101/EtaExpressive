package io.github.mangi.eta.agent.plugin.model

import androidx.compose.runtime.Immutable

/**
 * 插件可申请的宿主权限枚举。
 *
 * 权限名称与 manifest.json 中的 `permissions` 数组保持一一对应。
 */
internal enum class PluginPermission(
    val key: String,
    val label: String,
    val description: String,
    val isSensitive: Boolean = false,
) {
    STORAGE(
        key = "storage",
        label = "持久化键值存储",
        description = "在插件隔离空间内保存配置与状态（上限 256 KB）",
    ),
    FS(
        key = "fs",
        label = "插件私有文件",
        description = "仅限读写插件自己目录内的文件，无法访问其他目录",
    ),
    NETWORK(
        key = "network",
        label = "访问公网接口",
        description = "允许向互联网 HTTPS/HTTP 服务发起请求",
    ),
    NETWORK_LOCAL(
        key = "network.local",
        label = "访问本机与局域网",
        description = "允许请求 127.0.0.1 / PRoot 本地服务与局域网设备",
        isSensitive = true,
    ),
    TOOLS_REGISTER(
        key = "tools.register",
        label = "向模型注册工具",
        description = "为 AI 增加可调用的本地插件工具",
    ),
    CLIPBOARD(
        key = "clipboard",
        label = "读取剪贴板",
        description = "在触发插件动作时读取当前剪贴板文本",
        isSensitive = true,
    ),
    CHAT_READ(
        key = "chat.read",
        label = "读取消息内容",
        description = "读取当前输入框草稿或选中的消息正文",
        isSensitive = true,
    ),
    OVERLAY(
        key = "overlay",
        label = "悬浮窗展示",
        description = "在其他应用上层显示桌宠或插件悬浮窗",
        isSensitive = true,
    ),
    AUTH(
        key = "auth",
        label = "复用网页登录态",
        description = "在内置浏览器登录后，把该站点的 Cookie 交给插件复用",
        isSensitive = true,
    );

    companion object {
        private val byKey = entries.associateBy(PluginPermission::key)

        fun fromKey(key: String): PluginPermission? = byKey[key.trim()]
    }
}

internal enum class PluginSurface(val key: String, val label: String) {
    COMPOSER_ACTIONS("composer_actions", "输入框快捷胶囊"),
    MESSAGE_ACTIONS("message_actions", "消息长按菜单"),
    PANELS("panels", "独立原生面板"),
    OVERLAY("overlay", "悬浮窗"),
}

@Immutable
internal data class PluginStaticEffect(
    val type: String,
    val text: String = "",
    val target: String = "",
)

@Immutable
internal data class PluginActionContribution(
    val id: String,
    val label: String,
    val icon: String? = null,
    val effect: PluginStaticEffect? = null,
)

@Immutable
internal data class PluginPanelContribution(
    val id: String,
    val title: String,
    val icon: String? = null,
    val viewPath: String? = null,
)

@Immutable
internal data class PluginOverlayContribution(
    val enabled: Boolean = false,
    val width: Int = 200,
    val height: Int = 260,
    val draggable: Boolean = true,
    val clickThrough: Boolean = false,
)

@Immutable
internal data class PluginContributes(
    val composerActions: List<PluginActionContribution> = emptyList(),
    val messageActions: List<PluginActionContribution> = emptyList(),
    val panels: List<PluginPanelContribution> = emptyList(),
    val overlay: PluginOverlayContribution? = null,
)

@Immutable
/**
 * 插件声明的网页登录态需求。
 *
 * 当前只支持 type = "web_login"：用户在内置浏览器登录后，插件可用该站点的 Cookie
 * 请求需要登录的接口。其它 type 一律在解析阶段拒绝，而不是装上去之后静默不生效。
 */
/** 插件鉴权方式。目前只实现网页登录；token 类留作扩展位。 */
internal enum class PluginAuthType(val key: String) {
    WEB_LOGIN("web_login"),
    TOKEN("token");

    companion object {
        fun fromKey(raw: String): PluginAuthType? =
            entries.firstOrNull { it.key == raw.trim().lowercase() }
    }
}

/**
 * token 鉴权的输入项声明（例如 GitHub 的 Personal Access Token）。
 *
 * secret=true 时界面用密码框，且不回声到日志。
 */
internal data class PluginAuthField(
    val key: String,
    val label: String,
    val placeholder: String = "",
    val secret: Boolean = false,
    val required: Boolean = false,
)

internal data class PluginAuthSpec(
    val type: String,
    val loginUrl: String,
    val cookieDomains: List<String> = emptyList(),
    val desktopMode: Boolean = false,
    val hint: String = "",
    /**
     * 判定「真的登录了」的 Cookie 键名（例如 Pixiv 的 PHPSESSID）。
     *
     * 只看「有没有 Cookie」会把游客态误判为已登录：很多站点未登录也会下发
     * 语言、地区之类的 Cookie。声明了这个键就要求它出现在 Cookie 里。
     */
    val checkCookie: String? = null,
    /** type=token 时的输入项；web_login 下为空。 */
    val fields: List<PluginAuthField> = emptyList(),
)

internal data class PluginManifest(
    val schemaVersion: Int,
    val id: String,
    val name: String,
    val description: String,
    val version: String,
    val author: String,
    val entry: String? = null,
    val permissions: Set<PluginPermission> = emptySet(),
    val contributes: PluginContributes = PluginContributes(),
    /** 声明了就要在 permissions 里带 auth；见 PluginManifestParser 的校验。 */
    val auth: PluginAuthSpec? = null,
)

@Immutable
internal data class PluginToolDeclaration(
    val name: String,
    val description: String,
    val parametersJson: String = "{\"type\":\"object\",\"properties\":{}}",
)

@Immutable
internal data class InstalledPluginRecord(
    val manifest: PluginManifest,
    val enabled: Boolean = true,
    val disabledSurfaces: Set<String> = emptySet(),
    val registeredTools: List<PluginToolDeclaration> = emptyList(),
    val installedAtMs: Long = 0L,
    val source: String = "local",
    val lastError: String? = null,
    val consecutiveFailures: Int = 0,
    val circuitBroken: Boolean = false,
) {
    fun isSurfaceEnabled(surface: PluginSurface): Boolean =
        enabled && surface.key !in disabledSurfaces
}

@Immutable
internal data class PendingPluginInstall(
    val stagingId: String,
    val archivePath: String,
    val manifest: PluginManifest,
    val sourceLabel: String,
    val manifestPreview: String,
    val entryPreview: String,
    val registeredTools: List<PluginToolDeclaration> = emptyList(),
    val createdAtMs: Long = 0L,
)
