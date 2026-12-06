package io.github.mangi.eta.agent.voice.asr

import io.github.mangi.eta.data.model.SpeechCredentials
import io.github.mangi.eta.data.model.SpeechOssConfig
import java.net.URI
import java.security.MessageDigest
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec
import okhttp3.Request
import okhttp3.RequestBody

/**
 * 阿里云 OSS 存储配置（自包含版本）。
 *
 * 与 eta-flat 的分歧：flat 直接依赖 data.model.SpeechOssConfig / SpeechCredentials
 * 与 okhttp 的 Request，expr 既没有这两个模型、也没有 okhttp 依赖，因此这里把
 * 「签名 + 请求描述」抽成纯 JDK 实现：调用方拿 SignedRequest 用自己的 HTTP 客户端发出。
 */
internal data class AsrOssConfig(
    val region: String,
    val bucket: String,
    val endpoint: String,
)

internal data class AsrOssCredentials(
    val accessKeyId: String,
    val accessKeySecret: String,
)

internal object OssSpeechSigner {
    private val timestamp = DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss'Z'").withZone(ZoneOffset.UTC)

    /** 一次已签名的 HTTP 请求描述：method + 完整 url + 需要带上的 header。 */
    internal data class SignedRequest(
        val method: String,
        val url: String,
        val headers: Map<String, String>,
    )

    /**
     * 构造带 OSS4-HMAC-SHA256 签名的上传/写入请求。
     *
     * @param contentType 非空时会并入签名头（PUT 场景必须与真实请求头一致，否则验签失败）
     */
    fun buildRequest(
        config: AsrOssConfig,
        credentials: AsrOssCredentials,
        key: String,
        method: String,
        contentType: String? = null,
        now: Instant = Instant.now(),
    ): SignedRequest {
        val time = timestamp.format(now)
        val scope = scopeOf(time, config.region)
        val headers = sortedMapOf(
            "x-oss-content-sha256" to "UNSIGNED-PAYLOAD",
            "x-oss-date" to time,
        )
        contentType?.let { headers["content-type"] = it }
        if (method == "PUT") headers["x-oss-object-acl"] = "private"
        val canonical = method + "\n" + encode("/" + config.bucket + "/" + key, true) + "\n\n" +
            headers.entries.joinToString("") { it.key + ":" + it.value + "\n" } +
            "\n\nUNSIGNED-PAYLOAD"
        val signature = signature(credentials.accessKeySecret, config.region, time, scope, canonical)
        val signed = LinkedHashMap(headers)
        signed["Authorization"] = "OSS4-HMAC-SHA256 Credential=" + credentials.accessKeyId +
            "/" + scope + ", Signature=" + signature
        return SignedRequest(method = method, url = objectUrl(config, key), headers = signed)
    }

    /** 构造 15 分钟有效的只读预签名 URL（播放/回下载用）。 */
    fun presignedUrl(
        config: AsrOssConfig,
        credentials: AsrOssCredentials,
        key: String,
        expiresSeconds: Long = 900,
        now: Instant = Instant.now(),
    ): String {
        val time = timestamp.format(now)
        val scope = scopeOf(time, config.region)
        val url = objectUrl(config, key)
        val host = URI(url).host ?: throw IllegalArgumentException("OSS Endpoint 无法解析主机名")
        val query = sortedMapOf(
            "x-oss-signature-version" to "OSS4-HMAC-SHA256",
            "x-oss-credential" to credentials.accessKeyId + "/" + scope,
            "x-oss-date" to time,
            "x-oss-expires" to expiresSeconds.toString(),
            "x-oss-additional-headers" to "host",
        ).entries.joinToString("&") { encode(it.key) + "=" + encode(it.value) }
        val canonical = "GET\n" + encode("/" + config.bucket + "/" + key, true) + "\n" + query +
            "\nhost:" + host + "\n\nhost\nUNSIGNED-PAYLOAD"
        val signed = signature(credentials.accessKeySecret, config.region, time, scope, canonical)
        return url + "?" + query + "&x-oss-signature=" + signed
    }

    /** 兼容层：直接产出 okhttp Request（SpeechOssUpload 的 PUT/DELETE 走这里）。 */
    fun request(
        config: SpeechOssConfig,
        secrets: SpeechCredentials,
        key: String,
        method: String,
        body: RequestBody? = null,
        now: Instant = Instant.now(),
    ): Request {
        val signed = buildRequest(
            config = AsrOssConfig(config.region, config.bucket, config.endpoint),
            credentials = AsrOssCredentials(secrets.ossAccessKeyId, secrets.ossAccessKeySecret),
            key = key,
            method = method,
            contentType = body?.contentType()?.toString(),
            now = now,
        )
        return Request.Builder().url(signed.url).method(method, body).apply {
            signed.headers.forEach { (name, value) -> header(name, value) }
        }.build()
    }

    /** 兼容层：15 分钟只读预签名 URL。 */
    fun readUrl(
        config: SpeechOssConfig,
        secrets: SpeechCredentials,
        key: String,
        now: Instant = Instant.now(),
    ): String = presignedUrl(
        config = AsrOssConfig(config.region, config.bucket, config.endpoint),
        credentials = AsrOssCredentials(secrets.ossAccessKeyId, secrets.ossAccessKeySecret),
        key = key,
        now = now,
    )

    fun signature(secret: String, region: String, time: String, scope: String, canonical: String): String {
        var key = ("aliyun_v4" + secret).toByteArray(Charsets.UTF_8)
        for (value in listOf(time.take(8), region, "oss", "aliyun_v4_request")) key = hmac(key, value)
        val hash = sha256(canonical)
        return hex(hmac(key, "OSS4-HMAC-SHA256\n" + time + "\n" + scope + "\n" + hash))
    }

    fun sha256(value: String): String =
        hex(MessageDigest.getInstance("SHA-256").digest(value.toByteArray(Charsets.UTF_8)))

    private fun scopeOf(time: String, region: String): String =
        time.take(8) + "/" + region + "/oss/aliyun_v4_request"

    private fun hmac(key: ByteArray, value: String): ByteArray = Mac.getInstance("HmacSHA256").run {
        init(SecretKeySpec(key, "HmacSHA256"))
        doFinal(value.toByteArray(Charsets.UTF_8))
    }

    private fun hex(bytes: ByteArray): String = bytes.joinToString("") { "%02x".format(it.toInt() and 255) }

    /**
     * Endpoint 必须是标准地域域名（不含路径与自定义端口），拼成 bucket.endpoint。
     * 这里是 flat 里 SpeechFailure(CONFIGURATION) 的等价物：只保留可诊断的异常文本。
     */
    private fun objectUrl(config: AsrOssConfig, key: String): String {
        val endpoint = URI(if (config.endpoint.contains("://")) config.endpoint else "https://" + config.endpoint)
        val scheme = endpoint.scheme ?: "https"
        val host = endpoint.host ?: throw IllegalArgumentException("OSS Endpoint 非法：" + config.endpoint)
        val path = endpoint.path.orEmpty()
        if ((path.isNotEmpty() && path != "/") || endpoint.port > 0) {
            throw IllegalArgumentException("OSS Endpoint 须为标准地域域名，不包含路径或端口：" + config.endpoint)
        }
        return scheme + "://" + config.bucket + "." + host + "/" + encode(key, true)
    }

    fun encode(value: String, slash: Boolean = false): String = buildString {
        for (byte in value.toByteArray(Charsets.UTF_8)) {
            val n = byte.toInt() and 255
            val keep = n in 65..90 || n in 97..122 || n in 48..57 ||
                n.toChar() in "-_.~" || (slash && n == 47)
            if (keep) append(n.toChar()) else append("%%%02X".format(n))
        }
    }
}
