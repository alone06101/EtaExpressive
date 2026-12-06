package io.github.mangi.eta.agent.voice.ui

/**
 * 语音输入阶段（自包含版本）。
 *
 * eta-flat 把这个 enum 与 Composable 反馈面板放在同一个 EtaSpeechFeedback.kt 里；
 * 这里只搬状态机部分，渲染由 expr 现有语音 UI 负责。
 */
internal enum class EtaSpeechPhase { IDLE, STARTING, LISTENING, RECOGNIZING }

internal data class EtaSpeechState(
    val phase: EtaSpeechPhase = EtaSpeechPhase.IDLE,
    /** 错误文案的资源 id；null 表示没有可展示的错误。 */
    val errorRes: Int? = null,
    val message: String? = null,
    val configureAvailable: Boolean = false,
    val feedbackIsError: Boolean = true,
    /** 用户正按住麦克风说话：松手才结束，界面保持输入栏而不切到语音态。 */
    val holdToTalk: Boolean = false,
) {
    val active: Boolean get() = phase != EtaSpeechPhase.IDLE
    val hasFeedback: Boolean get() = !message.isNullOrBlank() || errorRes != null
}
