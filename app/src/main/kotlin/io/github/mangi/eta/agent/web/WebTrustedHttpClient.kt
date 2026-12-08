package io.github.mangi.eta.agent.web

import android.content.Context
import okhttp3.OkHttpClient
import java.security.KeyStore
import java.security.SecureRandom
import java.security.cert.X509Certificate
import javax.net.ssl.SSLContext
import javax.net.ssl.TrustManagerFactory
import javax.net.ssl.X509TrustManager

/**
 * 网页读取专用的 HTTP client：在系统 CA 之外**额外**信任用户安装的 CA。
 *
 * 为什么单独造一个：Android 7 起应用默认不信任用户级 CA，而抓包代理（Clash / Surge /
 * mitmproxy 一类）正是用用户 CA 做 MITM。结果是浏览器能打开的网页，app 里的 OkHttp 直接
 * SSL 握手失败——表现为「无法完成网页请求，请检查网络、证书及相关网络授权」。
 *
 * 只用于 fetch_url / web_search / image_search 这类**读取公开网页**的请求。
 * 模型 API 那条链路继续用系统 CA，避免把 API key 暴露给可能存在的中间人。
 */
internal object WebTrustedHttpClient {

    /** AndroidCAStore 同时包含系统内置 CA 与用户安装的 CA，用它而不是默认 TrustManager。 */
    private const val ANDROID_CA_STORE = "AndroidCAStore"

    fun build(@Suppress("UNUSED_PARAMETER") context: Context, base: OkHttpClient): OkHttpClient =
        runCatching {
            val keyStore = KeyStore.getInstance(ANDROID_CA_STORE).apply { load(null, null) }
            val factory = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm())
            factory.init(keyStore)
            val trustManager = factory.trustManagers.filterIsInstance<X509TrustManager>().firstOrNull()
                ?: return@runCatching base
            val sslContext = SSLContext.getInstance("TLS").apply {
                init(null, arrayOf<X509TrustManager>(trustManager), SecureRandom())
            }
            base.newBuilder()
                .sslSocketFactory(sslContext.socketFactory, trustManager)
                .build()
        }.getOrElse { base }
}
