package io.github.mangi.eta.agent.model

import org.json.JSONArray
import org.json.JSONObject

/** generate_image 的能力声明；只在基础工具开启时并入目录。 */
internal object AgentImageGenToolCatalog {
    fun appendTo(tools: JSONArray) {
        tools.put(
            AgentToolSchema.function(
                name = "generate_image",
                description = "Generate an image from a text prompt with the currently selected image model " +
                    "(OpenAI Images compatible, xAI Grok, Volcengine Seedream, SiliconFlow, Gemini AI Studio or " +
                    "Alibaba Qwen-Image). The image is saved locally and rendered in the chat automatically; " +
                    "do not output Markdown image links or paths afterwards. Text-to-image only. " +
                    "Generate ONE image per call; for several images call this tool multiple times " +
                    "instead of firing them in parallel (calls are serialized to avoid upstream 429). " +
                    "Only use this when the user wants a NEW image created; to find existing pictures " +
                    "on the web use image_search.",
                parameters = JSONObject()
                    .put("type", "object")
                    .put(
                        "properties",
                        JSONObject()
                            .put(
                                "prompt",
                                JSONObject().put("type", "string").put("maxLength", 4_000)
                                    .put("description", "What to draw; subject, style and composition help."),
                            )
                            .put(
                                "size",
                                JSONObject().put("type", "string").put("maxLength", 32)
                                    .put("description", "Optional size or aspect ratio, e.g. 1024x1024 or 16:9."),
                            ),
                    )
                    .put("required", JSONArray(listOf("prompt"))),
            ),
        )
    }
}
