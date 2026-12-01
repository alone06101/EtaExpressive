package io.github.mangi.eta.data.repository

import android.content.Context
import androidx.core.util.AtomicFile
import io.github.mangi.eta.data.model.ScheduledTask
import io.github.mangi.eta.data.model.ScheduledTaskRun
import java.io.File
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** 定时任务的磁盘快照：任务与运行记录放在同一个文件里，便于整体回滚。 */
@Serializable
internal data class ScheduledTaskSnapshot(
    val version: Int = 1,
    val tasks: List<ScheduledTask> = emptyList(),
    val runs: List<ScheduledTaskRun> = emptyList(),
)

/**
 * 定时任务的独立存储。
 *
 * 不接 Room：本仓 CI 要求 `app/schemas` 与实体一起提交，而定时任务表只需要两张、
 * 读写都很简单，用独立 JSON 文件可以完全避开 schema 版本与迁移风险；主库结构不受影响。
 *
 * 写入走 [AtomicFile]：先写临时文件再原子替换，断电或进程被杀时不会留下半个 JSON
 * 让下次启动读到空任务列表。
 */
internal object ScheduledTaskStore {
    private const val FILE_NAME = "scheduled_tasks.json"

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        prettyPrint = false
    }

    private fun file(context: Context): File = File(context.filesDir, FILE_NAME)

    @Synchronized
    fun read(context: Context): ScheduledTaskSnapshot {
        val target = file(context)
        if (!target.exists()) return ScheduledTaskSnapshot()
        return runCatching {
            json.decodeFromString(ScheduledTaskSnapshot.serializer(), target.readText())
        }.getOrElse { ScheduledTaskSnapshot() }
    }

    @Synchronized
    fun write(context: Context, snapshot: ScheduledTaskSnapshot) {
        val atomic = AtomicFile(file(context))
        var stream = atomic.startWrite()
        try {
            stream.write(json.encodeToString(ScheduledTaskSnapshot.serializer(), snapshot).toByteArray())
            atomic.finishWrite(stream)
        } catch (t: Throwable) {
            atomic.failWrite(stream)
            throw t
        }
    }
}
