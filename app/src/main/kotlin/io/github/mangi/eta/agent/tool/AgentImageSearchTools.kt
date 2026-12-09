package io.github.mangi.eta.agent.tool

import io.github.mangi.eta.agent.web.ImageSearchItem
import io.github.mangi.eta.agent.web.PublicImageSearch
import io.github.mangi.eta.agent.web.WebHttpTransport
import org.json.JSONArray
import org.json.JSONObject

/**
 * 网络图片检索工具的执行体。
 *
 * 只回图片地址与元信息，不下载图片：展示交给富块（imagegrid），
 * 下载由聊天图片链路按需进行（带 Referer/Cookie 与磁盘缓存）。
 *
 * 默认走 Bing 图片公开检索页；明确要求 Pixiv 且内置浏览器已登录时走登录态通道，
 * 失败自动回退公开检索——这部分逻辑全在 PublicImageSearch 里，这里只做参数与结果整形。
 */
internal class AgentImageSearchTools(
    private val transport: WebHttpTransport,
) {
    fun execute(args: JSONObject): String {
        val query = args.optString("query").trim()
        if (query.isEmpty()) {
            return error("IMAGE_SEARCH_EMPTY_QUERY", "请给出要搜索的图片关键词")
        }
        val count = args.optInt("count", DEFAULT_COUNT).coerceIn(1, MAX_COUNT)
        val provider = args.optString("provider", "auto").trim().lowercase()

        val page = runCatching {
            PublicImageSearch.search(
                transport = transport,
                query = query,
                maxResults = count,
                source = if (provider == "pixiv") "pixiv" else "web",
            )
        }.getOrElse { failure ->
            return error(
                "IMAGE_SEARCH_FAILED",
                "图片搜索失败：" + (failure.message ?: failure.javaClass.simpleName),
            )
        }

        if (page.results.isEmpty()) {
            return JSONObject()
                .put("ok", true)
                .put("query", query)
                .put("provider", page.provider)
                .put("items", JSONArray())
                .put("count", 0)
                .put("note", "没有找到图片，可以换个关键词或改用英文再试")
                .toString()
        }

        val items = JSONArray()
        page.results.forEach { item ->
            items.put(item.toJson())
        }
        return JSONObject()
            .put("ok", true)
            .put("query", query)
            .put("provider", page.provider)
            .put("items", items)
            .put("count", page.results.size)
            .put("limited", page.limited)
            // 直接把可渲染的画廊块拼好：模型照抄就能出图，不必自己拼 JSON。
            // 只列 URL 对用户没用——聊天里能直接看图的形态是 imagegrid 块。
            .put("display_block", buildDisplayBlock(query, page.results))
            .toString()
    }

    /**
     * 生成可直接贴进回复的 imagegrid 块。
     *
     * 内容按 ImageGridSpec 的字段走（title / items[url, caption, aspectRatio]），
     * 模型把这段原样放进回复，渲染层就会出可滑动的画廊。
     */
    private fun buildDisplayBlock(query: String, results: List<ImageSearchItem>): String {
        val items = JSONArray()
        results.forEach { item ->
            val ratio: Any = item.aspectRatio?.takeIf { it > 0f }
                ?: if (item.width != null && item.height != null && item.height > 0) {
                    item.width.toFloat() / item.height.toFloat()
                } else {
                    JSONObject.NULL
                }
            items.put(
                JSONObject()
                    .put("url", item.url)
                    .put("caption", item.title.take(60))
                    .put("aspectRatio", ratio),
            )
        }
        val payload = JSONObject()
            .put("title", query + " · " + results.size + " 张")
            .put("items", items)
            .toString()
        return FENCE + "imagegrid" + NEWLINE + payload + NEWLINE + FENCE
    }

    /**
     * 单条结果。
     *
     * fallback_url 与 referer 交给展示层与下载层：图床常要求 Referer，
     * 原图也可能需要降级到缩略图；不带这些字段，下游只能凭 URL 猜。
     */
    private fun ImageSearchItem.toJson(): JSONObject = JSONObject()
        .put("title", title)
        .put("url", url)
        .put("fallback_url", fallbackUrl ?: JSONObject.NULL)
        .put("source_site", sourceSite ?: JSONObject.NULL)
        .put("source_url", sourceUrl ?: JSONObject.NULL)
        .put("referer", referer ?: JSONObject.NULL)
        .put("author", author ?: JSONObject.NULL)
        .put("width", width ?: JSONObject.NULL)
        .put("height", height ?: JSONObject.NULL)
        .put("aspect_ratio", aspectRatio ?: JSONObject.NULL)

    private fun error(code: String, message: String): String =
        JSONObject().put("ok", false).put("code", code).put("message", message).toString()

    private companion object {
        const val DEFAULT_COUNT = 6
        const val MAX_COUNT = 12

        /** 三反引号围栏：分开写，避免与源文件里的 Kotlin 字符串转义打架。 */
        const val FENCE = "\u0060\u0060\u0060"
        const val NEWLINE = "\n"
    }
}
