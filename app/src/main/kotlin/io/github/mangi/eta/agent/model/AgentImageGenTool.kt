package io.github.mangi.eta.agent.model

import android.content.Context
import io.github.mangi.eta.agent.media.AgentChatImageCache
import io.github.mangi.eta.agent.runtime.AgentRunController
import java.io.File
import java.util.concurrent.CancellationException
import org.json.JSONArray
import org.json.JSONObject

/**
 * generate_image：让模型自己出图。
 *
 * 与界面上的「生图」按钮共用同一个客户端与落盘位置，生成结果会出现在聊天与本地画廊里。
 * 失败一律 fail-closed，不返回半成品。
 */
internal class AgentImageGenTool(
    private val context: Context,
    private val main: AgentModelClient.ModelConfig,
    private val controller: AgentRunController,
    private val conversationId: String,
) {
    fun generate(prompt: String, size: String?): AgentModelClient.ToolResult {
        val trimmed = prompt.trim()
        if (trimmed.isEmpty()) return failure("prompt_required", "请提供图片描述")
        val generated = try {
            AgentImageGenerationClient(runController = controller).generate(
                config = main,
                prompt = trimmed,
                options = AgentImageGenerationOptions(size = size?.takeIf { it.isNotBlank() }),
            )
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Throwable) {
            return failure("image_generation_failed", error.message?.take(200) ?: "生图失败")
        }
        if (generated.images.isEmpty()) return failure("image_generation_empty", "生图未返回图片")
        val cache = AgentChatImageCache(context)
        val staged = generated.images.mapIndexedNotNull { index, image ->
            controller.throwIfCancelled()
            val ext = AgentImageGenerationParser.extensionForMime(image.mimeType)
            cache.stage(conversationId, image.bytes, "generated-" + (index + 1) + "." + ext)
        }
        if (staged.isEmpty()) return failure("image_generation_empty", "生成图片未能落盘")
        val images = staged.map { reference ->
            val file = File(reference.absolutePath)
            AgentModelClient.ModelImage(
                reference = reference.absolutePath,
                mimeType = "image/png",
                bytes = file.length().coerceAtMost(Int.MAX_VALUE.toLong()).toInt(),
                source = "generate_image",
            )
        }
        val payload = JSONObject()
            .put("ok", true)
            .put("count", images.size)
            .put("paths", JSONArray(staged.map { it.absolutePath }))
            .put("display_note", "图片已直接渲染在聊天界面中，无需输出 Markdown 图片链接或本地路径。")
        return AgentModelClient.ToolResult(content = payload.toString(), images = images)
    }

    private fun failure(code: String, message: String): AgentModelClient.ToolResult =
        AgentModelClient.ToolResult(
            content = JSONObject().put("ok", false).put("code", code).put("message", message).toString(),
        )
}
