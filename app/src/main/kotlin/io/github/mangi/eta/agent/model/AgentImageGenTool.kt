package io.github.mangi.eta.agent.model

import android.content.Context
import io.github.mangi.eta.agent.media.AgentChatImageCache
import io.github.mangi.eta.agent.runtime.AgentRunController
import java.io.File
import java.util.concurrent.CancellationException
import org.json.JSONArray
import org.json.JSONObject
import io.github.mangi.eta.core.AndroidAgentLogger
import io.github.mangi.eta.data.repository.ProviderRepository
import io.github.mangi.eta.data.repository.RuntimeConfigRepository
import kotlinx.coroutines.runBlocking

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
    fun generate(prompt: String, size: String?): AgentModelClient.ToolResult =
        // 同一批里并发调用会立刻撞上游限流；这里进程级串行，多张图自然排队。
        synchronized(generationLock) { generateSerial(prompt, size) }

    private fun generateSerial(prompt: String, size: String?): AgentModelClient.ToolResult {
        val trimmed = prompt.trim()
        if (trimmed.isEmpty()) return failure("prompt_required", "请提供图片描述")
        // 生图必须打生图端点：直接拿会话模型（比如 DeepSeek）会打到 /images/generations 并 404。
        val imageConfig = AgentImageConfigResolver.resolve(main)
            ?: return failure(
                "image_provider_missing",
                "当前模型不支持生图，也没有可用的生图模型。请在模型提供商里添加一个生图模型" +
                    "（如 gemini-*-image、qwen-image、seedream、Kolors、gpt-image、flux）。",
            )
        AndroidAgentLogger.info("generate_image: model=${imageConfig.model} base=${imageConfig.baseUrl}")
        // 失败提示要指明「是哪个模型」：只写「请检查模型配置」用户无从下手。
        val modelLabel = imageConfig.providerName.ifBlank { imageConfig.baseUrl } +
            " / " + imageConfig.model
        // 429 = 服务端拒收、未生成：在工具层退避重试（2s / 4s / 8s 三档）。
        // 放在这里而不是 client：client 的「零重试」是防重复计费的契约，且被参数测试钉死。
        val client = AgentImageGenerationClient(runController = controller)
        var attempt = 0
        var generated: AgentImageGenerationClient.Result? = null
        while (generated == null) {
            try {
                generated = client.generate(
                    config = imageConfig,
                    prompt = trimmed,
                    options = AgentImageGenerationOptions(size = normalizeImageSize(size)),
                )
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Throwable) {
                val errorMessage = error.message.orEmpty()
                val rateLimited = errorMessage.contains("HTTP429") || errorMessage.contains("HTTP 429")
                if (!rateLimited || attempt == MAX_RATE_LIMIT_RETRIES) {
                    if (rateLimited) {
                        return failure(
                            "image_rate_limited",
                            "上游生图接口限流（HTTP 429，模型 $modelLabel）：本次请求已被拒收，未生成也未计费。" +
                                "已按 2、4、8 秒重试 3 次仍未放行——等 10 到 30 秒再试，" +
                                "或把一次生成的张数降到 1 张。",
                        )
                    }
                    return failure(
                        "image_generation_failed",
                        "生图失败（模型 $modelLabel）：" + errorMessage.take(200).ifBlank { "未返回原因" },
                    )
                }
                controller.throwIfCancelled()
                // 限流窗口通常按分钟计，只等一两秒容易连撞；这里按 2 / 4 / 8 秒递增。
                val waitMs = 2_000L * (1L shl attempt)
                AndroidAgentLogger.info(
                    "generate_image: HTTP429 限流，等待 " + waitMs + "ms 后重试 attempt=" + (attempt + 1),
                )
                try {
                    Thread.sleep(waitMs)
                } catch (interrupted: InterruptedException) {
                    Thread.currentThread().interrupt()
                    return failure(
                        "image_generation_failed",
                        "生图失败（模型 $modelLabel）：" + errorMessage.take(200).ifBlank { "未返回原因" },
                    )
                }
                attempt += 1
            }
        }
        val result = generated
        if (result.images.isEmpty()) return failure("image_generation_empty", "生图未返回图片")
        val cache = AgentChatImageCache(context)
        val staged = result.images.mapIndexedNotNull { index, image ->
            controller.throwIfCancelled()
            val ext = AgentImageGenerationParser.extensionForMime(image.mimeType)
            cache.stageGenerated(image.bytes, "generated-" + (index + 1) + "." + ext)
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

    /** 生图串行锁：避免同批并发调用把上游打到 429。 */
    private val generationLock = Any()

    /** 429 限流的最大重试次数（不含首次请求）。 */
    private val MAX_RATE_LIMIT_RETRIES = 3

    /**
     * 尺寸白名单：上游只接受少数几档，模型常写 1080x2400 这类被拒的值。
     * 按「已知支持集合 + 就近按方向取档」纠正，省掉一次失败往返。
     */
    private fun normalizeImageSize(raw: String?): String? {
        val value = raw?.trim()?.lowercase()?.replace(" ", "").orEmpty()
        if (value.isEmpty()) return null
        // 比例形式（9:16）也要落成像素：上游对 size 只认具体宽高，传比例会回 Invalid image_size。
        if (value.contains(":")) {
            val ratioParts = value.split(":")
            val rw = ratioParts.getOrNull(0)?.toIntOrNull()
            val rh = ratioParts.getOrNull(1)?.toIntOrNull()
            if (rw == null || rh == null || rw <= 0 || rh <= 0) return value
            return when {
                rw == rh -> "1024x1024"
                rh * 3 == rw * 4 -> "1024x1536"
                rh * 4 == rw * 3 -> "1536x1024"
                rh * 9 == rw * 16 -> "720x1440"
                rh * 16 == rw * 9 -> "1536x1024"
                rh > rw -> "720x1440"
                else -> "1536x1024"
            }
        }
        val parts = value.split("x", "*", "×")
        if (parts.size != 2) return value
        val width = parts[0].toIntOrNull() ?: return value
        val height = parts[1].toIntOrNull() ?: return value
        val supported = setOf(
            1024 to 1024, 1536 to 1024, 1024 to 1536,
            1792 to 1024, 1024 to 1792, 720 to 1440, 720 to 1280, 1280 to 720,
        )
        if ((width to height) in supported) return value
        return when {
            width == height -> "1024x1024"
            height in (width + 1)..Int.MAX_VALUE -> "720x1440"
            else -> "1536x1024"
        }
    }

    private fun failure(code: String, message: String): AgentModelClient.ToolResult =
        AgentModelClient.ToolResult(
            content = JSONObject().put("ok", false).put("code", code).put("message", message).toString(),
        )
}
