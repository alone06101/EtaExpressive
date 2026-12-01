package io.github.mangi.eta.data.repository

import android.content.Context
import io.github.mangi.eta.data.model.ScheduledTask
import io.github.mangi.eta.data.model.ScheduledTaskRun
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 定时任务仓库：把 [ScheduledTaskStore] 的整文件读写包成按任务粒度的操作。
 *
 * 所有函数都在 IO 线程执行，调用方不需要自己切线程；读改写之间的互斥由
 * [ScheduledTaskStore] 的同步方法保证。
 */
internal object ScheduledTaskRepository {
    /** 每个任务最多保留的运行记录条数，避免长期任务把文件撑大。 */
    private const val MAX_RUNS_PER_TASK = 100

    suspend fun tasks(context: Context): List<ScheduledTask> = withContext(Dispatchers.IO) {
        ScheduledTaskStore.read(context).tasks.sortedByDescending { it.updatedAt }
    }

    suspend fun getTask(context: Context, taskId: String): ScheduledTask? = withContext(Dispatchers.IO) {
        ScheduledTaskStore.read(context).tasks.firstOrNull { it.id == taskId }
    }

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

    suspend fun delete(context: Context, taskId: String) = withContext(Dispatchers.IO) {
        val snapshot = ScheduledTaskStore.read(context)
        ScheduledTaskStore.write(
            context,
            snapshot.copy(
                tasks = snapshot.tasks.filterNot { it.id == taskId },
                runs = snapshot.runs.filterNot { it.taskId == taskId },
            ),
        )
    }

    /** 到点且启用中的任务；[nowMs] 之后才到期的不会返回。 */
    suspend fun dueTasks(context: Context, nowMs: Long): List<ScheduledTask> = withContext(Dispatchers.IO) {
        ScheduledTaskStore.read(context).tasks
            .filter { it.enabled && (it.nextRunAt ?: Long.MAX_VALUE) <= nowMs }
            .sortedBy { it.nextRunAt ?: Long.MAX_VALUE }
    }

    /** 启用中任务里最早的下一次到期时间，用于同步系统闹钟。 */
    suspend fun nextDueAt(context: Context): Long? = withContext(Dispatchers.IO) {
        ScheduledTaskStore.read(context).tasks
            .filter { it.enabled }
            .mapNotNull { it.nextRunAt }
            .minOrNull()
    }

    /** 启用中且已排期的任务里最早到期的一个，供单一主闹钟使用。 */
    suspend fun nextEnabledTask(context: Context): ScheduledTask? = withContext(Dispatchers.IO) {
        ScheduledTaskStore.read(context).tasks
            .filter { it.enabled && it.nextRunAt != null }
            .minByOrNull { it.nextRunAt ?: Long.MAX_VALUE }
    }

    /** 只改排期/状态字段，避免覆盖运行期被其它入口改过的内容（如 memo）。 */
    suspend fun updateScheduleState(
        context: Context,
        taskId: String,
        nextRunAt: Long?,
        lastRunAt: Long? = null,
        lastStatus: io.github.mangi.eta.data.model.ScheduledTaskRunStatus? = null,
        lastSummary: String? = null,
        consecutiveFailures: Int? = null,
        autoDisabledReason: String? = null,
        enabled: Boolean? = null,
    ) = withContext(Dispatchers.IO) {
        val snapshot = ScheduledTaskStore.read(context)
        val now = System.currentTimeMillis()
        val next = snapshot.tasks.map { task ->
            if (task.id != taskId) {
                task
            } else {
                task.copy(
                    nextRunAt = nextRunAt,
                    lastRunAt = lastRunAt ?: task.lastRunAt,
                    lastStatus = lastStatus ?: task.lastStatus,
                    lastSummary = lastSummary ?: task.lastSummary,
                    consecutiveFailures = consecutiveFailures ?: task.consecutiveFailures,
                    autoDisabledReason = autoDisabledReason,
                    enabled = enabled ?: task.enabled,
                    updatedAt = now,
                )
            }
        }
        ScheduledTaskStore.write(context, snapshot.copy(tasks = next))
    }

    suspend fun updateMemo(context: Context, taskId: String, memo: String) = withContext(Dispatchers.IO) {
        val snapshot = ScheduledTaskStore.read(context)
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
        ScheduledTaskStore.write(context, snapshot.copy(tasks = next))
    }

    suspend fun recordRun(context: Context, run: ScheduledTaskRun) = withContext(Dispatchers.IO) {
        val snapshot = ScheduledTaskStore.read(context)
        val merged = (snapshot.runs.filterNot { it.id == run.id } + run)
            .sortedByDescending { it.startedAt }
        ScheduledTaskStore.write(context, snapshot.copy(runs = trimPerTask(merged)))
    }

    suspend fun runs(context: Context, taskId: String, limit: Int = 50): List<ScheduledTaskRun> =
        withContext(Dispatchers.IO) {
            ScheduledTaskStore.read(context).runs
                .filter { it.taskId == taskId }
                .sortedByDescending { it.startedAt }
                .take(limit)
        }

    suspend fun runningRuns(context: Context): List<ScheduledTaskRun> = withContext(Dispatchers.IO) {
        ScheduledTaskStore.read(context).runs.filter { it.status.wireValue == "running" }
    }

    private fun trimPerTask(runs: List<ScheduledTaskRun>): List<ScheduledTaskRun> {
        val kept = ArrayList<ScheduledTaskRun>(runs.size)
        runs.groupBy { it.taskId }.forEach { (_, group) ->
            kept += group.sortedByDescending { it.startedAt }.take(MAX_RUNS_PER_TASK)
        }
        return kept.sortedByDescending { it.startedAt }
    }
}
