package io.github.mangi.eta.ui.screens.scheduled

import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.mangi.eta.R
import io.github.mangi.eta.ui.adaptive.EtaLoadingSlot
import io.github.mangi.eta.agent.scheduler.ScheduledTaskRunner
import io.github.mangi.eta.data.model.ScheduledTask
import io.github.mangi.eta.data.model.ScheduledTaskRunStatus
import io.github.mangi.eta.data.repository.ScheduledTaskRepository
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * 定时任务列表。
 *
 * 上游这一页用 Miuix 的 preference/basic 组件；我们这一版 Miuix 没有那套模块，
 * 因此用现有 Material 3 组件重写：功能一致（列表、启停、立即运行、删除、进入编辑/详情），
 * 只是视觉跟随本仓主题。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ScheduledTasksScreen(
    onBack: () -> Unit,
    onCreate: () -> Unit,
    onOpenTask: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var tasks by remember { mutableStateOf<List<ScheduledTask>>(emptyList()) }
    var pendingDelete by remember { mutableStateOf<ScheduledTask?>(null) }
    var query by remember { mutableStateOf("") }
    var pageSize by remember { mutableIntStateOf(20) }
    // 定时任务要可靠触发，需要三件事：通知权限、精确闹钟、电池优化白名单。
    var needsNotification by remember { mutableStateOf(false) }
    var needsExactAlarm by remember { mutableStateOf(false) }
    var needsBattery by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        val notifications = context.getSystemService(android.app.NotificationManager::class.java)
        needsNotification = notifications?.areNotificationsEnabled() == false
        val alarms = context.getSystemService(android.app.AlarmManager::class.java)
        needsExactAlarm = alarms?.let {
            android.os.Build.VERSION.SDK_INT >= 31 && !it.canScheduleExactAlarms()
        } ?: false
        val power = context.getSystemService(android.os.PowerManager::class.java)
        needsBattery = power?.isIgnoringBatteryOptimizations(context.packageName) == false
    }
    // 执行器暴露的「当前正在跑」集合：列表据此显示进度圈，不必等下一次轮询。
    val activeTaskIds by ScheduledTaskRunner.activeTaskIds.collectAsStateWithLifecycle()

    // 仓库是文件存储、没有响应式流：列表页可见期间做低频刷新，足够反映开关与运行结果。
    LaunchedEffect(Unit) {
        // 进程被杀会留下 RUNNING；进列表先对账一次，避免长期「运行中」把后续触发全判成重叠。
        runCatching {
            ScheduledTaskRepository.reconcileAfterRestartOrClockChange(
                rescheduleAlarm = false,
                context = context,
            )
        }
        while (true) {
            tasks = ScheduledTaskRepository.allTasks(context)
            delay(1_500)
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.route_scheduled_tasks)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = stringResource(R.string.action_back),
                        )
                    }
                },
                actions = {
                    IconButton(onClick = onCreate) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = stringResource(R.string.scheduled_action_create),
                        )
                    }
                },
            )
        },
    ) { padding ->
        if (tasks.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .padding(horizontal = 24.dp),
                contentAlignment = Alignment.Center,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = stringResource(R.string.scheduled_empty_title),
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Text(
                        text = stringResource(R.string.scheduled_empty_hint),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                    FilledTonalButton(onClick = onCreate, modifier = Modifier.padding(top = 16.dp)) {
                        Text(stringResource(R.string.scheduled_action_create))
                    }
                }
            }
        } else {
            val visible = tasks.filter { task ->
                query.isBlank() ||
                    task.name.contains(query, ignoreCase = true) ||
                    task.prompt.contains(query, ignoreCase = true)
            }
            Column(modifier = Modifier.fillMaxSize().padding(padding)) {
            if (needsNotification || needsExactAlarm || needsBattery) {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text(stringResource(R.string.scheduled_health_title), style = MaterialTheme.typography.titleSmall)
                        if (needsNotification) {
                            Text(
                                text = stringResource(R.string.scheduled_health_notification_summary),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(top = 4.dp),
                            )
                            TextButton(onClick = {
                                context.startActivity(
                                    android.content.Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                                        .putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, context.packageName)
                                        .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK),
                                )
                            }) { Text(stringResource(R.string.scheduled_health_notification_action)) }
                        }
                        if (needsExactAlarm) {
                            Text(
                                text = stringResource(R.string.scheduled_health_exact_alarm_summary),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(top = 4.dp),
                            )
                            TextButton(onClick = {
                                context.startActivity(
                                    android.content.Intent(android.provider.Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM)
                                        .setData(android.net.Uri.parse("package:" + context.packageName))
                                        .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK),
                                )
                            }) { Text(stringResource(R.string.scheduled_health_exact_alarm_action)) }
                        }
                        if (needsBattery) {
                            Text(
                                text = stringResource(R.string.scheduled_health_battery_summary),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(top = 4.dp),
                            )
                            TextButton(onClick = {
                                context.startActivity(
                                    android.content.Intent(android.provider.Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
                                        .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK),
                                )
                            }) { Text(stringResource(R.string.scheduled_health_battery_action)) }
                        }
                    }
                }
            }

            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                singleLine = true,
                label = { Text(stringResource(R.string.scheduled_search_hint)) },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
            )
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                items(visible.take(pageSize), key = { it.id }) { task ->
                    ScheduledTaskRow(
                        task = task,
                        running = task.id in activeTaskIds ||
                            task.lastStatus == ScheduledTaskRunStatus.RUNNING,
                        onOpen = { onOpenTask(task.id) },
                        onToggle = { enabled ->
                            scope.launch { ScheduledTaskRepository.setEnabled(task.id, enabled, context) }
                        },
                        onRunNow = {
                            scope.launch {
                                val started = ScheduledTaskRunner.triggerManualRun(context, task.id)
                                Toast.makeText(
                                    context,
                                    when (started) {
                                        ScheduledTaskRunner.ManualTriggerResult.Started -> "已开始执行"
                                        ScheduledTaskRunner.ManualTriggerResult.AlreadyRunning -> "上一次还在跑"
                                        ScheduledTaskRunner.ManualTriggerResult.NotFound -> "任务已不存在"
                                    },
                                    Toast.LENGTH_SHORT,
                                ).show()
                            }
                        },
                        onDelete = { pendingDelete = task },
                    )
                }
                if (visible.size > pageSize) {
                    item(key = "load_more") {
                        TextButton(
                            onClick = { pageSize += 20 },
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 12.dp),
                        ) {
                            Text("加载更多（还有 " + (visible.size - pageSize) + " 条）")
                        }
                    }
                }
            }
            }
        }
    }

    pendingDelete?.let { task ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text(stringResource(R.string.scheduled_action_delete)) },
            text = { Text(task.name) },
            confirmButton = {
                TextButton(onClick = {
                    pendingDelete = null
                    scope.launch { ScheduledTaskRepository.deleteTask(task.id, context = context) }
                }) { Text(stringResource(R.string.action_delete)) }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) { Text(stringResource(R.string.action_cancel)) }
            },
        )
    }
}

@Composable
private fun ScheduledTaskRow(
    task: ScheduledTask,
    running: Boolean,
    onOpen: () -> Unit,
    onToggle: (Boolean) -> Unit,
    onRunNow: () -> Unit,
    onDelete: () -> Unit,
) {
    Card(modifier = Modifier.fillMaxWidth().clickable(onClick = onOpen)) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = task.name,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = scheduleLabel(task),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (running) {
                    EtaLoadingSlot(
                        progress = null,
                        modifier = Modifier.padding(end = 8.dp),
                        size = 18.dp,
                    )
                }
                Switch(checked = task.enabled, onCheckedChange = onToggle)
            }
            Row(
                modifier = Modifier.padding(top = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = statusLabel(task),
                    style = MaterialTheme.typography.bodySmall,
                    color = statusColor(task.lastStatus),
                    modifier = Modifier.weight(1f),
                )
                AssistChip(
                    onClick = onRunNow,
                    label = { Text(stringResource(R.string.scheduled_action_run_now)) },
                    leadingIcon = {
                        Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                    },
                )
                IconButton(onClick = onDelete) {
                    Icon(
                        imageVector = Icons.Rounded.Delete,
                        contentDescription = stringResource(R.string.scheduled_action_delete),
                    )
                }
            }
        }
    }
}

@Composable
private fun statusColor(status: ScheduledTaskRunStatus?) = when (status) {
    ScheduledTaskRunStatus.RUNNING -> MaterialTheme.colorScheme.primary
    ScheduledTaskRunStatus.FAILED, ScheduledTaskRunStatus.TIMEOUT -> MaterialTheme.colorScheme.error
    ScheduledTaskRunStatus.DELIVERED -> MaterialTheme.colorScheme.tertiary
    else -> MaterialTheme.colorScheme.onSurfaceVariant
}

private fun scheduleLabel(task: ScheduledTask): String {
    val next = task.nextRunAt
    val kind = task.schedule.kind.name.lowercase(Locale.ROOT)
    if (next == null) return kind
    val text = SimpleDateFormat("MM-dd HH:mm", Locale.getDefault()).format(Date(next))
    return "$kind · $text"
}

private fun statusLabel(task: ScheduledTask): String {
    val status = task.lastStatus?.name?.lowercase(Locale.ROOT) ?: "—"
    if (task.lastSummary.isBlank()) return status
    return "$status · ${task.lastSummary.take(60)}"
}
