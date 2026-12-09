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
                // 描述刻意压到一句：全工具 schema 共享 6150 token 的常驻前缀预算。
                // 预算敏感：这句要同时做到「找图不是生图」和「只回地址」，所以不能再短。
                // 预算上这条工具跟浏览器组走，不常驻，可以多写两句把展示方式钉死。
                description = "Find EXISTING web images (not image generation). Returns image URLs and a " +
                    "ready-made display_block: paste that block into your reply as-is so the images render " +
                    "as a gallery. Do not download or re-encode them.",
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
                                .put("description", "1-12, default 6.")
                                .put("minimum", 1)
                                .put("maximum", 12))
                            .put("provider", JSONObject()
                                .put("type", "string")
                                .put("description", "auto, bing or pixiv.")
                                .put("enum", JSONArray().put("auto").put("bing").put("pixiv")))
                            .put("safe", JSONObject()
                                .put("type", "boolean")
                                .put("description", "Safe search.")),
                    )
                    .put("required", JSONArray().put("query")),
            ),
        )
    }
}
