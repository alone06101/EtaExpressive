package io.github.mangi.eta.agent.plugin.runtime

import io.github.mangi.eta.agent.model.AgentHttpClient
import io.github.mangi.eta.agent.plugin.js.QuickJsNativeBridge
import io.github.mangi.eta.agent.plugin.model.PluginManifest
import io.github.mangi.eta.agent.plugin.model.PluginManifestParser
import io.github.mangi.eta.agent.plugin.model.PluginPermission
import io.github.mangi.eta.agent.plugin.model.PluginToolDeclaration
import io.github.mangi.eta.core.AgentLogger
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.InetAddress
import java.util.concurrent.TimeUnit

/**
 * QuickJS 沙箱宿主桥接实现：负责权限门控、存储上限、私有目录隔离与同步网络请求。
 */
internal class PluginHostBridge(
    private val manifest: PluginManifest,
    private val pluginDir: File,
    private val storageFile: File,
    private val logger: AgentLogger? = null,
    private val httpClient: OkHttpClient = AgentHttpClient.client,
    private val onUiRender: (JSONObject) -> Unit = {},
    private val onIncludeEval: ((code: String, filename: String) -> Unit)? = null,
    /**
     * 该插件的网页登录态（Cookie 请求头）。
     *
     * 由上层注入而不是在这里读 context：宿主桥不持有 Context 更安全，
     * 也让「插件登录态从哪来」这件事只在一个地方决定。
     */
    private val authCookieProvider: (() -> String?)? = null,
    /** token 类鉴权的字段读取（key → 值）。 */
    private val authFieldProvider: ((String) -> String?)? = null,
) : QuickJsNativeBridge.HostBridge {

    companion object {
        const val MAX_STORAGE_BYTES = 256 * 1024
        const val MAX_FS_FILE_BYTES = 512 * 1024
        const val MAX_HTTP_RESPONSE_BYTES = 2 * 1024 * 1024
        const val MAX_INCLUDE_DEPTH = 8
        const val MAX_REGISTERED_TOOLS = 16
        private val TOOL_NAME_REGEX = Regex("^[a-z][a-z0-9_]{1,47}$")

        fun isLocalOrPrivateHost(host: String): Boolean {
            val lower = host.trim().lowercase().trim('[', ']')
            if (lower == "localhost" || lower.endsWith(".localhost") || lower.endsWith(".local")) {
                return true
            }
            if (lower == "0.0.0.0" || lower == "::1" || lower == "127.0.0.1") {
                return true
            }
            val parsedLiteral = parseIpv4Literal(lower)
            if (parsedLiteral != null) {
                return isPrivateIpv4Bytes(parsedLiteral)
            }
            val resolved = runCatching { InetAddress.getAllByName(lower) }.getOrNull().orEmpty()
            return resolved.any { addr ->
                addr.isAnyLocalAddress ||
                    addr.isLoopbackAddress ||
                    addr.isLinkLocalAddress ||
                    addr.isSiteLocalAddress
            }
        }

        private fun parseIpv4Literal(host: String): ByteArray? {
            val parts = host.split('.')
            if (parts.size != 4) return null
            val bytes = ByteArray(4)
            for (i in 0..3) {
                val n = parts[i].toIntOrNull() ?: return null
                if (n !in 0..255) return null
                bytes[i] = n.toByte()
            }
            return bytes
        }

        private fun isPrivateIpv4Bytes(b: ByteArray): Boolean {
            val b0 = b[0].toInt() and 0xFF
            val b1 = b[1].toInt() and 0xFF
            return b0 == 127 ||
                b0 == 10 ||
                b0 == 0 ||
                (b0 == 172 && b1 in 16..31) ||
                (b0 == 192 && b1 == 168) ||
                (b0 == 169 && b1 == 254)
        }
    }

    private val registeredTools = linkedMapOf<String, PluginToolDeclaration>()
    private val includeStack = mutableListOf<String>()
    private val includeSeen = mutableSetOf<String>()
    private val storageLock = Any()

    fun registeredTools(): List<PluginToolDeclaration> = registeredTools.values.toList()

    override fun call(method: String, argsJson: String): String {
        return try {
            val args = runCatching { JSONArray(argsJson) }.getOrElse { JSONArray() }
            val result: Any? = when (method) {
                "log" -> {
                    val msg = args.optString(0, "").take(200)
                    logger?.info("Plugin[${manifest.id}] log len=${msg.length}")
                    null
                }
                "permission.has" -> {
                    val perm = PluginPermission.fromKey(args.optString(0, ""))
                    perm != null && perm in manifest.permissions
                }
                "include" -> handleInclude(args.optString(0, ""))
                "storage.get" -> {
                    requirePermission(PluginPermission.STORAGE)
                    handleStorageGet(args.optString(0, ""))
                }
                "storage.set" -> {
                    requirePermission(PluginPermission.STORAGE)
                    handleStorageSet(args.optString(0, ""), args.opt(1))
                    true
                }
                "storage.remove" -> {
                    requirePermission(PluginPermission.STORAGE)
                    handleStorageRemove(args.optString(0, ""))
                    true
                }
                "fs.read" -> {
                    requirePermission(PluginPermission.FS)
                    handleFsRead(args.optString(0, ""))
                }
                "fs.write" -> {
                    requirePermission(PluginPermission.FS)
                    handleFsWrite(args.optString(0, ""), args.optString(1, ""))
                }
                "fs.exists" -> {
                    requirePermission(PluginPermission.FS)
                    resolveSafePluginFile(args.optString(0, "")).exists()
                }
                "fs.list" -> {
                    requirePermission(PluginPermission.FS)
                    handleFsList(args.optString(0, ""))
                }
                "fs.remove" -> {
                    requirePermission(PluginPermission.FS)
                    handleFsRemove(args.optString(0, ""))
                }
                "fs.mkdir" -> {
                    requirePermission(PluginPermission.FS)
                    handleFsMkdir(args.optString(0, ""))
                }
                "auth.cookie" -> {
                    // 复用网页登录态：只在插件声明了 auth 权限时才给。
                    requirePermission(PluginPermission.AUTH)
                    val declared = manifest.auth?.cookieDomains.orEmpty()
                    val requested = args.optString(0, "").trim().lowercase()
                    if (requested.isNotEmpty() && declared.isNotEmpty() && requested !in declared) {
                        throw IllegalArgumentException("该插件未声明站点 " + requested + " 的登录态")
                    }
                    authCookieProvider?.invoke().orEmpty()
                }
                "auth.getField" -> {
                    // token 类鉴权：按字段名取值。只允许取 manifest 声明过的键。
                    requirePermission(PluginPermission.AUTH)
                    val name = args.optString(0, "").trim()
                    val declared = manifest.auth?.fields.orEmpty().map { it.key }
                    if (name.isEmpty() || declared.isEmpty() || name !in declared) {
                        throw IllegalArgumentException("该插件未声明鉴权字段 " + name)
                    }
                    authFieldProvider?.invoke(name).orEmpty()
                }
                "auth.status" -> {
                    requirePermission(PluginPermission.AUTH)
                    val tokenReady = manifest.auth?.fields.orEmpty().let { fields ->
                        fields.isEmpty() || fields.filter { it.required }.all { f ->
                            !authFieldProvider?.invoke(f.key).isNullOrBlank()
                        }
                    }
                    JSONObject()
                        .put("logged_in",
                            !authCookieProvider?.invoke().isNullOrBlank() || tokenReady)
                        .put("login_url", manifest.auth?.loginUrl.orEmpty())
                        .put("cookie_domains", org.json.JSONArray(manifest.auth?.cookieDomains.orEmpty()))
                }
                "http.request" -> handleHttpRequest(args.optJSONObject(0) ?: JSONObject())
                "http.download" -> handleHttpDownload(args.optJSONObject(0) ?: JSONObject())
                "tools.register" -> {
                    requirePermission(PluginPermission.TOOLS_REGISTER)
                    handleToolRegister(args.optJSONObject(0) ?: JSONObject())
                }
                "ui.render" -> {
                    val tree = args.optJSONObject(0)
                        ?: throw IllegalArgumentException("Eta.ui.render 参数必须是对象")
                    onUiRender(tree)
                    true
                }
                else -> throw IllegalArgumentException("不支持的宿主接口: $method")
            }
            JSONObject().put("ok", true).put("value", result ?: JSONObject.NULL).toString()
        } catch (t: Throwable) {
            JSONObject()
                .put("ok", false)
                .put("error", t.message ?: t::class.java.simpleName)
                .toString()
        }
    }

    private fun requirePermission(permission: PluginPermission) {
        if (permission !in manifest.permissions) {
            throw SecurityException("插件未在 manifest 的 permissions 中声明 ${permission.key}")
        }
    }

    private fun handleInclude(relPath: String): Boolean {
        val clean = relPath.trim()
        if (!PluginManifestParser.isSafeRelativePath(clean) || !clean.endsWith(".js", ignoreCase = true)) {
            throw IllegalArgumentException("include 仅允许插件目录内相对 .js 路径: $clean")
        }
        val target = resolveSafePluginFile(clean)
        if (!target.isFile) {
            throw IllegalArgumentException("include 文件不存在: $clean")
        }
        val canonical = target.canonicalPath
        if (canonical in includeStack) {
            throw IllegalStateException("检测到循环 include: $clean")
        }
        if (includeStack.size >= MAX_INCLUDE_DEPTH) {
            throw IllegalStateException("include 嵌套深度超过上限 $MAX_INCLUDE_DEPTH")
        }
        if (!includeSeen.add(canonical)) {
            return false
        }
        val bytes = target.readBytes()
        if (bytes.size > MAX_FS_FILE_BYTES) {
            throw IllegalArgumentException("include 文件超过 512 KiB 限制")
        }
        val code = bytes.toString(Charsets.UTF_8)
        includeStack += canonical
        try {
            onIncludeEval?.invoke(code, clean)
                ?: throw IllegalStateException("当前执行上下文不支持 include")
        } finally {
            includeStack.removeAt(includeStack.lastIndex)
        }
        return true
    }

    private fun readStorageMap(): JSONObject {
        if (!storageFile.isFile) return JSONObject()
        val text = runCatching { storageFile.readText(Charsets.UTF_8) }.getOrDefault("")
        return runCatching { JSONObject(text) }.getOrElse { JSONObject() }
    }

    private fun writeStorageMap(obj: JSONObject) {
        val raw = obj.toString()
        val bytes = raw.toByteArray(Charsets.UTF_8)
        if (bytes.size > MAX_STORAGE_BYTES) {
            throw IllegalStateException("插件存储超过 256 KB 上限")
        }
        storageFile.parentFile?.mkdirs()
        val tmp = File(storageFile.parentFile, "${storageFile.name}.tmp")
        tmp.writeBytes(bytes)
        if (!tmp.renameTo(storageFile)) {
            storageFile.writeBytes(bytes)
            tmp.delete()
        }
    }

    private fun handleStorageGet(key: String): Any? {
        if (key.isEmpty()) return null
        return synchronized(storageLock) {
            val map = readStorageMap()
            if (!map.has(key)) null else map.opt(key)
        }
    }

    private fun handleStorageSet(key: String, value: Any?) {
        if (key.isEmpty() || key.length > 128) {
            throw IllegalArgumentException("storage key 长度须在 1..128 之间")
        }
        synchronized(storageLock) {
            val map = readStorageMap()
            map.put(key, value ?: JSONObject.NULL)
            writeStorageMap(map)
        }
    }

    private fun handleStorageRemove(key: String) {
        if (key.isEmpty()) return
        synchronized(storageLock) {
            val map = readStorageMap()
            if (map.has(key)) {
                map.remove(key)
                writeStorageMap(map)
            }
        }
    }

    private fun resolveSafePluginFile(relPath: String, allowRoot: Boolean = false): File {
        val trimmed = relPath.trim()
        if (trimmed.isEmpty() && allowRoot) {
            return pluginDir.canonicalFile
        }
        if (!PluginManifestParser.isSafeRelativePath(trimmed)) {
            throw SecurityException("非法路径（禁止绝对路径与 ..）：$relPath")
        }
        val rootCanonical = pluginDir.canonicalFile
        val target = File(rootCanonical, trimmed).canonicalFile
        val rootPrefix = rootCanonical.path.let { if (it.endsWith(File.separator)) it else it + File.separator }
        if (target.path != rootCanonical.path && !target.path.startsWith(rootPrefix)) {
            throw SecurityException("路径越出插件目录：$relPath")
        }
        return target
    }

    private fun handleFsRead(relPath: String): String? {
        val file = resolveSafePluginFile(relPath)
        if (!file.isFile) return null
        if (file.length() > MAX_FS_FILE_BYTES) {
            throw IllegalStateException("文件超过 512 KiB 读取上限")
        }
        return file.readText(Charsets.UTF_8)
    }

    private fun handleFsWrite(relPath: String, text: String): Boolean {
        val file = resolveSafePluginFile(relPath)
        val name = file.name
        if (name == "manifest.json" && file.parentFile?.canonicalFile == pluginDir.canonicalFile) {
            throw SecurityException("禁止插件运行时篡改自身 manifest.json")
        }
        val bytes = text.toByteArray(Charsets.UTF_8)
        if (bytes.size > MAX_FS_FILE_BYTES) {
            throw IllegalStateException("写入内容超过 512 KiB 上限")
        }
        file.parentFile?.mkdirs()
        file.writeBytes(bytes)
        return true
    }

    private fun handleFsList(relPath: String): JSONArray {
        val dir = resolveSafePluginFile(relPath, allowRoot = true)
        if (!dir.isDirectory) return JSONArray()
        val arr = JSONArray()
        dir.listFiles()?.sortedBy { it.name }?.take(200)?.forEach { entry ->
            arr.put(if (entry.isDirectory) "${entry.name}/" else entry.name)
        }
        return arr
    }

    private fun handleFsRemove(relPath: String): Boolean {
        val file = resolveSafePluginFile(relPath)
        if (file.canonicalFile == pluginDir.canonicalFile) {
            throw SecurityException("禁止删除插件根目录")
        }
        if (file.name == "manifest.json" && file.parentFile?.canonicalFile == pluginDir.canonicalFile) {
            throw SecurityException("禁止删除 manifest.json")
        }
        return if (file.isDirectory) file.deleteRecursively() else file.delete()
    }

    private fun handleFsMkdir(relPath: String): Boolean {
        val dir = resolveSafePluginFile(relPath)
        return dir.exists() && dir.isDirectory || dir.mkdirs()
    }

    /**
     * 把远程文件落到插件私有目录。
     *
     * 与 http.request 共用同一套「网络权限 + useAuth 域名白名单」判定；
     * 落盘路径由 resolveSafePluginFile 兜住，插件无法写到目录外。
     */
    private fun handleHttpDownload(options: JSONObject): JSONObject {
        val rawUrl = options.optString("url", "").trim()
        val url = rawUrl.toHttpUrlOrNull()
            ?: throw IllegalArgumentException("无效的 HTTP(S) URL")
        if (isLocalOrPrivateHost(url.host)) {
            requirePermission(PluginPermission.NETWORK_LOCAL)
        } else {
            requirePermission(PluginPermission.NETWORK)
        }
        val relative = options.optString("path", "").trim()
        if (relative.isEmpty()) throw IllegalArgumentException("download 需要 path")
        val target = resolveSafePluginFile(relative)
        val builder = Request.Builder().url(url)
        if (options.optBoolean("useAuth", false)) {
            requirePermission(PluginPermission.AUTH)
            val declared = manifest.auth?.cookieDomains.orEmpty()
            if (declared.isNotEmpty() && url.host !in declared) {
                throw IllegalArgumentException("该插件未声明站点 " + url.host + " 的登录态")
            }
            authCookieProvider?.invoke()?.takeIf { it.isNotBlank() }?.let { builder.header("Cookie", it) }
        }
        options.optJSONObject("headers")?.let { headers ->
            val keys = headers.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                val v = headers.optString(k, "")
                if (!k.contains('\r') && !k.contains('\n') && !v.contains('\r') && !v.contains('\n')) {
                    builder.header(k, v)
                }
            }
        }
        httpClient.newCall(builder.get().build()).execute().use { response ->
            if (!response.isSuccessful) {
                return JSONObject().put("ok", false).put("status", response.code)
            }
            val body = response.body ?: return JSONObject().put("ok", false).put("status", response.code)
            val bytes = body.bytes()
            if (bytes.size > MAX_FS_FILE_BYTES) {
                throw IllegalArgumentException("下载文件超过 " + MAX_FS_FILE_BYTES + " 字节上限")
            }
            target.parentFile?.mkdirs()
            target.writeBytes(bytes)
            return JSONObject()
                .put("ok", true)
                .put("status", response.code)
                .put("path", relative)
                .put("bytes", bytes.size)
        }
    }

    private fun handleHttpRequest(options: JSONObject): JSONObject {
        val rawUrl = options.optString("url", "").trim()
        val url = rawUrl.toHttpUrlOrNull()
            ?: throw IllegalArgumentException("无效的 HTTP(S) URL")
        if (url.username.isNotEmpty() || url.password.isNotEmpty()) {
            throw SecurityException("URL 禁止携带内嵌账号凭据")
        }
        val isLocal = isLocalOrPrivateHost(url.host)
        if (isLocal) {
            requirePermission(PluginPermission.NETWORK_LOCAL)
        } else {
            requirePermission(PluginPermission.NETWORK)
        }

        val method = options.optString("method", "GET").trim().uppercase()
        if (method !in setOf("GET", "POST", "PUT", "PATCH", "DELETE", "HEAD")) {
            throw IllegalArgumentException("不支持的 HTTP 方法: $method")
        }

        val timeoutMs = options.optLong("timeoutMs", 10_000L).coerceIn(1_000L, 15_000L)
        // useAuth：把该插件的网页登录态作为 Cookie 头带上。
        // 只在该插件声明了 auth 权限、且目标域名在 cookie_domains 里时才注入。
        val useAuth = options.optBoolean("useAuth", false)
        val autoCookie: String? = if (useAuth) {
            requirePermission(PluginPermission.AUTH)
            val declared = manifest.auth?.cookieDomains.orEmpty()
            if (declared.isNotEmpty() && url.host !in declared) {
                throw IllegalArgumentException("该插件未声明站点 " + url.host + " 的登录态")
            }
            authCookieProvider?.invoke()?.takeIf { it.isNotBlank() }
        } else {
            null
        }
        val headersObj = options.optJSONObject("headers")
        var contentType = "application/json; charset=utf-8"
        val builder = Request.Builder().url(url)
        if (headersObj != null) {
            val keys = headersObj.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                val v = headersObj.optString(k, "")
                if (k.equals("Content-Type", ignoreCase = true) && v.isNotBlank()) {
                    contentType = v
                }
                if (!k.contains('\r') && !k.contains('\n') && !v.contains('\r') && !v.contains('\n')) {
                    builder.header(k, v)
                }
            }
        }

        // 自动 Cookie 只在调用方没自己给 Cookie 头时注入，避免覆盖插件的显式设置。
        if (autoCookie != null && headersObj?.optString("Cookie").isNullOrBlank()) {
            builder.header("Cookie", autoCookie)
        }

        val rawBody = options.opt("body")
        val bodyBytes = when (rawBody) {
            null, JSONObject.NULL -> null
            is JSONObject, is JSONArray -> rawBody.toString()
            else -> rawBody.toString()
        }
        val requestBody = when {
            method == "GET" || method == "HEAD" -> null
            bodyBytes != null -> bodyBytes.toRequestBody(contentType.toMediaTypeOrNull())
            else -> ByteArray(0).toRequestBody(null)
        }
        builder.method(method, requestBody)

        val scopedClient = httpClient.newBuilder()
            .callTimeout(timeoutMs, TimeUnit.MILLISECONDS)
            .readTimeout(timeoutMs, TimeUnit.MILLISECONDS)
            .connectTimeout(minOf(timeoutMs, 10_000L), TimeUnit.MILLISECONDS)
            .followRedirects(false)
            .followSslRedirects(false)
            .build()

        scopedClient.newCall(builder.build()).execute().use { resp ->
            val source = resp.body.source()
            source.request((MAX_HTTP_RESPONSE_BYTES + 1).toLong())
            val buf = source.buffer
            if (buf.size > MAX_HTTP_RESPONSE_BYTES) {
                throw IllegalStateException("HTTP 响应超过 2 MiB 上限")
            }
            val bodyText = buf.readUtf8()
            val respHeaders = JSONObject()
            for (i in 0 until resp.headers.size) {
                respHeaders.put(resp.headers.name(i).lowercase(), resp.headers.value(i))
            }
            return JSONObject()
                .put("ok", resp.isSuccessful)
                .put("status", resp.code)
                .put("headers", respHeaders)
                .put("body", bodyText)
        }
    }

    private fun handleToolRegister(spec: JSONObject): Boolean {
        val toolName = spec.optString("name", "").trim()
        if (!TOOL_NAME_REGEX.matches(toolName)) {
            throw IllegalArgumentException("插件工具名非法（须为 2..48 位小写字母数字下划线）: $toolName")
        }
        if (registeredTools.size >= MAX_REGISTERED_TOOLS && !registeredTools.containsKey(toolName)) {
            throw IllegalStateException("单插件注册工具数量超过上限 $MAX_REGISTERED_TOOLS")
        }
        val desc = spec.optString("description", "").trim().take(400)
            .ifEmpty { "插件 ${manifest.name} 提供的工具 $toolName" }
        val params = spec.optJSONObject("parameters")
            ?: JSONObject().put("type", "object").put("properties", JSONObject())
        registeredTools[toolName] = PluginToolDeclaration(
            name = toolName,
            description = desc,
            parametersJson = params.toString(),
        )
        return true
    }
}
