package io.github.mangi.eta.agent.community

import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request

/** 社区提示词索引地址处理：只收 https 的 `.json`，相对路径以索引所在目录为基准。 */
internal object CommunityPromptUrls {
    const val DEFAULT_INDEX_URL =
        "https://raw.githubusercontent.com/alone06101/EtaExpressive/main/community/prompts/index.json"

    fun normalizeIndexUrl(raw: String): HttpUrl {
        val url = raw.trim().toHttpUrlOrNull()
            ?: throw CommunityPromptException("索引地址不是合法 URL：$raw")
        if (url.scheme != "https") throw CommunityPromptException("索引地址必须是 https：$raw")
        if (!url.encodedPath.lowercase().endsWith(".json")) {
            throw CommunityPromptException("索引地址必须是 .json：$raw")
        }
        return url
    }

    fun resolve(indexUrl: HttpUrl, downloadPath: String): HttpUrl {
        val path = downloadPath.trim()
        if (path.startsWith("/") || path.contains("://") || path.split('/').any { it == ".." || it == "." || it.isEmpty() }) {
            throw CommunityPromptException("downloadPath 路径越界：$downloadPath")
        }
        if (!path.lowercase().endsWith(".json")) {
            throw CommunityPromptException("downloadPath 不是 .json：$downloadPath")
        }
        val dir = indexUrl.encodedPath.substringBeforeLast('/', "")
        return indexUrl.newBuilder().encodedPath("$dir/$path").build()
    }
}

/**
 * 社区提示词抓取：拉索引 + 按条目拉正文，单响应体积上限 [MAX_BYTES]。
 * 不复用缓存目录（提示词只有几 KB），也不跟随跨域重定向（`followRedirects(false)` 由调用方客户端决定）。
 */
internal class CommunityPromptSource(
    baseClient: OkHttpClient,
    private val indexUrl: HttpUrl = CommunityPromptUrls.normalizeIndexUrl(CommunityPromptUrls.DEFAULT_INDEX_URL),
) {
    private val client = baseClient

    fun indexUrl(): HttpUrl = indexUrl

    fun fetchIndex(): List<CommunityPromptEntry> =
        CommunityPromptIndexParser.parse(getText(indexUrl))

    fun fetchPreset(entry: CommunityPromptEntry): String =
        getText(CommunityPromptUrls.resolve(indexUrl, entry.downloadPath))

    private fun getText(url: HttpUrl): String {
        val request = Request.Builder().url(url).header("User-Agent", USER_AGENT).get().build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw CommunityPromptException("拉取失败（HTTP ${response.code}）：$url")
            }
            val body = response.body ?: throw CommunityPromptException("响应为空：$url")
            val declared = body.contentLength()
            if (declared > MAX_BYTES) throw CommunityPromptException("响应过大（${declared} 字节）：$url")
            val bytes = body.bytes()
            if (bytes.size > MAX_BYTES) throw CommunityPromptException("响应过大（${bytes.size} 字节）：$url")
            return bytes.decodeToString()
        }
    }

    private companion object {
        const val MAX_BYTES = 512L * 1024
        const val USER_AGENT = "EtaCommunityPrompts/1.0"
    }
}
