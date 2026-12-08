package io.github.mangi.eta.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import io.github.mangi.eta.agent.tool.PendingTerminalActionStore
import io.github.mangi.eta.core.AndroidAgentLogger
import io.github.mangi.eta.ui.adaptive.EtaScaffoldPage
import io.github.mangi.eta.ui.adaptive.EtaDimens
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit

/**
 * 待确认的终端动作。
 *
 * 这些命令是模型提出、被危险策略拦下的；本页只做「展示 + 由用户手动执行」，
 * 模型侧拿不到任何预授权。
 *
 * 安全约束（本页强制）：
 *  - 高危命令（rm -rf /、dd、mkfs、写系统分区、pm uninstall 等）不给执行按钮；
 *  - 执行前必须勾选「我已确认这条命令」，对话框里再展示一次完整命令；
 *  - 超过 24 小时的条目标注为陈旧；
 *  - 每次执行写一条 pending_terminal exec 日志，结果回写到该条目。
 */
@Composable
internal fun PendingTerminalActionScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var items by remember { mutableStateOf(PendingTerminalActionStore.list(context)) }
    var pendingExec by remember { mutableStateOf<PendingTerminalActionStore.Action?>(null) }
    var acknowledged by remember { mutableStateOf(false) }

    fun reload() {
        items = PendingTerminalActionStore.list(context)
    }

    EtaScaffoldPage(title = "待确认的终端动作", onBack = onBack) {
        item {
            SectionCard(title = "说明") {
                Text(
                    text = "以下是模型提出、被安全策略拦下的操作。这里不会自动执行任何东西——终端命令" +
                        "由你勾选确认后以 root 运行；其它工具只记录参数摘要，供你判断模型想做什么。" +
                        "高危命令只展示，请自行判断后手动处理。",
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
        if (items.isEmpty()) {
            item {
                SectionCard(title = "暂无待处理") {
                    Text(text = "被拦下的终端命令会出现在这里。", style = MaterialTheme.typography.bodySmall)
                }
            }
        }
        items(items = items, key = { it.id }) { action ->
            val stale = action.createdAt > 0L &&
                System.currentTimeMillis() - action.createdAt > 24L * 60L * 60L * 1000L
            // 只有终端类条目能执行：其它工具的 command 是参数摘要，跑不了也不该跑。
            val runnable = action.toolName == "terminal" || action.toolName == "run_command"
            val dangerous = !runnable || isHighRiskCommand(action.command)
            SectionCard(title = if (stale) "超过 24 小时" else "待处理") {
                    if (action.toolName.isNotBlank() && action.toolName != "terminal") {
                        Text(
                            text = "工具 " + action.toolName,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                    Text(
                        text = action.command,
                        style = MaterialTheme.typography.bodyMedium,
                        fontFamily = FontFamily.Monospace,
                    )
                    Text(
                        text = "环境 " + action.environment + " · 身份 " + action.identity,
                        style = MaterialTheme.typography.labelSmall,
                    )
                    if (action.reason.isNotBlank()) {
                        // 拦截文案原文很长（含 ** 与后续操作指引），只留第一句作为「为什么被拦」。
                        Text(
                            text = summarizeReason(action.reason),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                    Text(
                        text = relativeTime(action.createdAt),
                        style = MaterialTheme.typography.labelSmall,
                    )
                    action.resultText?.let { result ->
                        Text(
                            text = "上次执行结果：" + result,
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = FontFamily.Monospace,
                        )
                    }
                    if (dangerous) {
                        Text(
                            text = if (runnable) "高危命令：本页不提供执行按钮，请自行确认后手动处理。"
                                else "此条目只做记录：参数摘要不是可执行命令，如需操作请手动进行。",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(EtaDimens.SpaceSm),
                    ) {
                        if (!dangerous) {
                            TextButton(
                                onClick = {
                                    acknowledged = false
                                    pendingExec = action
                                },
                            ) { Text("执行") }
                        }
                        TextButton(
                            onClick = {
                                val clipboard = context.getSystemService(
                                    android.content.Context.CLIPBOARD_SERVICE,
                                ) as? android.content.ClipboardManager
                                clipboard?.setPrimaryClip(
                                    android.content.ClipData.newPlainText("eta-pending-action", action.command),
                                )
                            },
                        ) { Text("复制") }
                        TextButton(
                            onClick = {
                                PendingTerminalActionStore.remove(context, action.id)
                                reload()
                            },
                        ) { Text("忽略") }
                    }
            }
        }
        if (items.isNotEmpty()) {
            item(key = "clear-all") {
                TextButton(
                    onClick = {
                        PendingTerminalActionStore.clear(context)
                        reload()
                    },
                ) { Text("清空全部") }
            }
        }
    }

    val target = pendingExec
    if (target != null) {
        AlertDialog(
            onDismissRequest = { pendingExec = null },
            title = { Text("确认执行这条命令？") },
            text = {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(EtaDimens.SpaceSm),
                ) {
                    Text(
                        text = target.command,
                        fontFamily = FontFamily.Monospace,
                        style = MaterialTheme.typography.bodySmall,
                    )
                    Text(
                        text = "环境 " + target.environment + " · 身份 " + target.identity,
                        style = MaterialTheme.typography.labelSmall,
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = acknowledged, onCheckedChange = { acknowledged = it })
                        Text(text = "我已确认这条命令", style = MaterialTheme.typography.bodySmall)
                    }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = acknowledged,
                    onClick = {
                        val current = target
                        pendingExec = null
                        scope.launch {
                            val output = withContext(Dispatchers.IO) { runAsRoot(current.command) }
                            PendingTerminalActionStore.attachResult(context, current.id, output)
                            AndroidAgentLogger.warn(
                                "pending_terminal exec chars=" + current.command.length +
                                    " outputChars=" + output.length,
                            )
                            reload()
                        }
                    },
                ) { Text("执行") }
            },
            dismissButton = { TextButton(onClick = { pendingExec = null }) { Text("取消") } },
        )
    }
}

/** 高危命令：不给一键执行。宁可让用户多走一步，也不把这类操作做成按钮。 */
private fun isHighRiskCommand(command: String): Boolean {
    // 多行脚本或超长命令一律不给一键执行：这类通常是模型拼出来的复杂操作，
    // 关键字匹配覆盖不到（例如十几行 python 里做文件操作），人工复核成本远低于误执行。
    if (command.contains('\n') || command.trim().length > 300) return true
    val normalized = command.lowercase()
    val patterns = listOf(
        "rm -rf /", "mkfs", "dd if=", "dd of=/dev/block",
        "/system/", "/vendor/", "/boot/", "pm uninstall", "pm clear",
        "wipe data", "fastboot", "> /dev/block",
    )
    return patterns.any { normalized.contains(it) }
}

/** 以 root 执行并返回合并输出（失败也返回文本，便于用户判断）。 */
private fun runAsRoot(command: String): String = runCatching {
    val process = ProcessBuilder("su", "-c", command).redirectErrorStream(true).start()
    val output = process.inputStream.bufferedReader().use { it.readText() }
    val finished = process.waitFor(30, TimeUnit.SECONDS)
    if (!finished) {
        process.destroy()
        return@runCatching "（执行超时 30 秒，已终止）" + output.take(2_000)
    }
    val text = output.trim()
    if (text.isEmpty() && process.exitValue() == 0) "（无输出，退出码 0）" else text.take(4_000)
}.getOrElse { error -> "（执行失败：" + error.javaClass.simpleName + "）" }

/** 本页自带的卡片容器：SettingsScreen 侧没有共享的 SectionCard。 */
@Composable
private fun SectionCard(title: String, content: @Composable () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = EtaDimens.SpaceXs)
            .clip(MaterialTheme.shapes.large)
            .background(MaterialTheme.colorScheme.surfaceContainer)
            // 单靠底色区分不出来（该主题下与页面背景接近），补一条发丝边框划出卡片边界。
            .border(
                width = EtaDimens.SmallRingStroke,
                color = MaterialTheme.colorScheme.outlineVariant,
                shape = MaterialTheme.shapes.large,
            )
            .padding(EtaDimens.SpaceMd),
        verticalArrangement = Arrangement.spacedBy(EtaDimens.SpaceXs),
    ) {
        Text(text = title, style = MaterialTheme.typography.titleSmall)
        content()
    }
}

/** 拦截文案只取首句：后面的「请先用 ask_user…」对用户没有信息量。 */
private fun summarizeReason(reason: String): String {
    val cleaned = reason.replace("**", "").replace("\n", " ").trim()
    val cut = cleaned.indexOfAny(charArrayOf('。', '\n', '；')).let { index ->
        if (index in 1 until cleaned.length) index else cleaned.length
    }
    return cleaned.take(cut).trim().ifEmpty { cleaned.take(80) }
}

/** 相对时间：比时间戳更容易判断「这条命令是刚提的还是昨天提的」。 */
private fun relativeTime(createdAt: Long): String {
    if (createdAt <= 0L) return ""
    val delta = System.currentTimeMillis() - createdAt
    val minutes = delta / 60_000L
    return when {
        minutes < 1L -> "刚刚提出"
        minutes < 60L -> minutes.toString() + " 分钟前提出"
        minutes < 1440L -> (minutes / 60L).toString() + " 小时前提出"
        else -> (minutes / 1440L).toString() + " 天前提出"
    }
}
