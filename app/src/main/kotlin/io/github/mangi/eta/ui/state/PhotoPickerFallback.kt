package io.github.mangi.eta.ui.state

import io.github.mangi.eta.core.AndroidAgentLogger
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow

/**
 * 系统照片选择器（Photo Picker）失效时的回退通道。
 *
 * Android 13+ 的照片选择器在部分 ROM 上会交出读不到的 content://media/picker/... URI
 * （选完返回成功，打开时却抛 SecurityException 或解码失败）。这类 URI 是系统给的，
 * 用户无从判断问题出在自己选的图还是系统组件，只会看到「读取图片失败」。
 *
 * 做法：附件读取失败时先问 [requestFallback]，命中就发事件；
 * 输入区订阅 [fallbackRequests] 后提示用户，改用文档选择器重新取图。
 *
 * 只对系统选择器 URI 触发：用户自己从文件管理器选的 URI 读不到时，仍是普通错误提示。
 */
internal object PhotoPickerFallback {

    private val mutableRequests = MutableSharedFlow<Unit>(extraBufferCapacity = 1)

    /** 输入区订阅：收到即应提示用户改用文档选择器。 */
    val fallbackRequests: SharedFlow<Unit> = mutableRequests.asSharedFlow()

    /**
     * 是否为系统照片选择器给的 URI。
     *
     * 形态：content://media/picker/ID/media/N，或 content://AUTHORITY.media/picker_get_content/...
     */
    internal fun isSystemPickerUri(rawUri: String): Boolean {
        val normalized = rawUri.trim().lowercase()
        if (!normalized.startsWith("content://")) return false
        val afterScheme = normalized.removePrefix("content://")
        val authority = afterScheme.substringBefore('/')
        val path = "/" + afterScheme.substringAfter('/', "")
        return (authority == "media" || authority.endsWith(".media")) &&
            (path.startsWith("/picker/") || path.startsWith("/picker_get_content/"))
    }

    /**
     * 读图失败时调用。返回 true 表示已转为回退流程，调用方不要再弹普通错误。
     *
     * 没有订阅者时返回 false：避免在无人接收的界面里把错误吞掉。
     */
    internal fun requestFallback(rawUri: String): Boolean {
        if (!isSystemPickerUri(rawUri)) return false
        if (mutableRequests.subscriptionCount.value == 0) return false
        val emitted = mutableRequests.tryEmit(Unit)
        if (emitted) {
            AndroidAgentLogger.warn("photo picker fallback requested for unreadable system picker uri")
        }
        return emitted
    }
}
