package io.github.mangi.eta.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import io.github.mangi.eta.R
import io.github.mangi.eta.agent.goal.AgentGoal
import io.github.mangi.eta.agent.goal.AgentGoalStatus
import io.github.mangi.eta.agent.goal.FileConversationTaskStore
import io.github.mangi.eta.ui.adaptive.EtaDimens

/**
 * 输入框上方的会话目标条：展示目标与状态，并提供暂停 / 继续 / 清除。
 *
 * 数据来自会话任务文件（与 get_goal/create_goal/update_goal 同一份）；
 * 没有目标时不占位。运行结束（isStreaming 翻转）与切换会话时重新读取。
 */
@Composable
internal fun AgentGoalBar(
    conversationId: String?,
    isStreaming: Boolean,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val store = remember(context) {
        FileConversationTaskStore(FileConversationTaskStore.directory(context))
    }
    var goal by remember { mutableStateOf<AgentGoal?>(null) }
    LaunchedEffect(conversationId, isStreaming) {
        val id = conversationId?.trim().orEmpty()
        goal = if (id.isEmpty()) null else store.read(id).goal
    }
    val current = goal ?: return
    val id = conversationId?.trim().orEmpty()
    if (id.isEmpty()) return

    Row(
        modifier = modifier.fillMaxWidth().padding(horizontal = EtaDimens.SpaceLg),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = stringResource(R.string.goal_panel_title) + " · " + goalStatusLabel(current.status),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
            Text(
                text = current.objective,
                style = MaterialTheme.typography.bodySmall,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (current.status == AgentGoalStatus.ACTIVE) {
            TextButton(onClick = {
                val next = store.update(id) { state ->
                    val g = state.goal ?: return@update state
                    state.copy(goal = g.copy(status = AgentGoalStatus.PAUSED, updatedAtMs = System.currentTimeMillis()))
                }
                goal = next.goal
            }) { Text(stringResource(R.string.goal_panel_pause)) }
        } else if (current.status != AgentGoalStatus.COMPLETE) {
            TextButton(onClick = {
                val next = store.update(id) { state ->
                    val g = state.goal ?: return@update state
                    state.copy(goal = g.copy(status = AgentGoalStatus.ACTIVE, updatedAtMs = System.currentTimeMillis()))
                }
                goal = next.goal
            }) { Text(stringResource(R.string.goal_panel_resume)) }
        }
        TextButton(onClick = {
            val next = store.update(id) { it.copy(goal = null) }
            goal = next.goal
        }) { Text(stringResource(R.string.goal_panel_clear)) }
    }
}

@Composable
private fun goalStatusLabel(status: AgentGoalStatus): String = when (status) {
    AgentGoalStatus.ACTIVE -> stringResource(R.string.goal_status_active)
    AgentGoalStatus.PAUSED -> stringResource(R.string.goal_status_paused)
    AgentGoalStatus.BLOCKED -> stringResource(R.string.goal_status_blocked)
    AgentGoalStatus.COMPLETE -> stringResource(R.string.goal_status_complete)
}
