package io.github.mangi.eta.ui.screens.voice

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.mangi.eta.agent.voice.audio.validateSpeechSettings
import io.github.mangi.eta.agent.voice.SpeechInputSession
import io.github.mangi.eta.data.model.AsrProvider
import io.github.mangi.eta.data.model.SpeechCredentialField
import io.github.mangi.eta.data.model.SpeechCredentials
import io.github.mangi.eta.data.model.SpeechSettings
import io.github.mangi.eta.data.repository.SpeechSettingsRepository
import io.github.mangi.eta.ui.adaptive.EtaDimens
import io.github.mangi.eta.ui.adaptive.EtaScaffoldPage
import kotlinx.coroutines.launch

/**
 * 语音识别设置（expr 版）。
 *
 * eta-flat 的设置页依赖 11 个自研 UI 基件（ScaffoldPage / SettingsTextField /
 * SpeechLifecycle / currentGlassOverlayBackdrop 等），无法整页移植；这里保留配置语义：
 * 识别开关、渠道选择、各渠道凭据与 OSS，保存走 SpeechSettingsRepository。
 */
@Composable
internal fun SpeechAsrSettingsScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    var settings by remember { mutableStateOf<SpeechSettings?>(null) }
    var credentials by remember { mutableStateOf<SpeechCredentials?>(null) }
    var message by remember { mutableStateOf<String?>(null) }
    var saving by remember { mutableStateOf(false) }

    // 读取失败必须降级成默认值而不是留 null：null 会让页面永久停在「正在读取」，
    // 表现为整页锁死（真机上就是这么被看到的：三次进出该页，datastore 里始终没有 speech 键）。
    var loadError by remember { mutableStateOf<String?>(null) }
    // 「当前生效引擎」：豆包优先，其次本页渠道，最后离线语音包。
    var doubaoConfigured by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        val loadedSettings = runCatching { SpeechSettingsRepository.settings() }
            .getOrElse { error ->
                loadError = error.message ?: "读取语音设置失败"
                SpeechSettings()
            }
        val loadedCredentials = runCatching { SpeechSettingsRepository.credentials(context) }
            .getOrElse { error ->
                loadError = error.message ?: "读取语音凭据失败（可能需要在系统设置里重新保存一次）"
                SpeechCredentials()
            }
        settings = loadedSettings
        credentials = loadedCredentials
        doubaoConfigured = runCatching {
            SpeechInputSession.ready(
                io.github.mangi.eta.agent.voice.VoiceEntryMode.UNIVERSAL,
                SpeechInputSession.configFor(io.github.mangi.eta.agent.voice.VoiceEntryMode.UNIVERSAL),
            )
        }.getOrDefault(false)
    }

    // 任何一处改动都立刻落盘（250ms 防抖）：开关\/渠道\/字段不是「草稿」，
    // 只改本地快照会让用户退出页面后回弹成默认值，表现就是「开关锁死」。
    // 底部的「保存」按钮保留：它额外做一次可用性校验并给出明确反馈。
    var autoSaveJob by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }

    fun persist(next: SpeechSettings, nextSecrets: SpeechCredentials) {
        autoSaveJob?.cancel()
        autoSaveJob = scope.launch {
            kotlinx.coroutines.delay(250)
            runCatching {
                SpeechSettingsRepository.save(next)
                SpeechSettingsRepository.saveCredentials(context, nextSecrets)
            }.onFailure { error ->
                message = "自动保存失败：" + (error.message ?: "未知错误")
            }
        }
    }

    fun updateSettings(block: (SpeechSettings) -> SpeechSettings) {
        val next = settings?.let(block) ?: return
        settings = next
        persist(next, credentials ?: SpeechCredentials())
    }

    fun updateCredentials(block: (SpeechCredentials) -> SpeechCredentials) {
        val next = credentials?.let(block) ?: return
        credentials = next
        persist(settings ?: SpeechSettings(), next)
    }

    val current = settings
    val secrets = credentials

    EtaScaffoldPage(
        title = "多云识别（备用渠道）",
        onBack = onBack,
        modifier = modifier,
        listState = listState,
    ) {
        if (current == null || secrets == null) {
            item(key = "loading") {
                Text(
                    text = "正在读取语音配置…",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(EtaDimens.SpaceLg),
                )
            }
        } else {
            item(key = "effective-engine") {
                SectionCard("当前生效引擎") {
                    Text(
                        text = if (doubaoConfigured) {
                            "豆包（设置 → 语音）。本页配置只在豆包未就绪时接管。"
                        } else {
                            "本页所选：" + current.asr.name + "。豆包未配置，所以听写走这里。"
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = "优先级：豆包 → 本页渠道 → 离线语音包。想用本页渠道时，把豆包的 Key 清空即可（设置 → 语音）。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            item(key = "scope-note") {
                SectionCard("与原有语音的关系") {
                    Text(
                        text = "这里配置的多渠道识别与听写共用同一条麦克风：只要本页渠道可用，" +
                            "听写就优先走它；否则自动退回原有的豆包云识别或离线语音包，不会两套同时占用麦克风。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            loadError?.let { message ->
                item(key = "load-error") {
                    SectionCard("读取提示") {
                        Text(
                            text = message,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                        Text(
                            text = "页面已按默认值打开，可直接编辑并保存覆盖。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            item(key = "enabled") {
                SectionCard("总开关") {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("启用语音输入", style = MaterialTheme.typography.bodyLarge)
                            Text(
                                text = "关闭后保留配置，但听写与浮窗都不再启动识别",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Switch(
                            checked = current.recognitionEnabled,
                            onCheckedChange = { enabled ->
                                updateSettings { it.copy(recognitionEnabled = enabled) }
                            },
                        )
                    }
                }
            }

            item(key = "provider") {
                SectionCard("识别渠道") {
                    AsrProvider.entries.forEach { provider ->
                        val selected = current.asr == provider
                        OutlinedButton(
                            onClick = { updateSettings { it.copy(asr = provider) } },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = if (selected) "选中 · " + provider.name else provider.name,
                                color = if (selected) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }
                }
            }

            item(key = "provider-fields") {
                SectionCard("渠道参数与凭据：" + current.asr.name) {
                    when (current.asr) {
                        AsrProvider.QWEN_REALTIME, AsrProvider.QWEN_FLASH, AsrProvider.QWEN_FILE -> Column(
                            verticalArrangement = Arrangement.spacedBy(EtaDimens.SpaceSm),
                        ) {
                            Field("千问 API Key", secrets.qwenAsr) { v ->
                                updateCredentials { it.withValue(SpeechCredentialField.QWEN_ASR, v) }
                            }
                            Field("Base URL（可空，默认可按地域）", current.qwenAsr.baseUrl) { v ->
                                updateSettings { it.copy(qwenAsr = it.qwenAsr.copy(baseUrl = v)) }
                            }
                        }

                        AsrProvider.DOUBAO -> Column(verticalArrangement = Arrangement.spacedBy(EtaDimens.SpaceSm)) {
                            Field("豆包 Access Key", secrets.doubaoAsr) { v ->
                                updateCredentials { it.withValue(SpeechCredentialField.DOUBAO_ASR, v) }
                            }
                            Field("App ID", current.doubaoAsr.appId) { v ->
                                updateSettings { it.copy(doubaoAsr = it.doubaoAsr.copy(appId = v)) }
                            }
                            Field("Resource ID（可空）", current.doubaoAsr.resourceId) { v ->
                                updateSettings { it.copy(doubaoAsr = it.doubaoAsr.copy(resourceId = v)) }
                            }
                        }

                        AsrProvider.MIMO -> Column(verticalArrangement = Arrangement.spacedBy(EtaDimens.SpaceSm)) {
                            Field("MiMo API Key", secrets.mimoAsr) { v ->
                                updateCredentials { it.withValue(SpeechCredentialField.MIMO_ASR, v) }
                            }
                            Field("Base URL", current.mimoAsr.baseUrl) { v ->
                                updateSettings { it.copy(mimoAsr = it.mimoAsr.copy(baseUrl = v)) }
                            }
                        }

                        AsrProvider.DEEPSEEK -> Column(verticalArrangement = Arrangement.spacedBy(EtaDimens.SpaceSm)) {
                            Field("DeepSeek API Key", secrets.deepseekAsr) { v ->
                                updateCredentials { it.withValue(SpeechCredentialField.DEEPSEEK_ASR, v) }
                            }
                            Field("Base URL", current.deepseekAsr.baseUrl) { v ->
                                updateSettings { it.copy(deepseekAsr = it.deepseekAsr.copy(baseUrl = v)) }
                            }
                        }
                    }
                }
            }

            item(key = "oss") {
                SectionCard("OSS 中转（长音频 / 文件识别需要）") {
                    Column(verticalArrangement = Arrangement.spacedBy(EtaDimens.SpaceSm)) {
                        Field("Region", current.oss.region) { v ->
                            updateSettings { it.copy(oss = it.oss.copy(region = v)) }
                        }
                        Field("Endpoint", current.oss.endpoint) { v ->
                            updateSettings { it.copy(oss = it.oss.copy(endpoint = v)) }
                        }
                        Field("Bucket", current.oss.bucket) { v ->
                            updateSettings { it.copy(oss = it.oss.copy(bucket = v)) }
                        }
                        Field("对象前缀", current.oss.prefix) { v ->
                            updateSettings { it.copy(oss = it.oss.copy(prefix = v)) }
                        }
                        Field("AccessKey ID", secrets.ossAccessKeyId) { v ->
                            updateCredentials { it.withValue(SpeechCredentialField.OSS_KEY_ID, v) }
                        }
                        Field("AccessKey Secret", secrets.ossAccessKeySecret) { v ->
                            updateCredentials { it.withValue(SpeechCredentialField.OSS_KEY_SECRET, v) }
                        }
                    }
                }
            }

            item(key = "refine") {
                SectionCard("后处理") {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("识别结果用当前对话模型纠错", style = MaterialTheme.typography.bodyLarge)
                            Text(
                                text = "只修正同音字与明显断句错误，失败时保留原文",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Switch(
                            checked = current.refineTranscript,
                            onCheckedChange = { on ->
                                updateSettings { it.copy(refineTranscript = on) }
                            },
                        )
                    }
                }
            }

            item(key = "save") {
                Column(modifier = Modifier.padding(horizontal = EtaDimens.SpaceLg, vertical = EtaDimens.SpaceSm)) {
                    Button(
                        onClick = {
                            val snapshot = settings
                            val secretSnapshot = credentials
                            if (snapshot == null || secretSnapshot == null) return@Button
                            saving = true
                            message = null
                            scope.launch {
                                // 保存永远落盘：校验只用于「能不能用」，不能拿来当保存门禁——
                                // 否则默认渠道（千问）没填 Key 时整页任何开关都改不动。
                                runCatching {
                                    SpeechSettingsRepository.save(snapshot)
                                    SpeechSettingsRepository.saveCredentials(context, secretSnapshot)
                                }.onSuccess {
                                    message = runCatching {
                                        validateSpeechSettings(snapshot, secretSnapshot, synthesis = false)
                                        "已保存；当前渠道可用"
                                    }.getOrElse { error ->
                                        "已保存，但当前渠道还不能用：" + (error.message ?: "配置不完整")
                                    }
                                }.onFailure { error ->
                                    message = "保存失败：" + (error.message ?: "未知错误")
                                }
                                saving = false
                            }
                        },
                        enabled = !saving,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(if (saving) "保存中…" else "保存")
                    }
                    message?.let { text ->
                        Text(
                            text = text,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = EtaDimens.SpaceSm),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionCard(title: String, content: @Composable () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = EtaDimens.SpaceLg, vertical = EtaDimens.SpaceSm),
        verticalArrangement = Arrangement.spacedBy(EtaDimens.SpaceSm),
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.primary,
        )
        content()
    }
}

@Composable
private fun Field(label: String, value: String, onValueChange: (String) -> Unit) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
    )
}
