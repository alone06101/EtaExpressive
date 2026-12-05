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
    const val MAX_ITEMS = 20

    private val _tasks = MutableStateFlow<List<AgentTaskItem>>(emptyList())
    val tasks: StateFlow<List<AgentTaskItem>> = _tasks

    /** 清单的写入者（通常是一条 run）。用来区分并发 run 与不同会话的进度。 */
    private val _owner = MutableStateFlow<String?>(null)
    val owner: StateFlow<String?> = _owner

    fun update(ownerId: String?, items: List<AgentTaskItem>) {
        // 去重：同一标题只保留第一次出现，避免模型重复上报把清单撑爆。
        // 同名步骤不丢弃：保留首次出现的位置，状态以最后一次上报为准。
        val merged = LinkedHashMap<String, AgentTaskItem>()
        items.filter { it.title.isNotBlank() }.forEach { item ->
            merged[item.title.trim()] = item.copy(title = item.title.trim())
        }
        val next = merged.values.toList().take(MAX_ITEMS)
        if (next.isEmpty()) return
        _owner.value = ownerId
        _tasks.value = next
    }

    /**
     * 只清自己那份：并发 run（父任务 + 子任务、或两个会话同时跑）时，
     * 任一 run 结束不能把别人的进度条一起清掉。
     */
    fun clear(ownerId: String? = null) {
        if (ownerId != null && _owner.value != null && _owner.value != ownerId) return
        _tasks.value = emptyList()
        _owner.value = null
    }

    fun summary(): Pair<Int, Int> {
        val list = _tasks.value
        return list.count { it.status == AgentTaskStatus.DONE } to list.size
    }
}
