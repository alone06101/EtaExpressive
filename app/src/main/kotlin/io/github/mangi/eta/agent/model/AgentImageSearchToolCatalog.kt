package io.github.mangi.eta.agent.model

import org.json.JSONArray
import org.json.JSONObject

/**
 * 网络图片搜索工具（移植自上游 v4.2.0 的 PublicImageSearch）。
 *
 * 与 AgentMediaSearchToolCatalog 的分工：
 *  - semantic_search_media 搜本机相册/文件（离线向量索引）；
 *  - image_search 搜网络上的图（Bing 图搜、Pixiv），返回可直接展示的图片 URL。
 *
 * 结果只回图片地址与元数据，不下载：展示由富块（eta-gallery）负责，
 * 需要下载时交给已有的文件/图片工具链。
 */
internal object AgentImageSearchToolCatalog {
    const val IMAGE_SEARCH = "image_search"

    fun appendTo(tools: JSONArray) {
        tools.put(
            AgentToolSchema.function(
                name = IMAGE_SEARCH,
                description = "Search the public web for images. Returns image URLs with title, size and " +
                    "source site. query is the search text; count caps results (default 6, max 12); " +
                    "provider is auto (default), bing or pixiv - pixiv needs a stored cookie and may return " +
                    "nothing when it is missing; safe=true enables the provider safe-search filter. " +
                    "Use it when the user asks for pictures of something rather than a text answer; " +
                    "do not download the images, just show the returned URLs. " +
                    "If the provider rejects the request, report the failure instead of inventing links.",
                parameters = JSONObject()
                    .put("type", "object")
                    .put(
                        "properties",
                        JSONObject()
                            .put("query", JSONObject()
                                .put("type", "string")
                                .put("description", "What to search for, for example md3 style teal wallpaper."))
                            .put("count", JSONObject()
                                .put("type", "integer")
                                .put("description", "How many images to return (default 6, max 12).")
                                .put("minimum", 1)
                                .put("maximum", 12))
                            .put("provider", JSONObject()
                                .put("type", "string")
                                .put("description", "Image backend: auto, bing or pixiv.")
                                .put("enum", JSONArray().put("auto").put("bing").put("pixiv")))
                            .put("safe", JSONObject()
                                .put("type", "boolean")
                                .put("description", "Enable the provider safe-search filter (default false).")),
                    )
                    .put("required", JSONArray().put("query")),
            ),
        )
    }
}
