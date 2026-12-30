package io.github.mangi.eta.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import io.github.mangi.eta.R
import io.github.mangi.eta.agent.model.AgentModelFallback
import io.github.mangi.eta.agent.model.ProviderClientFactory
import io.github.mangi.eta.agent.model.ProviderRequest
import io.github.mangi.eta.agent.runtime.AgentRunController
import io.github.mangi.eta.agent.model.FallbackTarget
import io.github.mangi.eta.data.repository.ProviderRepository
import io.github.mangi.eta.data.repository.RuntimeConfigRepository
import io.github.mangi.eta.ui.adaptive.EtaClickableRow
import io.github.mangi.eta.ui.adaptive.EtaGroupHorizontalPadding
import io.github.mangi.eta.ui.adaptive.EtaScaffoldPage
import io.github.mangi.eta.ui.adaptive.EtaSegmentedColumn
import io.github.mangi.eta.ui.adaptive.EtaSegmentedGroupSpacing
import io.github.mangi.eta.ui.adaptive.EtaText
import io.github.mangi.eta.ui.adaptive.EtaTextStyle
import io.github.mangi.eta.ui.model.AgentModelPickerProjector
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/**
 * 对话模型备用链设置页。
 *
 * 有序列表：主模型报 QUOTA（余额/配额用尽）或 NOT_FOUND（模型下线）时，
 * 按这里的顺序挑第一个没进冷却（5 分钟）的备用模型重发本轮请求。
 * 每条可上移/下移/删除，新增走模型选择器，可选任意已启用的服务商与模型。
 * 写入 `Prefs.Keys.MODEL_FALLBACK_CHAIN`，只影响本轮切换，不改变会话主模型。
 */
@Composable
internal fun FallbackChainSettingsScreen(onBack: () -> Unit) {
    val providers by remember { ProviderRepository.providersFlow() }.collectAsState(initial = emptyList())
    var chain by remember { mutableStateOf(AgentModelFallback.chain()) }
    var picker by remember { mutableStateOf(false) }
    var refreshTick by remember { mutableStateOf(0) }
    val lastUse = remember(refreshTick) { AgentModelFallback.lastUse() }
    val pickerState = remember(providers) {
        AgentModelPickerProjector.project(providers, null, null, excludeMediaOutput = true)
    }
    val cooldownMinutes = remember(chain, refreshTick) {
        val now = System.currentTimeMillis()
        chain.map { target ->
            val remaining = AgentModelFallback.cooldownRemaining(target, now)
            if (remaining <= 0L) 0 else ((remaining + 59_999L) / 60_000L).toInt()
        }
    }
    val labels = remember(providers, chain) {
        chain.map { target ->
            val provider = providers.firstOrNull { it.id == target.providerId }
            val model = provider?.models?.firstOrNull { it.id == target.modelId }
            val providerName = provider?.name ?: target.providerId
            val modelName = model?.let { it.displayName.ifBlank { it.modelId } } ?: target.modelId
            "$providerName / $modelName"
        }
    }
    fun persist(next: List<FallbackTarget>) {
        chain = next
        AgentModelFallback.saveChain(next)
    }
    val scope = rememberCoroutineScope()
    var testingKey by remember { mutableStateOf<String?>(null) }
    var testResults by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    fun testTarget(target: FallbackTarget) {
        val targetKey = AgentModelFallback.key(target)
        if (testingKey != null) return
        testingKey = targetKey
        scope.launch {
            val outcome = runCatching {
                withContext(Dispatchers.IO) {
                    val cfg = RuntimeConfigRepository.configForProviderAndModel(target.providerId, target.modelId)
                        ?: error("provider or model disabled")
                    val provider = ProviderClientFactory.getClient(cfg)
                    val messages = JSONArray().put(JSONObject().put("role", "user").put("content", "ping"))
                    provider.complete(
                        ProviderRequest(config = cfg, messages = messages, tools = JSONArray()),
                        AgentRunController(),
                    )
                }
            }
            val label = outcome.fold(
                onSuccess = {
                    // 测试通了就把这条从冷却里放出来，下一次切换立刻能用。
                    AgentModelFallback.markSucceeded(target)
                    refreshTick++
                    "✓"
                },
                onFailure = { error ->
                    val reason = AgentModelFallback.switchReason(error)
                    if (reason != null) {
                        // 测试撞到 QUOTA/NOT_FOUND：同样进冷却，摘要马上显示剩余分钟。
                        AgentModelFallback.markFailed(target, reason = reason)
                        refreshTick++
                    }
                    val text = reason?.name ?: error.message?.take(24) ?: error.javaClass.simpleName
                    "✗ $text"
                },
            )
            testResults = testResults + (targetKey to label)
            testingKey = null
        }
    }
    var primaryText by remember { mutableStateOf("") }
    var primaryCoolingMinutes by remember { mutableStateOf(0) }
    LaunchedEffect(refreshTick) {
        val cfg = runCatching { RuntimeConfigRepository.currentRuntimeConfig() }.getOrNull()
        if (cfg != null) {
            primaryText = "${cfg.providerName.ifBlank { cfg.providerId }} / ${cfg.model}"
            val remaining = AgentModelFallback.cooldownRemaining(FallbackTarget(cfg.providerId, cfg.model))
            primaryCoolingMinutes = if (remaining <= 0L) 0 else ((remaining + 59_999L) / 60_000L).toInt()
        }
    }
    EtaScaffoldPage(title = stringResource(R.string.fallback_chain_title), onBack = onBack) {
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(
                        start = EtaGroupHorizontalPadding,
                        end = EtaGroupHorizontalPadding,
                        bottom = EtaSegmentedGroupSpacing,
                    ),
                verticalArrangement = Arrangement.spacedBy(EtaSegmentedGroupSpacing),
            ) {
                if (primaryText.isNotBlank()) {
                    EtaText(
                        text = if (primaryCoolingMinutes > 0) {
                            stringResource(
                                R.string.fallback_chain_primary_cooling,
                                primaryText,
                                primaryCoolingMinutes,
                            )
                        } else {
                            stringResource(R.string.fallback_chain_primary, primaryText)
                        },
                        style = EtaTextStyle.Secondary,
                    )
                }
                EtaSegmentedColumn {
                    if (chain.isEmpty()) {
                        item(key = "fb_empty") {
                            EtaClickableRow(
                                title = stringResource(R.string.fallback_chain_empty),
                                showChevron = false,
                            )
                        }
                    }
                    chain.forEachIndexed { index, target ->
                        item(key = "fb_${target.providerId}_${target.modelId}") {
                            EtaClickableRow(
                                title = labels.getOrElse(index) { target.modelId },
                                summary = (if (cooldownMinutes.getOrElse(index) { 0 } > 0) {
                                    stringResource(
                                        R.string.fallback_chain_cooldown,
                                        index + 1,
                                        cooldownMinutes[index],
                                    )
                                } else {
                                    stringResource(R.string.fallback_chain_order, index + 1)
                                }) + when {
                                    testingKey == AgentModelFallback.key(target) ->
                                        " · " + stringResource(R.string.fallback_chain_testing)
                                    testResults[AgentModelFallback.key(target)] != null ->
                                        " · " + testResults.getValue(AgentModelFallback.key(target))
                                    else -> ""
                                },
                                showChevron = false,
                                endActions = {
                                    IconButton(
                                        enabled = testingKey == null,
                                        onClick = { testTarget(target) },
                                    ) {
                                        Icon(
                                            Icons.Rounded.PlayArrow,
                                            stringResource(R.string.fallback_chain_test),
                                        )
                                    }
                                    IconButton(
                                        enabled = index > 0,
                                        onClick = {
                                            if (index > 0) {
                                                val next = chain.toMutableList()
                                                val moved = next.removeAt(index)
                                                next.add(index - 1, moved)
                                                persist(next)
                                            }
                                        },
                                    ) {
                                        Icon(
                                            Icons.Rounded.ArrowUpward,
                                            stringResource(R.string.fallback_chain_move_up),
                                        )
                                    }
                                    IconButton(
                                        enabled = index < chain.lastIndex,
                                        onClick = {
                                            if (index < chain.lastIndex) {
                                                val next = chain.toMutableList()
                                                val moved = next.removeAt(index)
                                                next.add(index + 1, moved)
                                                persist(next)
                                            }
                                        },
                                    ) {
                                        Icon(
                                            Icons.Rounded.ArrowDownward,
                                            stringResource(R.string.fallback_chain_move_down),
                                        )
                                    }
                                    IconButton(
                                        onClick = {
                                            persist(chain.filterIndexed { i, _ -> i != index })
                                        },
                                    ) {
                                        Icon(
                                            Icons.Rounded.DeleteOutline,
                                            stringResource(R.string.fallback_chain_delete),
                                        )
                                    }
                                },
                            )
                        }
                    }
                    item(key = "fb_add") {
                        EtaClickableRow(
                            title = stringResource(R.string.fallback_chain_add),
                            onClick = { picker = true },
                        )
                    }
                }
                EtaSegmentedColumn {
                    item(key = "fb_reset_cooldown") {
                        EtaClickableRow(
                            title = stringResource(R.string.fallback_chain_reset_cooldown),
                            showChevron = false,
                            onClick = {
                                AgentModelFallback.resetAllCooldowns()
                                refreshTick++
                            },
                        )
                    }
                    if (lastUse != null) {
                        item(key = "fb_clear_last_used") {
                            EtaClickableRow(
                                title = stringResource(R.string.fallback_chain_clear_last_used),
                                showChevron = false,
                                onClick = {
                                    AgentModelFallback.clearLastUse()
                                    refreshTick++
                                },
                            )
                        }
                    }
                }
                if (lastUse != null) {
                    val time = remember(lastUse) {
                        java.text.SimpleDateFormat("MM-dd HH:mm", java.util.Locale.getDefault())
                            .format(java.util.Date(lastUse.ts))
                    }
                    EtaText(
                        text = stringResource(
                            R.string.fallback_chain_last_used,
                            time,
                            lastUse.from,
                            lastUse.to,
                            lastUse.reason,
                        ),
                        style = EtaTextStyle.Secondary,
                    )
                }
                EtaText(
                    text = stringResource(R.string.fallback_chain_desc),
                    style = EtaTextStyle.Secondary,
                )
            }
        }
    }
    TtsModelPickerDialog(
        state = pickerState,
        show = picker,
        onDismiss = { picker = false },
        onModelSelected = { providerId, modelId ->
            picker = false
            if (providerId.isNotBlank() && modelId.isNotBlank()) {
                val target = FallbackTarget(providerId, modelId)
                if (chain.none { it == target }) persist(chain + target)
            }
        },
        title = stringResource(R.string.fallback_chain_picker_title),
    )
}
