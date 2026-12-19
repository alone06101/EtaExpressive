package io.github.mangi.eta.agent.meeting

import java.io.File
import java.util.UUID
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/**
 * 会议存储：一场一个 JSON 文件（files/meetings/<id>.json），与角色卡同款布局。
 *
 * 不接 Room：会议是纯数据资产，整文件替换即可，不需要迁移与 schema 版本。
 * 坏文件按「不存在」处理——一场会议的文件损坏不该让整个会议列表打不开。
 */
internal class MeetingStore(private val directory: File) {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    fun list(): List<Meeting> = directory.listFiles().orEmpty()
        .filter { it.isFile && it.name.endsWith(".json") }
        .mapNotNull { parse(it) }
        .sortedByDescending { it.updatedAtMs }

    fun load(id: String): Meeting? = parse(File(directory, "$id.json"))

    fun save(meeting: Meeting): Meeting {
        val stored = meeting.copy(id = meeting.id.ifBlank { UUID.randomUUID().toString() })
        directory.mkdirs()
        File(directory, "${stored.id}.json").writeText(json.encodeToString(stored))
        return stored
    }

    fun delete(id: String) {
        File(directory, "$id.json").delete()
    }

    private fun parse(file: File): Meeting? =
        runCatching { json.decodeFromString<Meeting>(file.readText()) }.getOrNull()

    companion object {
        fun directory(context: android.content.Context): File =
            File(context.filesDir, "meetings")
    }
}
