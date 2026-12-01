package io.github.mangi.eta.core

/**
 * 崩溃快照用的「当前场景」：页面名/会话 id/当前 run 等短标签。
 *
 * 只保存最后一次写入的短字符串，不做持久化、不参与业务判断；
 * 崩溃时由 AppFileLogger 读出，和栈、最近日志一起落盘。
 */
internal object Diagnostics {
    private const val MAX_LENGTH = 160
    @Volatile private var scene: String = "-"

    fun updateScene(value: String?) {
        val trimmed = value?.trim().orEmpty()
        scene = when {
            trimmed.isEmpty() -> "-"
            trimmed.length > MAX_LENGTH -> trimmed.substring(0, MAX_LENGTH)
            else -> trimmed
        }
    }

    fun currentScene(): String = scene
}
