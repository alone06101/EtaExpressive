package io.github.mangi.eta.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import io.github.mangi.eta.agent.runtime.SessionRunStats

/**
 * 输入区上方的会话统计入口。
 *
 * 只在有数据时出现（还没跑过对话就什么都不显示），点开是本次运行的耗时明细。
 * 统计本身来自事件流聚合，进程重启清零——它回答「这次跑得多慢」，不是账单。
 */
@Composable
internal fun SessionStatsChip(modifier: Modifier = Modifier) {
    var showDialog by remember { mutableStateOf(false) }
    var tick by remember { mutableIntStateOf(0) }

    // 运行中每秒刷新：让「模型用时」在生成过程中就有变化，而不是跑完才跳一次。
    LaunchedEffect(Unit) {
        while (true) {
            kotlinx.coroutines.delay(1_000)
            tick++
        }
    }
    val snapshot = remember(tick) {
        runCatching { SessionRunStats.totalSnapshot() }
            .getOrElse { SessionRunStats.Snapshot() }
    }

    if (snapshot.rounds == 0 && snapshot.toolCalls == 0) return

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(bottom = 4.dp),
        // 左对齐：右下方是画廊/预览的翻页按钮，右边放东西会互相压字。
        horizontalArrangement = Arrangement.Start,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            // 紧凑写法：这一行和输入工具栏、翻页按钮共享横向空间，越短越不容易撞。
            text = snapshot.rounds.toString() + "轮·" + snapshot.toolCalls + "工具·" +
                formatSessionDuration(snapshot.modelMillis),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier
                .clip(RoundedCornerShape(50))
                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                .clickable { showDialog = true }
                .padding(horizontal = 8.dp, vertical = 2.dp),
        )
    }

    if (showDialog) {
        AlertDialog(
            onDismissRequest = { showDialog = false },
            title = { Text("本次运行") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("轮次 " + snapshot.rounds + " · 工具调用 " + snapshot.toolCalls + " 次")
                    Text("模型用时 " + formatSessionDuration(snapshot.modelMillis))
                    Text("工具用时 " + formatSessionDuration(snapshot.toolMillis))
                    snapshot.averageFirstTokenMillis?.let {
                        Text("首 token 平均 " + formatSessionDuration(it))
                    }
                    if (snapshot.inputTokens > 0 || snapshot.outputTokens > 0) {
                        Text("输入 " + snapshot.inputTokens + " · 输出 " + snapshot.outputTokens + " tokens")
                    }
                    snapshot.outputTokensPerSecond?.let {
                        Text(
                            "输出速度 " + String.format(java.util.Locale.US, "%.1f", it) + " tok/s",
                        )
                    }
                    Text(
                        text = "统计只在内存里，重启 App 清零。",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { showDialog = false }) { Text("好") }
            },
        )
    }
}

internal fun formatSessionDuration(millis: Long): String {
    if (millis <= 0L) return "0 秒"
    val totalSeconds = millis / 1000
    if (totalSeconds < 60) return totalSeconds.toString() + " 秒"
    val minutes = totalSeconds / 60
    val seconds = totalSeconds % 60
    return minutes.toString() + " 分 " + seconds + " 秒"
}
