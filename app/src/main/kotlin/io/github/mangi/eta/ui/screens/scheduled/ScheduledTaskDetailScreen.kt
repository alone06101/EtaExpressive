package io.github.mangi.eta.ui.screens.scheduled

import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.material3.TextButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.AlertDialog
import androidx.compose.material.icons.rounded.StopCircle
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.mangi.eta.R
import io.github.mangi.eta.agent.scheduler.ScheduledTaskRunner
import io.github.mangi.eta.data.model.ScheduledTask
import io.github.mangi.eta.data.model.ScheduledTaskRun
import io.github.mangi.eta.data.repository.ScheduledTaskRepository
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import io.github.mangi.eta.ui.adaptive.EtaDimens

/**
 * 定时任务详情：任务信息 + 运行记录，支持立即试跑与进入编辑。
 *
 * 运行记录来自 {@link ScheduledTaskRepository.runs}（JSON 快照，无响应式流），
 * 页面可见期间低频刷新。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ScheduledTaskDetailScreen(
    taskId: String,
    onBack: () -> Unit,
    onEdit: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var task by remember { mutableStateOf<ScheduledTask?>(null) }
    var runs by remember { mutableStateOf<List<ScheduledTaskRun>>(emptyList()) }
    val activeTaskIds by ScheduledTaskRunner.activeTaskIds.collectAsStateWithLifecycle()
    var memoEditing by remember { mutableStateOf(false) }
    var memoDraft by remember { mutableStateOf("") }

    LaunchedEffect(taskId) {
        while (true) {
            task = ScheduledTaskRepository.getTask(taskId, context)
            runs = ScheduledTaskRepository.runs(taskId, 30, context)
            delay(2_000)
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = task?.name ?: stringResource(R.string.scheduled_detail_title),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = stringResource(R.string.action_back),
                        )
                    }
                },
                actions = {
                    if (taskId in activeTaskIds) {
                        IconButton(onClick = {
                            ScheduledTaskRunner.cancelRunningTask(context, taskId)
                        }) {
                            Icon(
                                imageVector = Icons.Rounded.StopCircle,
                                contentDescription = "取消运行",
                            )
                        }
                    }
                    IconButton(onClick = {
                        scope.launch { ScheduledTaskRunner.triggerManualRun(context, taskId) }
                    }) {
                        Icon(
                            imageVector = Icons.Rounded.PlayArrow,
                            contentDescription = stringResource(R.string.scheduled_action_run_now),
                        )
                    }
                    IconButton(onClick = onEdit) {
                        Icon(
                            imageVector = Icons.Rounded.Edit,
                            contentDescription = stringResource(R.string.scheduled_action_edit),
                        )
                    }
                },
            )
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = EtaDimens.SpaceLg, vertical = EtaDimens.SpaceMd),
            verticalArrangement = Arrangement.spacedBy(EtaDimens.SpaceMd),
        ) {
            item {
                val current = task
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(EtaDimens.SpaceLg), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (current == null) {
                            Text(stringResource(R.string.scheduled_detail_missing))
                        } else {
                            InfoLine(stringResource(R.string.scheduled_field_prompt), current.prompt)
                            InfoLine(stringResource(R.string.scheduled_field_trigger), current.schedule.kind.name)
                            InfoLine(
                                stringResource(R.string.scheduled_detail_next_run),
                                current.nextRunAt?.let { formatTime(it) } ?: "—",
                            )
                            InfoLine(
                                stringResource(R.string.scheduled_detail_last_run),
                                current.lastRunAt?.let { formatTime(it) } ?: "—",
                            )
                            InfoLine(
                                stringResource(R.string.scheduled_detail_last_status),
                                current.lastStatus?.name ?: "—",
                            )
                            if (current.lastSummary.isNotBlank()) {
                                InfoLine(stringResource(R.string.scheduled_detail_last_summary), current.lastSummary)
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        memoDraft = current.memo
                                        memoEditing = true
                                    }
                                    .padding(top = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                InfoLine(
                                    label = "备注",
                                    value = current.memo.ifBlank { "点按编辑（留空则不生效）" },
                                )
                            }
                        }
                    }
                }
            }
            item {
                Text(
                    text = stringResource(R.string.scheduled_detail_runs),
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.padding(top = EtaDimens.SpaceXs),
                )
            }
            items(runs, key = { it.id }) { run ->
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(EtaDimens.SpaceXs)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(EtaDimens.SpaceSm)) {
                            Text(
                                text = formatTime(run.startedAt),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(text = run.status.name, style = MaterialTheme.typography.bodySmall)
                            Text(
                                text = run.triggerSource.name,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        if (run.summary.isNotBlank()) {
                            Text(text = run.summary, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }
        }
    }

    if (memoEditing) {
        MemoEditDialog(
            initial = memoDraft,
            onDismiss = { memoEditing = false },
            onConfirm = { value ->
                memoEditing = false
                scope.launch {
                    ScheduledTaskRepository.updateMemo(taskId, value, context)
                    memoDraft = value
                }
            },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MemoEditDialog(
    initial: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    var draft by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("任务备注") },
        text = {
            OutlinedTextField(
                value = draft,
                onValueChange = { draft = it },
                minLines = 4,
                modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(draft) }) { Text("保存") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        },
    )
}

@Composable
private fun InfoLine(label: String, value: String) {
    Column {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(text = value, style = MaterialTheme.typography.bodyMedium)
    }
}

private fun formatTime(epochMs: Long): String =
    SimpleDateFormat("MM-dd HH:mm:ss", Locale.getDefault()).format(Date(epochMs))
