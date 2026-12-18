import pathlib
import unittest

ROOT = pathlib.Path(__file__).resolve().parents[3]
SOURCE = ROOT / 'src/main/kotlin/io/github/mangi/eta'

class WebViewRendererExitContractTest(unittest.TestCase):
    def test_all_installed_clients_handle_renderer_exit(self):
        sources = [p for p in SOURCE.rglob('*.kt') if 'object : WebViewClient()' in p.read_text()]
        # 全仓两个匿名 WebViewClient：浏览器池（带退休逻辑）与米家 OAuth 授权页
        # （渲染进程崩溃即销毁，用户经顶栏「清 Cookie 重载」换 key 重建）。
        # 米家 WebView 此前漏登记（MijiaSettingsScreen 旧实现无 onRenderProcessGone），
        # 路由化重建时一并补齐。
        # 第三个是 Markdown 的 Mermaid 预览（viewer.html + AndroidView）：同样必须声明
        # onRenderProcessGone，否则渲染进程被回收时系统会连应用一起杀。
        # 第四个是插件网页登录对话框（应用内 WebView 登录第三方站点）。
        # 284 把米家授权页与插件登录对话框合并成 ui/components/OAuthLoginWebView.kt 里的
        # 唯一 createOAuthLoginWebView（onRenderProcessGone 也搬进去了），两个调用方不再
        # 各自持有一个匿名 WebViewClient——期望集合跟着从三个换成这里列出的两个。
        self.assertEqual(
            {'BrowserUseManager.kt', 'ChatMermaidBlock.kt', 'OAuthLoginWebView.kt'},
            {p.name for p in sources},
        )
        for path in sources:
            self.assertIn('override fun onRenderProcessGone', path.read_text(), str(path))

    def test_both_pool_creation_paths_wire_retirement(self):
        source = (SOURCE / 'agent/browser/ported/browser/BrowserTabPool.kt').read_text()
        self.assertEqual(2, source.count('manager.onRendererGone = { handleRendererGone(manager) }'))
        retirement = source.split('private fun handleRendererGone(')[1].split('private fun handleCloseWindow(')[0]
        self.assertIn('it.manager === manager', retirement)
        self.assertIn('savedURLs.remove', retirement)
        self.assertNotIn('loadURL(', retirement)
        self.assertNotIn('createTab(', retirement)

    def test_dead_renderer_disposal_does_not_send_page_commands(self):
        source = (SOURCE / 'agent/browser/ported/browser/BrowserUseManager.kt').read_text()
        disposal = source.split('private fun dispose(')[1].split('fun loadURL(')[0]
        for call in ['webView.stopLoading(', 'webView.evaluateJavascript(', 'webView.reload(', 'webView.loadUrl(']:
            self.assertNotIn(call, disposal)
        self.assertIn('if (destroyed) return', disposal)
        self.assertIn('pendingEvaluations.clear()', disposal)
        self.assertIn('webView.destroy()', disposal)
