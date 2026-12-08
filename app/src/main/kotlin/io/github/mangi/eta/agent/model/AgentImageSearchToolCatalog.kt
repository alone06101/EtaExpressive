package io.github.mangi.eta.agent.model

import org.json.JSONArray
import org.json.JSONObject

/**
 * 网络图片搜索工具（移植自上游 v4.2.0 的 PublicImageSearch）。
 *
 * 与 AgentMediaSearchToolCatalog 分工：那边搜本机相册（离线索引），这边搜网络图片。
 * 结果只回图片地址，不下载；展示交给富块。
 *
 * 描述刻意写短：全工具描述共享 47.5k token 的 prefix 预算（见 ContextOverheadBudgetTest）。
 */
internal object AgentImageSearchToolCatalog {
    const val IMAGE_SEARCH = "image_search"

    fun appendTo(tools: JSONArray) {
        tools.put(
            AgentToolSchema.function(
                name = IMAGE_SEARCH,
                description = "Search the web for images; returns image URLs with title and source site. " +
                    "Use when the user wants pictures rather than text. Do not download them, just show the URLs.",
                parameters = JSONObject()
                    .put("type", "object")
                    .put(
                        "properties",
                        JSONObject()
                            .put("query", JSONObject()
                                .put("type", "string")
                                .put("description", "Search text."))
                            .put("count", JSONObject()
                                .put("type", "integer")
                                .put("description", "Max results, 1-12, default 6.")
                                .put("minimum", 1)
                                .put("maximum", 12))
                            .put("provider", JSONObject()
                                .put("type", "string")
                                .put("description", "auto, bing or pixiv.")
                                .put("enum", JSONArray().put("auto").put("bing").put("pixiv")))
                            .put("safe", JSONObject()
                                .put("type", "boolean")
                                .put("description", "Enable safe search.")),
                    )
                    .put("required", JSONArray().put("query")),
            ),
        )
    }
}
