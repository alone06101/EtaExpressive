package io.github.mangi.eta.ui.screens.plugins

import androidx.compose.ui.graphics.toArgb
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.mangi.eta.ui.components.createOAuthLoginWebView
import io.github.mangi.eta.ui.adaptive.EtaDimens
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import io.github.mangi.eta.agent.plugin.model.PluginAuthSpec

/**
 * 插件网页登录对话框。
 *
 * 用应用自己的 WebView 登录（不是系统浏览器）：Cookie 只存在这个 WebView 里，
 * 登录完成后由 CookieManager 读出来交给插件隔离空间；
 * 系统浏览器的 Cookie 属于别的存储域，app 读不到。
 *
 * 挂在 Dialog 上而不是新路由：路由表有十处硬契约要同步，这里没必要动。
 */
@Composable
internal fun PluginAuthLoginDialog(
    pluginName: String,
    spec: PluginAuthSpec,
    onDismiss: () -> Unit,
    onLoggedIn: (cookieHeader: String) -> Unit,
) {
    var pageError by remember { mutableStateOf<String?>(null) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    val background = MaterialTheme.colorScheme.background

    /** 按声明的域名逐个取 Cookie，拼成可直接用于请求头的字符串。 */
    fun collectCookies(): String {
        val manager = CookieManager.getInstance()
        val parts = mutableListOf<String>()
        spec.cookieDomains.forEach { domain ->
            val url = if (domain.startsWith("http")) domain else "https://" + domain + "/"
            runCatching { manager.getCookie(url) }.getOrNull()
                ?.takeIf { it.isNotBlank() }
                ?.let { parts += it }
        }
        if (parts.isEmpty()) {
            // 域名列表为空时退回登录页本身的 Cookie。
            runCatching { manager.getCookie(spec.loginUrl) }.getOrNull()
                ?.takeIf { it.isNotBlank() }
                ?.let { parts += it }
        }
        return parts.distinct().joinToString("; ")
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(modifier = Modifier.fillMaxSize()) {
            Column(modifier = Modifier.fillMaxSize()) {
                Column(modifier = Modifier.padding(horizontal = EtaDimens.SpaceLg, vertical = EtaDimens.SpaceMd)) {
                    Text(
                        text = "登录 " + pluginName,
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Text(
                        text = spec.hint.ifBlank {
                            "在下方页面完成登录后点「我已完成登录」，插件会复用这次登录状态。"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    pageError?.let { error ->
                        Text(
                            text = error,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                }
                AndroidView(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    factory = { viewContext ->
                        createOAuthLoginWebView(
                            context = viewContext,
                            url = spec.loginUrl,
                            backgroundColor = background.toArgb(),
                            onMainFrameError = { detail ->
                                pageError = "页面加载失败：" + (detail ?: "")
                            },
                            onRendererGone = {
                                pageError = "登录页的渲染进程已退出，请关闭后重新打开登录"
                                webViewRef = null
                            },
                            onCreated = { webViewRef = it },
                        )
                    },
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = EtaDimens.SpaceSm, vertical = EtaDimens.SpaceSm),
                ) {
                    TextButton(onClick = onDismiss) { Text("取消") }
                    TextButton(
                        onClick = {
                            val cookie = collectCookies()
                            val required = spec.checkCookie
                            when {
                                cookie.isBlank() -> {
                                    pageError = "还没有拿到登录状态，请先在页面上完成登录"
                                }
                                // 声明了判定键就要它真的出现：只看"有 Cookie"会把游客态当成已登录。
                                required != null && !cookie.contains(required + "=") -> {
                                    pageError = "还缺少 " + required + "，可能尚未登录成功，请在页面上重新登录"
                                }
                                else -> onLoggedIn(cookie)
                            }
                        },
                    ) { Text("我已完成登录") }
                }
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            webViewRef?.let { view ->
                runCatching {
                    (view.parent as? ViewGroup)?.removeView(view)
                    view.stopLoading()
                    view.destroy()
                }
            }
            webViewRef = null
        }
    }
}
