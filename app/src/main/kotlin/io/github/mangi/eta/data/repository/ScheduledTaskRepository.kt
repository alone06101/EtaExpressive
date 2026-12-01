package io.github.mangi.eta.data.repository

import android.content.Context
import io.github.mangi.eta.R
import io.github.mangi.eta.agent.scheduler.ScheduledTaskAlarmScheduler
import io.github.mangi.eta.agent.scheduler.ScheduledTaskScheduleCalculator
import io.github.mangi.eta.core.AppStrings
import io.github.mangi.eta.data.model.ScheduledTask
import io.github.mangi.eta.data.model.ScheduledTaskRun
import io.github.mangi.eta.data.model.ScheduledTaskRunStatus
import io.github.mangi.eta.data.model.ScheduledTaskTriggerKind
import io.github.mangi.eta.data.model.ScheduledTaskTriggerSource
import java.time.ZoneId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 定时任务仓库：把 [ScheduledTaskStore] 的整文件读写包成按任务粒度的操作。
 *
 * 与上游的差别只在存储：上游走 Room DAO，这里走独立 JSON 快照；对外的方法名与语义
 * 保持一致，执行器、通知层、工具层可以原样调用。
 */
internal object ScheduledTaskRepository {
    /** 每个任务最多保留的运行记录条数，避免长期任务把文件撑大。 */
    private const val MAX_RUNS_PER_TASK = 100

    data class FinishedRunCommit(
        val task: ScheduledTask,
        val autoDisabledNow: Boolean,
    )

    suspend fun tasks(context: Context): List<ScheduledTask> = withContext(Dispatchers.IO) {
        ScheduledTaskStore.read(context).tasks.sortedByDescending { it.updatedAt }
    }

    suspend fun allTasks(context: Context? = null): List<ScheduledTask> = withContext(Dispatchers.IO) {
        val appContext = requireContext(context)
        ScheduledTaskStore.read(appContext).tasks.sortedByDescending { it.updatedAt }
    }

    suspend fun getTask(taskId: String, context: Context? = null): ScheduledTask? =
        withContext(Dispatchers.IO) {
            ScheduledTaskStore.read(requireContext(context)).tasks.firstOrNull { it.id == taskId }
        }

    suspend fun getTask(context: Context, taskId: String): ScheduledTask? = getTask(taskId, context)

    /** 新建或覆盖一个任务；返回落盘后的对象（时间戳已更新）。 */
    suspend fun upsert(context: Context, task: ScheduledTask): ScheduledTask = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val stored = task.copy(
            createdAt = if (task.createdAt == 0L) now else task.createdAt,
            updatedAt = now,
        )
        val snapshot = ScheduledTaskStore.read(context)
        val next = snapshot.tasks.filterNot { it.id == stored.id } + stored
        ScheduledTaskStore.write(context, snapshot.copy(tasks = next))
        stored
    }

    /**
     * 保存任务并按需重排闹钟。工具层会带 [nowMs] 与 [rescheduleAlarm]，
     * 与上游签名保持一致。
     */
    suspend fun saveTask(
        task: ScheduledTask,
        nowMs: Long = System.currentTimeMillis(),
        defaultZone: ZoneId = ZoneId.systemDefault(),
        rescheduleAlarm: Boolean = true,
        context: Context? = null,
    ): ScheduledTask = withContext(Dispatchers.IO) {
        val appContext = requireContext(context)
        // 编辑页拿的是打开时的快照：lastStatus / lastRunAt / lastSummary / consecutiveFailures
        // 必须保留磁盘上的最新值，否则保存一次就把「正在运行」擦成 null。
        val existing = ScheduledTaskStore.read(appContext).tasks.firstOrNull { it.id == task.id }
        val stored = task.copy(
            createdAt = existing?.createdAt ?: if (task.createdAt == 0L) nowMs else task.createdAt,
            lastRunAt = existing?.lastRunAt ?: task.lastRunAt,
            lastStatus = existing?.lastStatus ?: task.lastStatus,
            lastSummary = existing?.lastSummary ?: task.lastSummary,
            consecutiveFailures = existing?.consecutiveFailures ?: task.consecutiveFailures,
            autoDisabledReason = existing?.autoDisabledReason ?: task.autoDisabledReason,
            memo = if (task.memo.isBlank()) existing?.memo ?: task.memo else task.memo,
            updatedAt = nowMs,
            nextRunAt = if (task.enabled) {
                ScheduledTaskScheduleCalculator.computeNextRunAt(
                    schedule = task.schedule,
                    afterMs = nowMs,
                    quietHours = task.quietHours,
                    defaultZone = defaultZone,
                )
            } else {
                null
            },
        )
        val snapshot = ScheduledTaskStore.read(appContext)
        val next = snapshot.tasks.filterNot { it.id == stored.id } + stored
        ScheduledTaskStore.write(appContext, snapshot.copy(tasks = next))
        if (rescheduleAlarm) {
            ScheduledTaskAlarmScheduler.syncNextAlarm(appContext)
        }
        stored
    }

    suspend fun setEnabled(taskId: String, enabled: Boolean, context: Context? = null) =
        withContext(Dispatchers.IO) {
            val appContext = requireContext(context)
            val snapshot = ScheduledTaskStore.read(appContext)
            val now = System.currentTimeMillis()
            val next = snapshot.tasks.map { task ->
                if (task.id != taskId) {
                    task
                } else {
                    val nextRunAt = if (enabled) {
                        ScheduledTaskScheduleCalculator.computeNextRunAt(
                            schedule = task.schedule,
                            afterMs = now,
                            quietHours = task.quietHours,
                        )
                    } else {
                        null
                    }
                    task.copy(
                        enabled = enabled,
                        nextRunAt = nextRunAt,
                        autoDisabledReason = if (enabled) null else task.autoDisabledReason,
                        updatedAt = now,
                    )
                }
            }
            ScheduledTaskStore.write(appContext, snapshot.copy(tasks = next))
            ScheduledTaskAlarmScheduler.syncNextAlarm(appContext)
        }

    suspend fun deleteTask(
        taskId: String,
        rescheduleAlarm: Boolean = true,
        context: Context? = null,
    ) = withContext(Dispatchers.IO) {
        val appContext = requireContext(context)
        val snapshot = ScheduledTaskStore.read(appContext)
        ScheduledTaskStore.write(
            appContext,
            snapshot.copy(
                tasks = snapshot.tasks.filterNot { it.id == taskId },
                runs = snapshot.runs.filterNot { it.taskId == taskId },
            ),
        )
        if (rescheduleAlarm) {
            ScheduledTaskAlarmScheduler.syncNextAlarm(appContext)
        }
    }

    suspend fun delete(context: Context, taskId: String) = deleteTask(taskId = taskId, context = context)

    /** 到点且启用中的任务；[nowMs] 之后才到期的不会返回。 */
    suspend fun dueTasks(nowMs: Long = System.currentTimeMillis(), context: Context? = null): List<ScheduledTask> =
        withContext(Dispatchers.IO) {
            ScheduledTaskStore.read(requireContext(context)).tasks
                .filter { it.enabled && (it.nextRunAt ?: Long.MAX_VALUE) <= nowMs }
                .sortedBy { it.nextRunAt ?: Long.MAX_VALUE }
        }

    /** 启用中且已排期的任务里最早到期的一个，供单一主闹钟使用。 */
    suspend fun nextEnabledTask(context: Context? = null): ScheduledTask? = withContext(Dispatchers.IO) {
        ScheduledTaskStore.read(requireContext(context)).tasks
            .filter { it.enabled && it.nextRunAt != null }
            .minByOrNull { it.nextRunAt ?: Long.MAX_VALUE }
    }

    /** 启用中任务里最早的下一次到期时间。 */
    suspend fun nextDueAt(context: Context): Long? = withContext(Dispatchers.IO) {
        ScheduledTaskStore.read(context).tasks
            .filter { it.enabled }
            .mapNotNull { it.nextRunAt }
            .minOrNull()
    }

    /** 更新任务小记事本；任务不存在时返回 false（工具层据此回 TASK_NOT_FOUND）。 */
    suspend fun updateMemo(taskId: String, memo: String, context: Context? = null): Boolean =
        withContext(Dispatchers.IO) {
            val appContext = requireContext(context)
            val snapshot = ScheduledTaskStore.read(appContext)
            val now = System.currentTimeMillis()
            val next = snapshot.tasks.map { task ->
                if (task.id == taskId) {
                    task.copy(
                        memo = memo.take(ScheduledTask.MAX_MEMO_CHARS),
                        memoUpdatedAt = now,
                        updatedAt = now,
                    )
                } else {
                    task
                }
            }
            if (next.none { it.id == taskId }) return@withContext false
            ScheduledTaskStore.write(appContext, snapshot.copy(tasks = next))
            true
        }

    suspend fun recordRunStarted(run: ScheduledTaskRun, context: Context? = null) =
        withContext(Dispatchers.IO) {
            val appContext = requireContext(context)
            val snapshot = ScheduledTaskStore.read(appContext)
            val runs = (snapshot.runs.filterNot { it.id == run.id } + run).sortedByDescending { it.startedAt }
            val tasks = snapshot.tasks.map { task ->
                if (task.id == run.taskId) {
                    task.copy(
                        lastRunAt = run.startedAt,
                        lastStatus = ScheduledTaskRunStatus.RUNNING,
                        updatedAt = run.startedAt,
                    )
                } else {
                    task
                }
            }
            ScheduledTaskStore.write(appContext, snapshot.copy(tasks = tasks, runs = trimPerTask(runs)))
        }

    /**
     * 提交单次执行结果：写运行记录、更新任务状态、按需推进下一次触发时间，
     * 连续失败达阈值时自动熔断停用。返回提交后的任务快照与是否触发了熔断。
     */
    suspend fun recordRunFinished(
        run: ScheduledTaskRun,
        advanceSchedule: Boolean,
        nowMs: Long = System.currentTimeMillis(),
        defaultZone: ZoneId = ZoneId.systemDefault(),
        rescheduleAlarm: Boolean = true,
        context: Context? = null,
    ): FinishedRunCommit? = withContext(Dispatchers.IO) {
        val appContext = requireContext(context)
        val snapshot = ScheduledTaskStore.read(appContext)
        val current = snapshot.tasks.firstOrNull { it.id == run.taskId } ?: return@withContext null

        val nextFailures = when {
            run.status.isSuccess -> 0
            // 手动「立即试跑」是用户在验证，不该消耗熔断名额：否则连点几次失败就把任务停用。
            run.status.countsAsFailure && run.triggerSource != ScheduledTaskTriggerSource.MANUAL ->
                current.consecutiveFailures + 1
            else -> current.consecutiveFailures
        }
        val autoDisabled = run.status.countsAsFailure &&
            current.enabled &&
            nextFailures >= ScheduledTask.MAX_CONSECUTIVE_FAILURES
        val autoDisableReason = when {
            autoDisabled -> AppStrings.quantity(
                R.plurals.scheduled_auto_disabled_consecutive_failures,
                nextFailures,
                "连续失败 %1\$d 次，已自动暂停以避免反复耗电与重试",
                "连续失败 %1\$d 次，已自动暂停以避免反复耗电与重试",
                nextFailures,
            )
            run.status.isSuccess -> null
            else -> current.autoDisabledReason
        }

        val isOneShotFinished = advanceSchedule &&
            current.schedule.kind == ScheduledTaskTriggerKind.ONCE &&
            run.status != ScheduledTaskRunStatus.RUNNING
        val nextEnabled = !autoDisabled && !isOneShotFinished && current.enabled
        val nextRunAt = when {
            !nextEnabled -> null
            advanceSchedule -> ScheduledTaskScheduleCalculator.computeNextRunAt(
                schedule = current.schedule,
                afterMs = maxOf(nowMs, run.scheduledForAt ?: nowMs),
                quietHours = current.quietHours,
                defaultZone = defaultZone,
            )
            else -> current.nextRunAt
        }
        val updatedTask = current.copy(
            enabled = nextEnabled,
            nextRunAt = nextRunAt,
            lastRunAt = run.finishedAt ?: nowMs,
            lastStatus = run.status,
            lastSummary = run.summary.take(300),
            consecutiveFailures = nextFailures,
            autoDisabledReason = autoDisableReason,
            updatedAt = nowMs,
        )
        val runs = (snapshot.runs.filterNot { it.id == run.id } + run).sortedByDescending { it.startedAt }
        val tasks = snapshot.tasks.map { if (it.id == updatedTask.id) updatedTask else it }
        ScheduledTaskStore.write(appContext, snapshot.copy(tasks = tasks, runs = trimPerTask(runs)))
        if (rescheduleAlarm) {
            ScheduledTaskAlarmScheduler.syncNextAlarm(appContext)
        }
        FinishedRunCommit(task = updatedTask, autoDisabledNow = autoDisabled)
    }

    /** 进程重启或系统时间/时区变化：清理残留 running 状态并重算已启用任务的下次触发点。 */
    suspend fun reconcileAfterRestartOrClockChange(
        nowMs: Long = System.currentTimeMillis(),
        defaultZone: ZoneId = ZoneId.systemDefault(),
        recomputeAllSchedules: Boolean = false,
        rescheduleAlarm: Boolean = true,
        context: Context? = null,
    ) = withContext(Dispatchers.IO) {
        val appContext = requireContext(context)
        val snapshot = ScheduledTaskStore.read(appContext)
        val interruptedSummary = AppStrings.get(
            R.string.scheduled_run_interrupted_process_exit,
            "执行期间应用进程退出，任务已中断",
        )
        val runs = snapshot.runs.map { run ->
            if (run.status == ScheduledTaskRunStatus.RUNNING) {
                run.copy(
                    status = ScheduledTaskRunStatus.FAILED,
                    finishedAt = nowMs,
                    summary = run.summary.ifBlank { interruptedSummary },
                )
            } else {
                run
            }
        }
        val tasks = snapshot.tasks.map { task ->
            val wasRunning = task.lastStatus == ScheduledTaskRunStatus.RUNNING
            var updated = if (wasRunning) {
                task.copy(
                    lastStatus = ScheduledTaskRunStatus.FAILED,
                    lastSummary = task.lastSummary.ifBlank { interruptedSummary },
                    updatedAt = nowMs,
                )
            } else {
                task
            }
            if (updated.enabled) {
                val shouldRecompute = recomputeAllSchedules || updated.nextRunAt == null
                if (shouldRecompute) {
                    val recomputed = ScheduledTaskScheduleCalculator.computeNextRunAt(
                        schedule = updated.schedule,
                        afterMs = nowMs,
                        quietHours = updated.quietHours,
                        defaultZone = defaultZone,
                    )
                    updated = if (recomputed == null && updated.schedule.kind == ScheduledTaskTriggerKind.ONCE) {
                        updated.copy(enabled = false, nextRunAt = null, updatedAt = nowMs)
                    } else {
                        updated.copy(nextRunAt = recomputed, updatedAt = nowMs)
                    }
                }
            }
            updated
        }
        ScheduledTaskStore.write(appContext, snapshot.copy(tasks = tasks, runs = runs))
        if (rescheduleAlarm) {
            ScheduledTaskAlarmScheduler.syncNextAlarm(appContext)
        }
    }

    suspend fun recordRun(context: Context, run: ScheduledTaskRun) = withContext(Dispatchers.IO) {
        val snapshot = ScheduledTaskStore.read(context)
        val merged = (snapshot.runs.filterNot { it.id == run.id } + run).sortedByDescending { it.startedAt }
        ScheduledTaskStore.write(context, snapshot.copy(runs = trimPerTask(merged)))
    }

    suspend fun runs(taskId: String, limit: Int = 50, context: Context? = null): List<ScheduledTaskRun> =
        withContext(Dispatchers.IO) {
            ScheduledTaskStore.read(requireContext(context)).runs
                .filter { it.taskId == taskId }
                .sortedByDescending { it.startedAt }
                .take(limit)
        }

    suspend fun getRun(runId: String, context: Context? = null): ScheduledTaskRun? =
        withContext(Dispatchers.IO) {
            ScheduledTaskStore.read(requireContext(context)).runs.firstOrNull { it.id == runId }
        }

    suspend fun runningRuns(context: Context): List<ScheduledTaskRun> = withContext(Dispatchers.IO) {
        ScheduledTaskStore.read(context).runs.filter { it.status == ScheduledTaskRunStatus.RUNNING }
    }

    private fun requireContext(context: Context?): Context =
        context?.applicationContext ?: error("scheduled task repository requires a Context")

    private fun trimPerTask(runs: List<ScheduledTaskRun>): List<ScheduledTaskRun> {
        val kept = ArrayList<ScheduledTaskRun>(runs.size)
        runs.groupBy { it.taskId }.forEach { (_, group) ->
            kept += group.sortedByDescending { it.startedAt }.take(MAX_RUNS_PER_TASK)
        }
        return kept.sortedByDescending { it.startedAt }
    }
}
