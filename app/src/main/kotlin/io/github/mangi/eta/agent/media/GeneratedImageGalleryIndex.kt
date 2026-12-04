package io.github.mangi.eta.agent.media

import android.content.Context
import java.io.File

/** 一张由模型生成的图片（本地画廊条目）。 */
internal data class GeneratedGalleryImage(
    val conversationId: String,
    val file: File,
    val sizeBytes: Long,
    val modifiedAt: Long,
)

/**
 * 本地画廊索引：扫描聊天图片缓存目录，只挑出模型生成的图片。
 *
 * 生成图落盘时文件名带 generated- 前缀（AgentChatImageCache.stage 的 displayName），
 * 用户上传的附件不带，因而不会混进画廊。按修改时间倒序，最新的排在最前。
 */
internal object GeneratedImageGalleryIndex {
    private const val MARKER = "generated-"
    private val EXTENSIONS = setOf("png", "jpg", "jpeg", "webp")

    fun scan(root: File): List<GeneratedGalleryImage> {
        if (!root.isDirectory) return emptyList()
        return root.walkTopDown()
            .filter { it.isFile && it.name.contains(MARKER) && it.extension.lowercase() in EXTENSIONS }
            .map {
                GeneratedGalleryImage(
                    conversationId = it.parentFile?.name.orEmpty(),
                    file = it,
                    sizeBytes = it.length(),
                    modifiedAt = it.lastModified(),
                )
            }
            .sortedByDescending { it.modifiedAt }
            .toList()
    }

    fun scan(context: Context): List<GeneratedGalleryImage> {
        val app = context.applicationContext
        val persistent = scan(File(app.filesDir, AgentChatImageCache.GENERATED_DIRECTORY))
        if (persistent.isNotEmpty()) return persistent
        // 兼容：旧版把生成图放在缓存里，迁移之前仍能看到。
        return scan(File(app.cacheDir, AgentChatImageCache.CACHE_DIRECTORY))
    }
}
