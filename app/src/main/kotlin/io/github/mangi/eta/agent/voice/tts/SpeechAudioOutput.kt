package io.github.mangi.eta.agent.voice.tts

import java.io.Closeable

/**
 * PCM 输出端点（自包含版本）。
 *
 * 与 eta-flat 同签名：write 写入一块 PCM、finish 表示流结束、drained 用于判定
 * 「已全部播放完」以便释放音频租约。
 */
internal interface SpeechAudioOutput : Closeable {
    fun write(bytes: ByteArray)
    fun finish()
    fun drained(): Boolean
}
