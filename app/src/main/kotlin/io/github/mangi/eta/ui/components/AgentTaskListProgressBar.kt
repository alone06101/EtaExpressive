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
import androidx.compose.runtime.getValue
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
import io.github.mangi.eta.ui.adaptive.EtaProgressBar
import androidx.compose.runtime.LaunchedEffect

/**
 * 输入框正上方的实时任务清单进度条。
 *
 * 数据来自 update_task_list 工具；任务全部完成或清单为空时不占位。
 * 完成后由执行器清空状态，历史留在对话里，不会把聊天刷乱。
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
    var tasks by remember { mutableStateOf(AgentTaskListState.tasks.value) }
    LaunchedEffect(Unit) {
        AgentTaskListState.tasks.collect { tasks = it }
    }
    if (tasks.isEmpty() || !active) return
    var expanded by rememberSaveable { mutableStateOf(true) }
    val done = tasks.count { it.status == AgentTaskStatus.DONE }
    val running = tasks.firstOrNull { it.status == AgentTaskStatus.RUNNING }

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
                text = "任务 " + done + "/" + tasks.size + (running?.let { " · " + it.title } ?: ""),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
            )
            Spacer(modifier = Modifier.weight(1f))
            Icon(
                imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp),
            )
        }
        EtaProgressBar(
            progress = done.toFloat() / tasks.size.toFloat(),
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp)),
        )
        if (expanded) {
            tasks.forEach { item -> TaskListRow(item) }
        }
    }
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
