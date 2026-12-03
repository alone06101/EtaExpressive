package io.github.mangi.eta.ui.screens.scheduled

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.AssistChip
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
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
import androidx.compose.ui.unit.dp
import io.github.mangi.eta.R
import io.github.mangi.eta.data.model.ScheduledTask
import io.github.mangi.eta.data.model.ScheduledTaskDeliveryMode
import io.github.mangi.eta.data.model.ScheduledTaskCapabilities
import io.github.mangi.eta.data.model.ScheduledTaskQuietHours
import io.github.mangi.eta.data.model.ScheduledTaskMisfirePolicy
import io.github.mangi.eta.data.model.ScheduledTaskSchedule
import io.github.mangi.eta.data.model.ScheduledTaskSessionMode
import io.github.mangi.eta.data.model.ScheduledTaskTriggerKind
import io.github.mangi.eta.data.repository.ScheduledTaskRepository
import java.util.UUID
import kotlinx.coroutines.launch
import io.github.mangi.eta.ui.adaptive.EtaDimens

/**
 * 定时任务编辑页（新建 / 修改同一个页面）。
 *
 * 与上游同样的字段面（名称、提示词、触发方式、交付方式、会话归属、超时、启停），
 * 但控件用本仓 Material 3 实现；复杂排期（Cron）以文本框输入，错误留给保存时的校验提示。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ScheduledTaskEditorScreen(
    taskId: String?,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var loaded by remember { mutableStateOf(taskId == null) }
    var name by remember { mutableStateOf("") }
    var prompt by remember { mutableStateOf("") }
    var enabled by remember { mutableStateOf(true) }
    var kind by remember { mutableStateOf(ScheduledTaskTriggerKind.DAILY) }
    var hour by remember { mutableStateOf("9") }
    var minute by remember { mutableStateOf("0") }
    var intervalMinutes by remember { mutableStateOf("60") }
    var cron by remember { mutableStateOf("") }
    var delivery by remember { mutableStateOf(ScheduledTaskDeliveryMode.ALWAYS) }
    var sessionMode by remember { mutableStateOf(ScheduledTaskSessionMode.ISOLATED) }
    var timeoutSeconds by remember { mutableStateOf("300") }
    var message by remember { mutableStateOf<String?>(null) }
    // 免打扰
    var quietEnabled by remember { mutableStateOf(false) }
    var quietStart by remember { mutableStateOf("23:00") }
    var quietEnd by remember { mutableStateOf("07:30") }
    // 能力裁剪
    var capBrowser by remember { mutableStateOf(true) }
    var capTerminal by remember { mutableStateOf(true) }
    var capDevice by remember { mutableStateOf(true) }
    var capGui by remember { mutableStateOf(false) }
    // 漏跑策略
    var misfire by remember { mutableStateOf(ScheduledTaskMisfirePolicy.RUN_ONCE_WITHIN_WINDOW) }
    // 备注
    var memo by remember { mutableStateOf("") }

    LaunchedEffect(taskId) {
        if (taskId != null && !loaded) {
            ScheduledTaskRepository.getTask(taskId, context)?.let { task ->
                name = task.name
                prompt = task.prompt
                enabled = task.enabled
                kind = task.schedule.kind
                hour = task.schedule.hour.toString()
                minute = task.schedule.minute.toString()
                intervalMinutes = task.schedule.intervalMinutes.toString()
                cron = task.schedule.cronExpression
                delivery = task.deliveryMode
                sessionMode = task.sessionMode
                timeoutSeconds = task.timeoutSeconds.toString()
                quietEnabled = task.quietHours.enabled
                quietStart = "%02d:%02d".format(task.quietHours.startHour, task.quietHours.startMinute)
                quietEnd = "%02d:%02d".format(task.quietHours.endHour, task.quietHours.endMinute)
                capBrowser = task.capabilities.browserTools
                capTerminal = task.capabilities.terminalTools
                capDevice = task.capabilities.deviceReadTools || task.capabilities.deviceActionTools
                capGui = task.capabilities.guiTools
                misfire = task.misfirePolicy
                memo = task.memo
            }
            loaded = true
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        stringResource(
                            if (taskId == null) R.string.scheduled_action_create else R.string.scheduled_edit_title,
                        ),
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
                    IconButton(onClick = {
                        val trimmedName = name.trim()
                        val trimmedPrompt = prompt.trim()
                        if (trimmedName.isEmpty() || trimmedPrompt.isEmpty()) {
                            message = context.getString(R.string.scheduled_error_name_and_prompt_required)
                            return@IconButton
                        }
                        if (kind == ScheduledTaskTriggerKind.CRON &&
                            io.github.mangi.eta.agent.scheduler.ScheduledTaskScheduleCalculator.computeNextRunAt(
                                schedule = ScheduledTaskSchedule(
                                    kind = ScheduledTaskTriggerKind.CRON,
                                    cronExpression = cron.trim(),
                                ),
                                afterMs = System.currentTimeMillis(),
                            ) == null
                        ) {
                            message = "Cron 表达式解析不出下一次触发时间，请检查写法"
                            return@IconButton
                        }
                        val schedule = ScheduledTaskSchedule(
                            kind = kind,
                            hour = hour.toIntOrNull()?.coerceIn(0, 23) ?: 9,
                            minute = minute.toIntOrNull()?.coerceIn(0, 59) ?: 0,
                            intervalMinutes = (intervalMinutes.toIntOrNull() ?: 60).coerceAtLeast(5),
                            cronExpression = cron.trim(),
                        )
                        val task = ScheduledTask(
                            id = taskId ?: UUID.randomUUID().toString(),
                            name = trimmedName,
                            prompt = trimmedPrompt,
                            enabled = enabled,
                            schedule = schedule,
                            deliveryMode = delivery,
                            sessionMode = sessionMode,
                            misfirePolicy = misfire,
                            quietHours = ScheduledTaskQuietHours(
                                enabled = quietEnabled,
                                startHour = quietStart.substringBefore(':').toIntOrNull()?.coerceIn(0, 23) ?: 23,
                                startMinute = quietStart.substringAfter(':').toIntOrNull()?.coerceIn(0, 59) ?: 0,
                                endHour = quietEnd.substringBefore(':').toIntOrNull()?.coerceIn(0, 23) ?: 7,
                                endMinute = quietEnd.substringAfter(':').toIntOrNull()?.coerceIn(0, 59) ?: 30,
                            ),
                            capabilities = ScheduledTaskCapabilities(
                                browserTools = capBrowser,
                                terminalTools = capTerminal,
                                deviceReadTools = capDevice,
                                deviceActionTools = capDevice,
                                guiTools = capGui,
                            ),
                            memo = memo.take(ScheduledTask.MAX_MEMO_CHARS),
                            timeoutSeconds = (timeoutSeconds.toIntOrNull() ?: 300)
                                .coerceIn(
                                    ScheduledTask.MIN_TIMEOUT_SECONDS,
                                    ScheduledTask.MAX_TIMEOUT_SECONDS,
                                ),
                        )
                        scope.launch {
                            ScheduledTaskRepository.saveTask(task, context = context)
                            onBack()
                        }
                    }) {
                        Icon(
                            imageVector = Icons.Rounded.Check,
                            contentDescription = stringResource(R.string.action_save),
                        )
                    }
                },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = EtaDimens.SpaceLg, vertical = EtaDimens.SpaceMd),
            verticalArrangement = Arrangement.spacedBy(EtaDimens.SpaceMd),
        ) {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text(stringResource(R.string.scheduled_field_name)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = prompt,
                onValueChange = { prompt = it },
                label = { Text(stringResource(R.string.scheduled_field_prompt)) },
                minLines = 4,
                modifier = Modifier.fillMaxWidth(),
            )

            Text(stringResource(R.string.scheduled_field_trigger), style = MaterialTheme.typography.titleSmall)
            Row(horizontalArrangement = Arrangement.spacedBy(EtaDimens.SpaceSm)) {
                listOf(
                    ScheduledTaskTriggerKind.DAILY to R.string.scheduled_trigger_daily,
                    ScheduledTaskTriggerKind.WEEKDAYS to R.string.scheduled_trigger_weekdays,
                    ScheduledTaskTriggerKind.INTERVAL to R.string.scheduled_trigger_interval,
                    ScheduledTaskTriggerKind.CRON to R.string.scheduled_trigger_cron,
                ).forEach { (value, labelRes) ->
                    FilterChip(
                        selected = kind == value,
                        onClick = { kind = value },
                        label = { Text(stringResource(labelRes)) },
                    )
                }
            }
            when (kind) {
                ScheduledTaskTriggerKind.INTERVAL -> OutlinedTextField(
                    value = intervalMinutes,
                    onValueChange = { intervalMinutes = it.filter(Char::isDigit) },
                    label = { Text(stringResource(R.string.scheduled_field_interval_minutes)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )

                ScheduledTaskTriggerKind.CRON -> OutlinedTextField(
                    value = cron,
                    onValueChange = { cron = it },
                    label = { Text(stringResource(R.string.scheduled_field_cron)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )

                else -> Row(horizontalArrangement = Arrangement.spacedBy(EtaDimens.SpaceSm)) {
                    OutlinedTextField(
                        value = hour,
                        onValueChange = { hour = it.filter(Char::isDigit).take(2) },
                        label = { Text(stringResource(R.string.scheduled_field_hour)) },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedTextField(
                        value = minute,
                        onValueChange = { minute = it.filter(Char::isDigit).take(2) },
                        label = { Text(stringResource(R.string.scheduled_field_minute)) },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            Text(stringResource(R.string.scheduled_field_delivery), style = MaterialTheme.typography.titleSmall)
            Row(horizontalArrangement = Arrangement.spacedBy(EtaDimens.SpaceSm)) {
                listOf(
                    ScheduledTaskDeliveryMode.ALWAYS to R.string.scheduled_delivery_always,
                    ScheduledTaskDeliveryMode.ON_CHANGE to R.string.scheduled_delivery_on_change,
                    ScheduledTaskDeliveryMode.SILENT to R.string.scheduled_delivery_silent,
                ).forEach { (value, labelRes) ->
                    AssistChip(
                        onClick = { delivery = value },
                        label = { Text(stringResource(labelRes)) },
                        leadingIcon = if (delivery == value) {
                            { Icon(Icons.Rounded.Check, contentDescription = null) }
                        } else {
                            null
                        },
                    )
                }
            }

            Text(stringResource(R.string.scheduled_field_session), style = MaterialTheme.typography.titleSmall)
            Row(horizontalArrangement = Arrangement.spacedBy(EtaDimens.SpaceSm)) {
                listOf(
                    ScheduledTaskSessionMode.ISOLATED to R.string.scheduled_session_isolated,
                    ScheduledTaskSessionMode.DEDICATED to R.string.scheduled_session_dedicated,
                ).forEach { (value, labelRes) ->
                    AssistChip(
                        onClick = { sessionMode = value },
                        label = { Text(stringResource(labelRes)) },
                        leadingIcon = if (sessionMode == value) {
                            { Icon(Icons.Rounded.Check, contentDescription = null) }
                        } else {
                            null
                        },
                    )
                }
            }

            OutlinedTextField(
                value = timeoutSeconds,
                onValueChange = { timeoutSeconds = it.filter(Char::isDigit).take(4) },
                label = { Text(stringResource(R.string.scheduled_field_timeout)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            Text("免打扰", style = MaterialTheme.typography.titleSmall)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("启用免打扰", modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                Switch(checked = quietEnabled, onCheckedChange = { quietEnabled = it })
            }
            if (quietEnabled) {
                Row(horizontalArrangement = Arrangement.spacedBy(EtaDimens.SpaceSm)) {
                    OutlinedTextField(
                        value = quietStart,
                        onValueChange = { quietStart = it },
                        label = { Text("开始") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedTextField(
                        value = quietEnd,
                        onValueChange = { quietEnd = it },
                        label = { Text("结束") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            Text("能力裁剪", style = MaterialTheme.typography.titleSmall)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("浏览器", modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                Switch(checked = capBrowser, onCheckedChange = { capBrowser = it })
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("终端", modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                Switch(checked = capTerminal, onCheckedChange = { capTerminal = it })
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("设备读取", modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                Switch(checked = capDevice, onCheckedChange = { capDevice = it })
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("GUI 操作（锁屏会被跳过）", modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                Switch(checked = capGui, onCheckedChange = { capGui = it })
            }

            Text("漏跑策略", style = MaterialTheme.typography.titleSmall)
            Row(horizontalArrangement = Arrangement.spacedBy(EtaDimens.SpaceSm)) {
                listOf(
                    ScheduledTaskMisfirePolicy.RUN_ONCE_WITHIN_WINDOW to "窗口内补跑一次",
                    ScheduledTaskMisfirePolicy.SKIP to "错过即跳过",
                ).forEach { (value, label) ->
                    AssistChip(
                        onClick = { misfire = value },
                        label = { Text(label) },
                        leadingIcon = if (misfire == value) {
                            { Icon(Icons.Rounded.Check, contentDescription = null) }
                        } else {
                            null
                        },
                    )
                }
            }

            OutlinedTextField(
                value = memo,
                onValueChange = { memo = it },
                label = { Text("备注（给小记事本，可留空）") },
                minLines = 2,
                modifier = Modifier.fillMaxWidth(),
            )

            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = stringResource(R.string.scheduled_field_enabled),
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.bodyLarge,
                )
                Switch(checked = enabled, onCheckedChange = { enabled = it })
            }

            message?.let { text ->
                Text(
                    text = text,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
    }
}
