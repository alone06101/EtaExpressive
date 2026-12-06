package io.github.mangi.eta.agent.voice.asr

import android.content.Context
import io.github.mangi.eta.agent.voice.audio.validateSpeechSettings
import io.github.mangi.eta.agent.voice.ui.EtaSpeechPhase
import io.github.mangi.eta.data.repository.SpeechSettingsRepository
import kotlin.coroutines.resume
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine

/**
 * 多云 ASR 的挂载点：把 eta-flat 的 SpeechInputController 适配成与
 * SpeechInputSession.recognize 同形的 suspend 函数。
 *
 * 为什么单独一层而不是直接改 SpeechInputSession：expr 现有两条链路（豆包 Duplex 云识别、
 * 离线 sherpa 语音包）各自持有进程级麦克风互斥锁与熄屏守卫，SpeechInputController 用的是
 * AudioManager 音频租约（SpeechAudioLease），两套机制并存但互不感知。把多云放在独立入口，
 * 现有听写/浮窗行为完全不变，接入方可以按渠道开关逐步灰度。
 *
 * 接入方式（ComposerDictation.start 或 EtaAssistantOverlayService，二选一，不要同时启用）：
 *   if (MultiProviderSpeech.available(context)) {
 *       val heard = MultiProviderSpeech.recognize(
 *           context = context,
 *           onListening = { listening = true },
 *           onText = { next -> transcript = next },
 *           onLevel = { level -> micLevel.value = level },
 *       )
 *       // heard=false 时给 Empty 提示，与现有分支一致
 *   }
 * 前提：调用方必须保证同一时刻只有一条语音链路占麦，否则第二路会在
 * SpeechAudioLease.acquire 处失败，并把错误透出到 state.error。
 */
internal object MultiProviderSpeech {

    /** 单次听写上限：与 flat 的 90s 流式超时相比放宽，仍能兜住静默失败。 */
    private const val RECOGNIZE_TIMEOUT_MS = 120_000L

    /** 当前配置是否真的能跑多云识别（识别开关 + 该渠道凭据齐全 + 端点合法）。 */
    suspend fun available(context: Context): Boolean = runCatching {
        val settings = SpeechSettingsRepository.settings()
        if (!settings.recognitionEnabled) return@runCatching false
        val secrets = SpeechSettingsRepository.credentials(context)
        validateSpeechSettings(settings, secrets, synthesis = false)
        true
    }.getOrDefault(false)

    /**
     * 走多云链路识别一段语音。
     *
     * @return true 表示拿到非空文本；false 表示被取消或结果为空（调用方按 Empty 处理）。
     */
    suspend fun recognize(
        context: Context,
        onListening: suspend () -> Unit,
        onText: suspend (String) -> Unit,
        onLevel: (Float) -> Unit,
        holdToTalk: Boolean = false,
    ): Boolean {
        val appContext = context.applicationContext
        val settings = runCatching { SpeechSettingsRepository.settings() }.getOrNull() ?: return false
        // 控制器在 recognitionEnabled=false 时会静默 return@launch（既不回调 onResult 也不报错），
        // 不在这里先判会让调用方永久挂起。
        if (!settings.recognitionEnabled) return false
        val secrets = runCatching { SpeechSettingsRepository.credentials(appContext) }.getOrNull() ?: return false
        return suspendCancellableCoroutine { continuation ->
            val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
            var settled = false
            fun settle(result: Boolean) {
                if (settled) return
                settled = true
                if (continuation.isActive) continuation.resume(result)
                scope.cancel()
            }
            val controller = SpeechInputController(
                context = appContext,
                scope = scope,
                onResult = { text ->
                    val trimmed = text.trim()
                    if (trimmed.isEmpty()) {
                        settle(false)
                    } else {
                        // 先交付文本再收摊：settle 里的 scope.cancel 不能把 onText 掐掉。
                        scope.launch {
                            onText(trimmed)
                            settle(true)
                        }
                    }
                },
            )
            scope.launch {
                controller.state.collect { state ->
                    if (state.phase == EtaSpeechPhase.LISTENING) onListening()
                    if (state.level > 0f) onLevel(state.level)
                    val error = state.error
                    if (error != null && state.phase == EtaSpeechPhase.IDLE) settle(false)
                }
            }
            controller.start(settings = settings, credentials = secrets, holdToTalk = holdToTalk)
            // 看门狗：录音/识别任一环节静默失败时按「没听到内容」收摊，等价于现有 Empty 提示。
            scope.launch {
                kotlinx.coroutines.delay(RECOGNIZE_TIMEOUT_MS)
                settle(false)
            }
            continuation.invokeOnCancellation {
                runCatching { controller.cancel() }
                scope.cancel()
            }
        }
    }
}
