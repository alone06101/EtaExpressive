package io.github.mangi.eta.ui.components

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.MediaStore
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.mikepenz.markdown.utils.getUnescapedTextInNode
import io.github.mangi.eta.agent.media.AgentChatImageCache
import io.github.mangi.eta.agent.media.AgentVideoCodec
import io.github.mangi.eta.agent.media.MAX_AGENT_IMAGE_BYTES
import io.github.mangi.eta.agent.model.AgentHttpClient
import io.github.mangi.eta.agent.terminal.LinuxGuestPathResolver
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.Request
import org.intellij.markdown.IElementType
import org.intellij.markdown.MarkdownElementTypes
import org.intellij.markdown.ast.ASTNode
import org.intellij.markdown.flavours.gfm.GFMFlavourDescriptor
import org.intellij.markdown.parser.MarkdownParser

internal class LoadedChatImage(
    val bytes: ByteArray,
    val mimeType: String,
    val bitmap: ImageBitmap,
)

internal class ChatImagePayload(
    val bytes: ByteArray,
    val mimeType: String,
)

internal object ChatImageBytes {
    private const val DISPLAY_MAX_EDGE = 4096
    /** 图床常按 UA 拒绝非浏览器请求，这里统一伪装成移动端 Chrome。 */
    private const val BROWSER_USER_AGENT =
        "Mozilla/5.0 (Linux; Android 15; Pixel 9) AppleWebKit/537.36 (KHTML, like Gecko) " +
            "Chrome/131.0.0.0 Mobile Safari/537.36"
    private const val CACHE_DIR_NAME = "chat_net_images"
    /** 磁盘缓存上限：展示用图片，超出按最久未用淘汰。 */
    private const val MAX_DISK_CACHE_BYTES = 64L * 1024L * 1024L
    private const val CONNECT_TIMEOUT_MS = 8_000L
    private const val READ_TIMEOUT_MS = 20_000L

    private val httpClient by lazy {
        AgentHttpClient.client.newBuilder()
            .connectTimeout(CONNECT_TIMEOUT_MS, TimeUnit.MILLISECONDS)
            .readTimeout(READ_TIMEOUT_MS, TimeUnit.MILLISECONDS)
            .build()
    }

    fun load(context: Context, source: String): LoadedChatImage? {
        val payload = readBytes(context, source.trim()) ?: return null
        val bitmap = decodeDisplayBitmap(payload.bytes, DISPLAY_MAX_EDGE) ?: return null
        return LoadedChatImage(
            bytes = payload.bytes,
            mimeType = payload.mimeType,
            bitmap = bitmap,
        )
    }

    internal fun readBytes(context: Context, source: String): ChatImagePayload? {
        if (source.isBlank()) return null
        return when {
            source.startsWith("data:image/", ignoreCase = true) -> {
                val bytes = AgentChatImageCache.decodeImageBytes(source) ?: return null
                if (bytes.isEmpty() || bytes.size > MAX_AGENT_IMAGE_BYTES) return null
                ChatImagePayload(bytes, chatImageMimeType(source))
            }
            source.startsWith("http://", ignoreCase = true) ||
                source.startsWith("https://", ignoreCase = true) -> {
                val cached = cacheFileFor(context, source)
                val hit = runCatching {
                    if (cached.isFile && cached.length() in 1L..MAX_AGENT_IMAGE_BYTES.toLong()) {
                        val bytes = cached.readBytes()
                        if (bytes.isNotEmpty()) {
                            cached.setLastModified(System.currentTimeMillis())
                            ChatImagePayload(bytes, sniffMimeType(bytes))
                        } else {
                            null
                        }
                    } else {
                        null
                    }
                }.getOrNull()
                hit ?: download(source)?.also { payload ->
                    runCatching {
                        cacheFileFor(context, source).writeBytes(payload.bytes)
                        trimDiskCache(cacheDir(context))
                    }
                }
            }
            source.startsWith("content://", ignoreCase = true) -> {
                readUri(context, Uri.parse(source))
            }
            source.startsWith("file://", ignoreCase = true) -> {
                val path = Uri.parse(source).path ?: return null
                readFile(chatHostPath(context, path))
            }
            source.startsWith("minis://", ignoreCase = true) ->
                readFile(chatHostPath(context, source))
            source.startsWith("/") -> readFile(chatHostPath(context, source))
            // 相对路径（无 scheme）按 Linux 工作区根解析；模型常把工具产物写成
            // 相对 /workspace 的文件名，写绝对路径时与 read_image 走同一映射。
            else -> {
                val workspace = LinuxGuestPathResolver.workspaceHostForApp(context)
                readFile(File(workspace, source).path)
                    ?: readFile(File(workspace, source.removePrefix("workspace/")).path)
            }
        }
    }

    /** AI 回复里的 /workspace、/var/minis、minis:// 是 Linux 侧路径；与 read_image
     *  同用 LinuxGuestPathResolver 折算到宿主，普通 Android 绝对路径原样返回。 */
    private fun chatHostPath(context: Context, path: String): String =
        LinuxGuestPathResolver.resolveForApp(context, path)

    /**
     * 网络图片下载。
     *
     * 只发一个裸请求是「图片加载失败」的主因：Pixiv、微博、部分图床都要求 Referer，
     * 也有站点按 UA 拒绝非浏览器请求，登录可见的图还需要 Cookie。
     * 这里按「站点推断 Referer → 源站 Referer → 不带 Referer」依次重试，
     * 只有 401/403/406 这类鉴权失败才值得换 Referer 再试。
     */
    /**
     * 磁盘缓存目录。同一张图在多次进入聊天时不必重复下载：
     * 图床通常按 Referer/Cookie 放行，重复请求既慢也容易触发限流。
     */
    private fun cacheDir(context: Context): File =
        File(context.cacheDir, CACHE_DIR_NAME).apply { mkdirs() }

    private fun cacheFileFor(context: Context, url: String): File =
        File(cacheDir(context), sha256Hex(url))

    /**
     * 丢掉某张图的磁盘缓存。预览页的「重试」用它：
     * 失败可能来自一次坏响应，清掉缓存再拉一次比让用户重启 App 合理。
     */
    fun evictCache(context: Context, url: String) {
        runCatching { cacheFileFor(context, url.trim()).delete() }
    }

    private fun sha256Hex(value: String): String = runCatching {
        val digest = java.security.MessageDigest.getInstance("SHA-256")
        digest.digest(value.toByteArray()).joinToString("") { "%02x".format(it) }
    }.getOrElse { value.hashCode().toString() }

    /** 按最后访问时间裁掉超额缓存；失败不影响本次读取。 */
    private fun trimDiskCache(directory: File) {
        runCatching {
            val files = directory.listFiles()?.filter { it.isFile } ?: return@runCatching
            var total = files.sumOf { it.length() }
            if (total <= MAX_DISK_CACHE_BYTES) return@runCatching
            files.sortedBy { it.lastModified() }.forEach { file ->
                if (total <= MAX_DISK_CACHE_BYTES) return@forEach
                val size = file.length()
                if (file.delete()) total -= size
            }
        }
    }

    private fun download(url: String): ChatImagePayload? {
        val inferred = runCatching {
            io.github.mangi.eta.agent.web.PublicImageSearch.inferReferer(url, null)
        }.getOrNull()
        val origin = runCatching {
            url.toHttpUrlOrNull()?.let { http -> http.scheme + "://" + http.host + "/" }
        }.getOrNull()
        val referers = listOfNotNull(inferred, origin, null).distinct()
        for (referer in referers) {
            val payload = tryDownload(url, referer)
            if (payload != null) return payload
            // 只有鉴权类失败值得换 Referer 重试；404、超时换也没用。
            if (lastDownloadStatus !in setOf(401, 403, 406, -1)) return null
        }
        return null
    }

    /** 最近一次下载的 HTTP 状态码；-1 表示网络异常没拿到响应。 */
    private var lastDownloadStatus: Int = -1

    private fun tryDownload(url: String, referer: String?): ChatImagePayload? = runCatching {
        lastDownloadStatus = -1
        val builder = Request.Builder()
            .url(url)
            .get()
            .header("User-Agent", BROWSER_USER_AGENT)
            .header("Accept", "image/avif,image/webp,image/apng,image/*,*/*;q=0.8")
            .header("Accept-Language", "zh-CN,zh;q=0.9,en;q=0.8")
        referer?.let { builder.header("Referer", it) }
        val cookie = resolveCookie(url, referer)
        if (!cookie.isNullOrBlank()) builder.header("Cookie", cookie)
        val request = builder.build()
        httpClient.newCall(request).execute().use { response ->
            lastDownloadStatus = response.code
            if (!response.isSuccessful) return@use null
            if (!response.isSuccessful) return@use null
            val declared = response.body.contentLength()
            if (declared > MAX_AGENT_IMAGE_BYTES) return@use null
            val bytes = readBounded(response.body.byteStream()) ?: return@use null
            val mime = response.header("Content-Type")
                ?.substringBefore(";")
                ?.trim()
                ?.takeIf { it.startsWith("image/", ignoreCase = true) }
                ?: sniffMimeType(bytes)
            ChatImagePayload(bytes, mime)
        }
    }.getOrNull()

    /**
     * 取该图片请求可用的 Cookie：优先图片 URL 自己的，其次 Referer 域的。
     * 复用内置浏览器的登录态，登录可见的图才下载得下来。
     */
    private fun resolveCookie(url: String, referer: String?): String? = runCatching {
        val manager = android.webkit.CookieManager.getInstance()
        val direct = manager.getCookie(url)?.trim().orEmpty()
        if (direct.isNotEmpty()) return@runCatching direct
        referer?.let { manager.getCookie(it)?.trim() }.orEmpty().takeIf { it.isNotEmpty() }
    }.getOrNull()

    private fun readUri(context: Context, uri: Uri): ChatImagePayload? {
        val mime = context.contentResolver.getType(uri)
            ?.takeIf { it.startsWith("image/", ignoreCase = true) }
        val bytes = runCatching {
            context.contentResolver.openInputStream(uri)?.let(::readBounded)
        }.getOrNull() ?: return null
        if (bytes.isEmpty() || bytes.size > MAX_AGENT_IMAGE_BYTES) return null
        return ChatImagePayload(bytes, mime ?: sniffMimeType(bytes))
    }

    private fun readFile(path: String): ChatImagePayload? {
        val file = File(path)
        if (!file.isFile) return null
        if (file.length() <= 0L || file.length() > MAX_AGENT_IMAGE_BYTES) return null
        val bytes = runCatching { readBounded(file.inputStream()) }.getOrNull() ?: return null
        if (bytes.isEmpty()) return null
        return ChatImagePayload(bytes, sniffMimeType(bytes))
    }

    private fun readBounded(stream: InputStream): ByteArray? {
        val out = ByteArrayOutputStream()
        val buf = ByteArray(8 * 1024)
        var total = 0
        stream.use { input ->
            while (true) {
                val n = input.read(buf)
                if (n < 0) break
                total += n
                if (total > MAX_AGENT_IMAGE_BYTES) return null
                out.write(buf, 0, n)
            }
        }
        return out.toByteArray().takeIf { it.isNotEmpty() }
    }
}

internal object ChatImageGallery {
    private const val IMAGE_DIR = "Pictures/Eta"
    private const val VIDEO_DIR = "Movies/Eta"

    fun save(context: Context, bytes: ByteArray, mimeType: String, displayName: String = ""): Uri? {
        if (bytes.isEmpty()) return null
        val mime = mimeType.ifBlank { sniffMimeType(bytes) }
        // 优先用调用方传入的原始文件名；为空（如纯 data: 生成图）才退回生成名，不擅自重命名。
        val name = displayName.ifBlank { chatImageFileName(mime) }
        return writePending(
            context = context,
            collection = MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
            displayName = name,
            mimeType = mime,
            relativePath = IMAGE_DIR,
            bytes = bytes,
        )
    }

    fun saveVideo(context: Context, source: String): Uri? {
        val file = AgentVideoCodec.fileFromSource(source) ?: return null
        if (!file.isFile || file.length() <= 0L) return null
        val mime = AgentVideoCodec.sniffFile(file)
            ?: AgentVideoCodec.previewFromFile(file, source)?.mimeType
            ?: "video/mp4"
        // 保存到相册保留原始文件名（file.name），不重命名为 Eta-时间戳。
        return writePending(
            context = context,
            collection = MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
            displayName = file.name,
            mimeType = mime,
            relativePath = VIDEO_DIR,
            bytes = file.readBytes(),
        )
    }

    private fun writePending(
        context: Context,
        collection: Uri,
        displayName: String,
        mimeType: String,
        relativePath: String,
        bytes: ByteArray,
    ): Uri? {
        if (bytes.isEmpty()) return null
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, displayName)
            put(MediaStore.MediaColumns.MIME_TYPE, mimeType)
            put(MediaStore.MediaColumns.RELATIVE_PATH, relativePath)
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val resolver = context.contentResolver
        val uri = resolver.insert(collection, values) ?: return null
        return runCatching {
            resolver.openOutputStream(uri)?.use { output ->
                output.write(bytes)
                output.flush()
            } ?: return@runCatching null
            values.clear()
            values.put(MediaStore.MediaColumns.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
            uri
        }.getOrElse {
            runCatching { resolver.delete(uri, null, null) }
            null
        }
    }
}

internal fun chatVideoFileName(mimeType: String, displayName: String = ""): String {
    val stamp = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date())
    return "Eta-$stamp.${AgentVideoCodec.extensionForMime(mimeType, displayName)}"
}

internal fun markdownImageDestination(content: String, node: ASTNode): String? {
    val destination = findAstChild(node, MarkdownElementTypes.LINK_DESTINATION)
        ?: findAstChild(node, MarkdownElementTypes.AUTOLINK)
        ?: return null
    return destination.getUnescapedTextInNode(content)
        .trim()
        .trim('<', '>')
        .trim()
        .takeIf { it.isNotBlank() }
}

internal fun collectMarkdownImageNodes(node: ASTNode): List<ASTNode> {
    val out = mutableListOf<ASTNode>()
    fun walk(current: ASTNode) {
        if (current.type == MarkdownElementTypes.IMAGE) {
            out += current
            return
        }
        current.children.forEach(::walk)
    }
    walk(node)
    return out
}


/**
 * 历史消息里的生成图可能还指着已删的缓存路径（迁移只复制文件、没改消息文本）。
 * 这里按文件名在持久目录里找同名副本，找不到就原样返回。
 */
internal fun remapMissingGeneratedImages(context: Context, sources: List<String>): List<String> {
    if (sources.isEmpty()) return sources
    val generated = File(context.applicationContext.filesDir, AgentChatImageCache.GENERATED_DIRECTORY)
    if (!generated.isDirectory) return sources
    return sources.map { source ->
        if (!source.startsWith("/") || File(source).isFile) {
            source
        } else {
            val name = source.substringAfterLast('/')
            val fallback = if (name.contains("generated-")) File(generated, name) else null
            if (fallback != null && fallback.isFile) fallback.absolutePath else source
        }
    }
}

internal fun collectMarkdownImageSources(content: String): List<String> {
    // All Markdown image forms (inline and reference) require this opener.
    if (!content.contains("![")) return emptyList()
    val root = MarkdownParser(GFMFlavourDescriptor()).buildMarkdownTreeFromString(content)
    return collectMarkdownImageNodes(root)
        .mapNotNull { markdownImageDestination(content, it) }
        .filter(::isDirectChatImageSource)
}

internal fun resolveChatImageSource(
    content: String,
    node: ASTNode,
    sourceOverride: String? = null,
): String? {
    sourceOverride?.trim()?.takeIf { it.isNotBlank() }?.let { return it }
    markdownImageDestination(content, node)?.let { return it }
    return content.trim().takeIf(::isDirectChatImageSource)
}

internal fun isDirectChatImageSource(value: String): Boolean {
    val source = value.trim()
    return source.startsWith("data:image/", ignoreCase = true) ||
        source.startsWith("http://", ignoreCase = true) ||
        source.startsWith("https://", ignoreCase = true) ||
        source.startsWith("content://", ignoreCase = true) ||
        source.startsWith("file://", ignoreCase = true) ||
        source.startsWith("minis://", ignoreCase = true) ||
        (source.startsWith("/") && source.contains('.')) ||
        // 相对路径按 Linux 工作区根解析；要求像文件名（含扩展名、无空格），
        // 避免把纯文本片段当成图片源收进画廊。
        (source.contains('.') && !source.contains(':') && !source.contains(' '))
}

internal fun chatImageMimeType(source: String): String {
    val trimmed = source.trim()
    if (trimmed.startsWith("data:", ignoreCase = true)) {
        val mime = trimmed.removePrefix("data:").substringBefore(";").trim()
        if (mime.startsWith("image/", ignoreCase = true)) return mime.lowercase(Locale.US)
    }
    return "image/jpeg"
}

internal fun chatImageFileExtension(mimeType: String): String = when (mimeType.lowercase(Locale.US)) {
    "image/png" -> "png"
    "image/webp" -> "webp"
    "image/gif" -> "gif"
    "image/jpeg", "image/jpg" -> "jpg"
    else -> "jpg"
}

internal fun chatImageFileName(mimeType: String): String {
    val stamp = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date())
    return "Eta-$stamp.${chatImageFileExtension(mimeType)}"
}

internal fun sniffMimeType(bytes: ByteArray): String {
    val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
    return options.outMimeType?.takeIf { it.startsWith("image/") } ?: "image/jpeg"
}

internal fun decodeDisplayBitmap(
    bytes: ByteArray,
    maxEdge: Int = 4096,
): ImageBitmap? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
    var sample = 1
    val longest = maxOf(bounds.outWidth, bounds.outHeight)
    while (longest / sample > maxEdge) {
        sample *= 2
    }
    val bitmap = BitmapFactory.decodeByteArray(
        bytes,
        0,
        bytes.size,
        BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.ARGB_8888
            inScaled = false
        },
    ) ?: return null
    bitmap.density = Bitmap.DENSITY_NONE
    return bitmap.asImageBitmap()
}

private fun findAstChild(node: ASTNode, type: IElementType): ASTNode? {
    if (node.type == type) return node
    node.children.forEach { child ->
        findAstChild(child, type)?.let { return it }
    }
    return null
}
