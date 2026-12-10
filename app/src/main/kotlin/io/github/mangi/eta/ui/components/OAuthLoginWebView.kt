package io.github.mangi.eta.ui.components

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.net.http.SslError
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.RenderProcessGoneDetail
import android.webkit.SslErrorHandler
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout

/**
 * 应用内 OAuth 登录 WebView 的唯一构造入口。
 *
 * 小米授权页与插件登录对话框原先各写一份：UA、JS、Cookie、混合内容、渲染进程兜底
 * 散在两个文件里，收紧一处另一处就跟不上。统一到这里后，安全策略只有一份：
 *
 * - 混合内容一律拒绝，不放行 file/content 协议；
 * - TLS 错误直接拒绝（登录页输入的是账号密码与授权码，证书失败绝不继续）；
 * - 渲染进程退出自己兜住并销毁死 WebView（不声明会让整个应用被系统一起收掉）；
 * - 非 http(s) 的自定义协议（如 miaccount://）一律拦截。
 */
@SuppressLint("SetJavaScriptEnabled")
internal fun createOAuthLoginWebView(
    context: Context,
    url: String,
    backgroundColor: Int,
    /** 为 null 时保持系统默认 UA；小米登录页需要标准移动端 Chrome UA 才不拒。 */
    userAgent: String? = null,
    enableZoom: Boolean = false,
    /** 返回 true 表示这一跳已被消费（回调 URL 命中），WebView 不再继续加载。 */
    consumeRedirect: (String?) -> Boolean = { false },
    /** 主框架加载失败；参数是 WebView 给的原始描述，文案由调用方决定。 */
    onMainFrameError: (String?) -> Unit = {},
    onSslError: () -> Unit = {},
    onRendererGone: () -> Unit = {},
    onCreated: (WebView) -> Unit = {},
): WebView = WebView(context).apply {
    onCreated(this)
    layoutParams = FrameLayout.LayoutParams(
        ViewGroup.LayoutParams.MATCH_PARENT,
        ViewGroup.LayoutParams.MATCH_PARENT,
    )
    setBackgroundColor(backgroundColor)
    setLayerType(View.LAYER_TYPE_NONE, null)
    settings.javaScriptEnabled = true
    settings.domStorageEnabled = true
    settings.databaseEnabled = true
    settings.loadsImagesAutomatically = true
    settings.useWideViewPort = true
    settings.loadWithOverviewMode = true
    settings.javaScriptCanOpenWindowsAutomatically = true
    settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
    settings.safeBrowsingEnabled = true
    settings.allowFileAccess = false
    settings.allowContentAccess = false
    settings.setSupportZoom(enableZoom)
    settings.builtInZoomControls = enableZoom
    settings.displayZoomControls = false
    if (userAgent != null) settings.userAgentString = userAgent

    CookieManager.getInstance().setAcceptCookie(true)
    CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)

    webViewClient = object : WebViewClient() {
        private fun intercept(target: String?): Boolean {
            if (consumeRedirect(target)) return true
            if (!target.isNullOrBlank() &&
                !target.startsWith("http://", ignoreCase = true) &&
                !target.startsWith("https://", ignoreCase = true)
            ) {
                return true
            }
            return false
        }

        override fun shouldOverrideUrlLoading(
            view: WebView?,
            request: WebResourceRequest?,
        ): Boolean = intercept(request?.url?.toString())

        @Deprecated("Deprecated in Java")
        override fun shouldOverrideUrlLoading(view: WebView?, url: String?): Boolean = intercept(url)

        override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
            if (consumeRedirect(url)) {
                view?.stopLoading()
                return
            }
            super.onPageStarted(view, url, favicon)
        }

        override fun onReceivedError(
            view: WebView?,
            request: WebResourceRequest?,
            error: WebResourceError?,
        ) {
            if (consumeRedirect(request?.url?.toString())) return
            // 只有主框架失败才提示；子资源失败的噪声太多。
            if (request?.isForMainFrame == true) onMainFrameError(error?.description?.toString())
        }

        override fun onReceivedSslError(
            view: WebView?,
            handler: SslErrorHandler?,
            error: SslError?,
        ) {
            handler?.cancel()
            onSslError()
        }

        override fun onRenderProcessGone(
            view: WebView?,
            detail: RenderProcessGoneDetail?,
        ): Boolean {
            runCatching {
                (view?.parent as? ViewGroup)?.removeView(view)
                view?.destroy()
            }
            onRendererGone()
            return true
        }
    }
    loadUrl(url)
}

/** 小米登录页要求的标准移动端 Chrome UA（自定义 UA 会被前端拒绝）。 */
internal const val MOBILE_CHROME_USER_AGENT =
    "Mozilla/5.0 (Linux; Android 16; RMX5200) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"
