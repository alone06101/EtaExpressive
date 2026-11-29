package io.github.mangi.eta.agent.model

import androidx.annotation.StringRes
import io.github.mangi.eta.R

/**
 * 按任务收窄可用工具的档位。
 *
 * 目的只有一个：省 token。工具 schema 会整段进请求，工具越多数越多；
 * 纯聊天时根本不需要终端与设备工具，却要为它们的 schema 付费。
 *
 * 语义边界：这里**只收窄**，不放宽。用户在设置里关掉的工具，选任何档位都不会被打开。
 */
internal enum class AgentToolProfile(
    val wireValue: String,
    @StringRes val labelRes: Int,
) {
    /** 全部工具：等价于不启用本功能。 */
    ALL("all", R.string.tool_profile_all),

    /** 纯聊天：不带任何本地工具。 */
    CHAT("chat", R.string.tool_profile_chat),

    /** 代码排障：终端、文件与浏览器。 */
    CODE("code", R.string.tool_profile_code),

    /** 手机操作：屏幕、设备与个人数据。 */
    PHONE("phone", R.string.tool_profile_phone),
    ;

    /** 该档位允许的工具域。 */
    data class Narrowing(
        val terminalTools: Boolean,
        val browserTools: Boolean,
        val screenTools: Boolean,
        val deviceTools: Boolean,
        val personalTools: Boolean,
    )

    val narrowing: Narrowing
        get() = when (this) {
            ALL -> Narrowing(true, true, true, true, true)
            CHAT -> Narrowing(false, false, false, false, false)
            // 代码排障要读文件、跑命令、查网页，但不该动屏幕与个人数据。
            CODE -> Narrowing(true, true, false, false, false)
            // 手机操作要点屏幕、读设备状态、查联系人相册；终端留给代码档。
            PHONE -> Narrowing(false, true, true, true, true)
        }

    companion object {
        fun fromWireValue(value: String?): AgentToolProfile =
            entries.firstOrNull { it.wireValue == value } ?: ALL
    }
}
