package io.github.mangi.eta.data.repository

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import io.github.mangi.eta.data.model.ScheduledTask
import io.github.mangi.eta.data.model.ScheduledTaskRun
import io.github.mangi.eta.data.model.ScheduledTaskRunStatus
import io.github.mangi.eta.data.model.ScheduledTaskTriggerSource
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * 编辑页保存不能把运行态擦掉。
 *
 * 现场问题：编辑页拿的是打开页面时的快照，保存一次会把 lastStatus / lastRunAt /
 * consecutiveFailures 覆盖成 null/0，列表状态栏因此失真。
 */
@RunWith(RobolectricTestRunner::class)
class ScheduledTaskSaveKeepsRuntimeStateTest {

    private val context: Context get() = ApplicationProvider.getApplicationContext()

    @After
    fun tearDown() = runBlocking {
        ScheduledTaskRepository.deleteTask("save-keeps-runtime", context = context)
    }

    @Test
    fun saveKeepsRuntimeFieldsFromDisk() = runBlocking {
        val task = ScheduledTask(
            id = "save-keeps-runtime",
            name = "测试",
            prompt = "提醒我一下",
        )
        ScheduledTaskRepository.saveTask(task, context = context)

        // 模拟执行器写入运行态：连续两次失败（SCHEDULE 触发才计入熔断名额）
        repeat(2) { index ->
            ScheduledTaskRepository.recordRunFinished(
                run = ScheduledTaskRun(
                    id = "run-save-keeps-" + index,
                    taskId = task.id,
                    triggerSource = ScheduledTaskTriggerSource.SCHEDULE,
                    scheduledForAt = 1_800_000_000_000L,
                    startedAt = 1_799_999_000_000L,
                    finishedAt = 1_799_999_000_000L,
                    status = ScheduledTaskRunStatus.FAILED,
                    summary = "运行失败",
                ),
                advanceSchedule = true,
                nowMs = 1_800_000_000_000L,
                rescheduleAlarm = false,
                context = context,
            )
        }

        // 模拟编辑页拿着旧快照再次保存
        ScheduledTaskRepository.saveTask(task, context = context)

        val stored = ScheduledTaskRepository.getTask(task.id, context = context)
        assertNotNull(stored)
        assertEquals(ScheduledTaskRunStatus.FAILED, stored!!.lastStatus)
        assertEquals(1_799_999_000_000L, stored.lastRunAt)
        assertEquals("运行失败", stored.lastSummary)
        assertEquals(2, stored.consecutiveFailures)
    }
}
