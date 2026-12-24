package io.github.mangi.eta.agent.goal

import java.io.File
import java.security.MessageDigest
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/** Runtime 的工具执行与续跑判断只依赖这个接口；文件落盘实现见 [FileConversationTaskStore]。 */
internal interface ConversationTaskStore {
    fun read(conversationId: String): ConversationTaskState

    /** 原子地读取—变换—写回；返回写回后的状态。变换结果与原状态相同时不写盘。 */
    fun update(
        conversationId: String,
        transform: (ConversationTaskState) -> ConversationTaskState,
    ): ConversationTaskState

    fun clear(conversationId: String)
}

/** 空 id 直接当没有状态（调用方多半是草稿态会话，还没落库）。 */
internal fun ConversationTaskStore.updateOrNull(
    conversationId: String?,
    transform: (ConversationTaskState) -> ConversationTaskState,
): ConversationTaskState {
    val id = conversationId?.trim().orEmpty()
    if (id.isEmpty()) return ConversationTaskState.EMPTY
    return update(id, transform)
}

/**
 * 每会话一个 JSON 文件（files/conversation_tasks/<sha256(会话 id)>.json）。
 *
 * 不接 Room：目标与任务列表是随对话走的临时状态，整文件替换即可，不需要迁移与 schema 版本。
 * 文件损坏按「没有状态」处理——坏一个会话的任务状态不该让整个对话无法继续。
 */
internal class FileConversationTaskStore(private val directory: File) : ConversationTaskStore {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    override fun read(conversationId: String): ConversationTaskState {
        val file = fileFor(conversationId) ?: return ConversationTaskState.EMPTY
        return parse(file)
    }

    override fun update(
        conversationId: String,
        transform: (ConversationTaskState) -> ConversationTaskState,
    ): ConversationTaskState {
        val file = fileFor(conversationId) ?: return ConversationTaskState.EMPTY
        val current = parse(file)
        val next = transform(current)
        if (next == current) return current
        write(file, next)
        return next
    }

    override fun clear(conversationId: String) {
        fileFor(conversationId)?.delete()
    }

    private fun fileFor(conversationId: String): File? {
        val id = conversationId.trim()
        if (id.isEmpty()) return null
        return File(directory, sha256Hex(id) + ".json")
    }

    private fun parse(file: File): ConversationTaskState {
        if (!file.isFile) return ConversationTaskState.EMPTY
        return runCatching { json.decodeFromString<ConversationTaskState>(file.readText()) }
            .getOrElse { ConversationTaskState.EMPTY }
    }

    private fun write(file: File, state: ConversationTaskState) {
        directory.mkdirs()
        val tmp = File(directory, file.name + ".tmp")
        tmp.writeText(json.encodeToString(state))
        if (!tmp.renameTo(file)) {
            file.writeText(tmp.readText())
            tmp.delete()
        }
    }

    companion object {
        fun directory(context: android.content.Context): File =
            File(context.filesDir, "conversation_tasks")

        private fun sha256Hex(text: String): String =
            MessageDigest.getInstance("SHA-256")
                .digest(text.toByteArray(Charsets.UTF_8))
                .joinToString("") { "%02x".format(it) }
    }
}
