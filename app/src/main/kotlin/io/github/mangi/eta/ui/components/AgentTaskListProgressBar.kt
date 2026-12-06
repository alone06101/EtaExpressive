package io.github.mangi.eta.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Timelapse
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.mangi.eta.agent.runtime.AgentTaskItem
import io.github.mangi.eta.agent.runtime.AgentTaskListState
import io.github.mangi.eta.agent.runtime.AgentTaskStatus
import io.github.mangi.eta.config.Prefs
import io.github.mangi.eta.ui.adaptive.EtaProgressBar
import kotlin.math.roundToInt
import kotlinx.coroutines.delay

/**
 * 输入框正上方的实时任务清单进度条。
 *
 * 数据来自 update_task_list 工具；清单为空时不占位。显示行为由三个设置项控制
 * （设置 → 实时任务清单）：总开关、默认展开明细、完成后是否保留。
 *
 * 明细区列出逐条任务：完成的打勾、正在跑的用高亮 + 主题色、未开始的灰显；
 * 头部给出 done/总数、百分比、当前步骤与已用时（每秒刷新，只在清单非空时计时）。
 */
@Composable
internal fun AgentTaskListProgressBar(
    modifier: Modifier = Modifier,
    /**
     * 当前会话是否在跑。清单状态是进程级共享的，切到别的静止会话时
     * 不该继续显示上一个会话的进度，所以这里按活跃状态收起来。
     */
    active: Boolean = true,
) {
    // 设置项在组合期直接读取：设置页返回或输入栏重组时即生效，不额外起监听。
    if (!Prefs.isEnabled(Prefs.Keys.AGENT_TASK_PROGRESS_BAR)) return
    val detailByDefault = Prefs.isEnabled(Prefs.Keys.AGENT_TASK_PROGRESS_DETAIL)
    val keepAfterDone = Prefs.isEnabled(Prefs.Keys.AGENT_TASK_PROGRESS_KEEP_AFTER_DONE)
    val showElapsed = Prefs.isEnabled(Prefs.Keys.AGENT_TASK_PROGRESS_ELAPSED)
    val showPercent = Prefs.isEnabled(Prefs.Keys.AGENT_TASK_PROGRESS_PERCENT)
    // 0 表示不限；设置页用「全部 / 10 条」两档表达。
    val detailLimit = Prefs.getInt(Prefs.Keys.AGENT_TASK_PROGRESS_DETAIL_LIMIT, 10)

    var tasks by remember { mutableStateOf(AgentTaskListState.tasks.value) }
    LaunchedEffect(Unit) {
        AgentTaskListState.tasks.collect { tasks = it }
    }
    var expanded by rememberSaveable { mutableStateOf(detailByDefault) }

    var startedAt by remember { mutableLongStateOf(0L) }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(tasks.isNotEmpty()) {
        if (tasks.isEmpty()) {
            startedAt = 0L
            return@LaunchedEffect
        }
        if (startedAt == 0L) startedAt = System.currentTimeMillis()
        // 每秒刷新一次「已用时」；清单清空后协程随 key 变化结束。
        while (true) {
            now = System.currentTimeMillis()
            delay(1_000)
        }
    }

    if (tasks.isEmpty()) return
    val done = tasks.count { it.status == AgentTaskStatus.DONE }
    val running = tasks.firstOrNull { it.status == AgentTaskStatus.RUNNING }
    val allDone = done == tasks.size
    // 完成后：设置允许保留则继续显示（供用户回看做了什么），否则随 run 结束收起。
    val visible = active || (keepAfterDone && allDone)
    if (!visible) return

    val ratio = done.toFloat() / tasks.size.toFloat()
    val percent = (ratio * 100f).roundToInt()
    val elapsedSeconds = if (startedAt == 0L) 0L else (now - startedAt) / 1000L

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 4.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { expanded = !expanded },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = if (running != null) Icons.Rounded.Timelapse else Icons.Rounded.CheckCircle,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(16.dp),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = "任务 " + done + "/" + tasks.size +
                    (if (showPercent) " · " + percent + "%" else "") +
                    (running?.let { " · " + it.title } ?: if (allDone) " · 已完成" else ""),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
            )
            Spacer(modifier = Modifier.weight(1f))
            if (showElapsed && elapsedSeconds > 0L) {
                Text(
                    text = formatElapsed(elapsedSeconds),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(modifier = Modifier.width(6.dp))
            }
            Icon(
                imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp),
            )
        }
        EtaProgressBar(
            progress = ratio,
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp)),
        )
        if (expanded) {
            val shown = if (detailLimit <= 0) tasks else tasks.take(detailLimit)
            shown.forEach { item -> TaskListRow(item) }
            if (shown.size < tasks.size) {
                Text(
                    text = "…另有 " + (tasks.size - shown.size) + " 项未展开",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (tasks.size > 1) {
                Text(
                    text = "剩 " + (tasks.size - done) + " 项 · 共 " + tasks.size + " 项",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/** 秒数转 1m23s / 45s，超过一小时用 1h02m。 */
private fun formatElapsed(seconds: Long): String {
    if (seconds < 60L) return seconds.toString() + "s"
    val minutes = seconds / 60L
    if (minutes < 60L) return minutes.toString() + "m" + (seconds % 60L).toString().padStart(2, '0') + "s"
    val hours = minutes / 60L
    return hours.toString() + "h" + (minutes % 60L).toString().padStart(2, '0') + "m"
}

@Composable
private fun TaskListRow(item: AgentTaskItem) {
    val icon = when (item.status) {
        AgentTaskStatus.DONE -> Icons.Rounded.CheckCircle
        AgentTaskStatus.RUNNING -> Icons.Rounded.Timelapse
        AgentTaskStatus.PENDING -> Icons.Rounded.RadioButtonUnchecked
    }
    val color = when (item.status) {
        AgentTaskStatus.DONE -> MaterialTheme.colorScheme.primary
        AgentTaskStatus.RUNNING -> MaterialTheme.colorScheme.tertiary
        AgentTaskStatus.PENDING -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = color,
            modifier = Modifier.size(14.dp),
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = item.title,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = if (item.status == AgentTaskStatus.RUNNING) FontWeight.SemiBold else FontWeight.Normal,
            color = if (item.status == AgentTaskStatus.PENDING) {
                MaterialTheme.colorScheme.onSurfaceVariant
            } else {
                MaterialTheme.colorScheme.onSurface
            },
            maxLines = 2,
        )
    }
}
