package io.github.mangi.eta.ui.markdown

import android.annotation.SuppressLint
import android.graphics.Color as AndroidColor
import android.webkit.WebView
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebViewClient
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import org.json.JSONObject

/**
 * 离线 Mermaid：把 ```mermaid 代码块交给内置引擎渲染成图。
 *
 * 引擎（assets/mermaid/mermaid.min.js）只加载一次：WebView 打开固定外壳
 * `file:///android_asset/mermaid/viewer.html`，再通过 evaluateJavascript 把图源码送进去。
 * 不内联 2.5MB 脚本、不联网、不许 file 之外的访问，多图也不会反复分配大字符串。
 */
@Composable
internal fun ChatMermaidBlock(code: String, modifier: Modifier = Modifier) {
    var fullscreen by remember { mutableStateOf(false) }
    // 固定 240dp 会把高一点的流程图上下裁掉，改为渲染后按内容高度自适应。
    var cardHeightDp by remember(code) { mutableStateOf(240) }
    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .clickable { fullscreen = true },
    ) {
        MermaidWebView(
            code = code,
            zoom = false,
            modifier = Modifier.fillMaxWidth().height(cardHeightDp.dp),
            onMeasuredHeight = { px ->
                if (px > 0) cardHeightDp = px.coerceIn(120, 460)
            },
        )
    }
    if (fullscreen) {
        Dialog(
            onDismissRequest = { fullscreen = false },
            properties = DialogProperties(usePlatformDefaultWidth = false),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.surface)
                    .clickable { fullscreen = false },
            ) {
                MermaidWebView(code = code, zoom = true, modifier = Modifier.fillMaxSize())
            }
        }
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun MermaidWebView(
    code: String,
    zoom: Boolean,
    modifier: Modifier,
    onMeasuredHeight: ((Int) -> Unit)? = null,
) {
    AndroidView(
        modifier = modifier,
        factory = { ctx ->
            WebView(ctx).apply {
                setBackgroundColor(AndroidColor.TRANSPARENT)
                settings.javaScriptEnabled = true
                // 只允许读 asset 外壳；网络与 file 间跳转全部关闭。
                settings.allowFileAccess = true
                settings.allowContentAccess = false
                settings.allowFileAccessFromFileURLs = false
                settings.allowUniversalAccessFromFileURLs = false
                settings.blockNetworkLoads = true
                settings.setSupportZoom(zoom)
                settings.builtInZoomControls = zoom
                settings.displayZoomControls = false
                settings.useWideViewPort = zoom
                settings.loadWithOverviewMode = zoom
                webViewClient = object : WebViewClient() {
                    /**
                     * Mermaid 预览在独立的渲染进程里跑；进程被系统回收时若不声明处理，
                     * 系统会连应用一起杀掉（同仓库浏览器/米家授权页都做了这一步）。
                     * 这里只声明已处理并让该实例退出复用：下次进入组合时由 AndroidView
                     * 重新创建 WebView，用户也可重新打开该条消息重渲染。
                     */
                    override fun onRenderProcessGone(
                        view: WebView?,
                        detail: RenderProcessGoneDetail?,
                    ): Boolean {
                        view?.tag = null
                        return true
                    }

                    override fun onPageFinished(view: WebView, url: String?) {
                        view.tag = code
                        view.evaluateJavascript("window.renderDiagram(" + JSONObject.quote(code) + ")", null)
                        measureHeightLater(view, onMeasuredHeight)
                    }
                }
                loadUrl("file:///android_asset/mermaid/viewer.html")
            }
        },
        update = { view ->
            view.settings.setSupportZoom(zoom)
            view.settings.builtInZoomControls = zoom
            // 同一张图只渲染一次：外壳加载完成后 onPageFinished 已经画过了。
            if (view.tag != code) {
                view.tag = code
                view.evaluateJavascript("window.renderDiagram(" + JSONObject.quote(code) + ")", null)
                measureHeightLater(view, onMeasuredHeight)
            }
        },
        // 全屏弹窗关掉时把 WebView 一起销毁，否则每开一次都留一个沙箱进程。
        onRelease = { view ->
            runCatching {
                view.stopLoading()
                view.loadUrl("about:blank")
                view.destroy()
            }
        },
    )
}

/** mermaid.run 是异步渲染，等一小会儿再量 SVG 实际高度，避免量到空壳。 */
private fun measureHeightLater(view: WebView, onMeasuredHeight: ((Int) -> Unit)?) {
    if (onMeasuredHeight == null) return
    view.postDelayed({
        view.evaluateJavascript(
            "(function(){var s=document.querySelector('#stage svg');" +
                "return s?Math.ceil(s.getBoundingClientRect().height):0;})()",
        ) { raw ->
            val px = raw?.trim()?.trim('"')?.toFloatOrNull()?.toInt() ?: 0
            if (px > 0) onMeasuredHeight(px)
        }
    }, 700L)
}
