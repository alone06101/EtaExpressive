package io.github.mangi.eta.ui.markdown

import android.graphics.Color as AndroidColor
import android.webkit.WebView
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.unit.dp

/**
 * 离线 Mermaid：把 ```mermaid 代码块交给内置引擎渲染成图。
 *
 * 引擎（mermaid.min.js，约 2.5MB）随 APK 打进 assets，运行时内联进 HTML，
 * WebView 关闭网络加载与文件访问，只渲染本地内容；点击图表打开全屏，
 * 全屏用 WebView 自带的缩放控件支持双指缩放。
 */
@Composable
internal fun ChatMermaidBlock(code: String, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    var fullscreen by remember { mutableStateOf(false) }
    val html = remember(code) { MermaidRenderer.buildHtml(context, code) }
    if (html == null) {
        Text(
            text = "Mermaid 引擎未就绪（assets/mermaid/mermaid.min.js 缺失）",
            modifier = modifier.padding(8.dp),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        return
    }
    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .clickable { fullscreen = true },
    ) {
        MermaidWebView(html = html, zoom = false, modifier = Modifier.fillMaxWidth().height(240.dp))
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
                MermaidWebView(html = html, zoom = true, modifier = Modifier.fillMaxSize())
            }
        }
    }
}

@Composable
private fun MermaidWebView(html: String, zoom: Boolean, modifier: Modifier) {
    AndroidView(
        modifier = modifier,
        factory = { ctx ->
            WebView(ctx).apply {
                setBackgroundColor(AndroidColor.TRANSPARENT)
                settings.javaScriptEnabled = true
                settings.allowFileAccess = false
                settings.allowContentAccess = false
                settings.blockNetworkLoads = true
                settings.setSupportZoom(zoom)
                settings.builtInZoomControls = zoom
                settings.displayZoomControls = false
                settings.useWideViewPort = zoom
                settings.loadWithOverviewMode = zoom
                webViewClient = WebViewClient()
                loadDataWithBaseURL(null, html, "text/html", "utf-8", null)
            }
        },
        update = { view ->
            view.settings.setSupportZoom(zoom)
            view.settings.builtInZoomControls = zoom
        },
    )
}

/** HTML 拼装：引擎内联、图源码转义，securityLevel 用 strict。 */
internal object MermaidRenderer {
    fun buildHtml(context: android.content.Context, code: String): String? {
        val engine = runCatching {
            context.assets.open("mermaid/mermaid.min.js").bufferedReader().use { it.readText() }
        }.getOrNull() ?: return null
        val escaped = code
            .replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
        return buildString {
            append("<!DOCTYPE html><html><head>")
            append("<meta name=\"viewport\" content=\"width=device-width, initial-scale=1\">")
            append("<style>html,body{margin:0;padding:6px;background:transparent;}")
            append("svg{max-width:100%;height:auto;}</style>")
            append("<script>")
            append(engine)
            append("</script></head><body>")
            append("<div class=\"mermaid\">")
            append(escaped)
            append("</div>")
            append("<script>")
            append("mermaid.initialize({startOnLoad:true,securityLevel:'strict',theme:'default'});")
            append("</script></body></html>")
        }
    }
}
