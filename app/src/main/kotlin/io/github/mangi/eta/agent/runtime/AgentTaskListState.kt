package io.github.mangi.eta.agent.runtime

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** 任务清单里的一项。 */
internal data class AgentTaskItem(
    val title: String,
    val status: AgentTaskStatus,
)

internal enum class AgentTaskStatus(val wire: String) {
    PENDING("pending"),
    RUNNING("running"),
    DONE("done"),
    ;

    companion object {
        fun parse(raw: String?): AgentTaskStatus = when (raw?.trim()?.lowercase()) {
            "running", "doing", "in_progress", "active" -> RUNNING
            "done", "completed", "complete", "finished" -> DONE
            else -> PENDING
        }
    }
}

/**
 * 实时任务清单：模型通过 update_task_list 写入，输入框上方的进度条订阅它。
 *
 * 进程内单例即可：同一时间只有一条 run 在推进清单；run 结束时由执行器清空，
 * 归档用的是消息里的历史记录，不依赖这里。
 */
internal object AgentTaskListState {
    private const val MAX_ITEMS = 20

    private val _tasks = MutableStateFlow<List<AgentTaskItem>>(emptyList())
    val tasks: StateFlow<List<AgentTaskItem>> = _tasks

    fun update(items: List<AgentTaskItem>) {
        // 去重：同一标题只保留第一次出现，避免模型重复上报把清单撑爆。
        _tasks.value = items
            .filter { it.title.isNotBlank() }
            .distinctBy { it.title.trim() }
            .take(MAX_ITEMS)
    }

    fun clear() {
        _tasks.value = emptyList()
    }

    fun summary(): Pair<Int, Int> {
        val list = _tasks.value
        return list.count { it.status == AgentTaskStatus.DONE } to list.size
    }
}
