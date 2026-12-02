package io.github.mangi.eta.ui

import android.widget.Toast
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import io.github.mangi.eta.agent.github.GitHubAccountManager
import io.github.mangi.eta.agent.github.GitHubDeviceFlow
import io.github.mangi.eta.agent.github.GitHubTerminalSync
import io.github.mangi.eta.ui.adaptive.EtaGroupHorizontalPadding
import io.github.mangi.eta.ui.adaptive.EtaScaffoldPage
import io.github.mangi.eta.ui.adaptive.EtaSegmentedColumn
import io.github.mangi.eta.ui.adaptive.EtaSegmentedGroupSpacing
import io.github.mangi.eta.ui.adaptive.EtaSegmentedItemContainer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text as M3Text

/**
 * GitHub 账号页：设备码登录、状态展示、重新同步到终端、解除绑定。
 *
 * 文案直接用中文字面量，避免为一次性页面新增三套 strings 资源导致 key 不一致。
 */
@Composable
internal fun GitHubAccountSettingsScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var account by remember { mutableStateOf(GitHubAccountManager.account(context)) }
    var busy by remember { mutableStateOf(false) }
    var device by remember { mutableStateOf<GitHubDeviceFlow.DeviceCode?>(null) }
    var status by remember { mutableStateOf("") }

    EtaScaffoldPage(title = "GitHub 账号", onBack = onBack) {
        item(key = "github_state") {
            EtaSegmentedColumn(
                modifier = Modifier.padding(
                    start = EtaGroupHorizontalPadding,
                    end = EtaGroupHorizontalPadding,
                    bottom = EtaSegmentedGroupSpacing,
                ),
                title = "绑定状态",
            ) {
                item {
                    EtaSegmentedItemContainer {
                        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
                            val current = account
                            if (current == null) {
                                M3Text(text = "尚未绑定 GitHub 账号", style = MaterialTheme.typography.bodyLarge)
                                M3Text(
                                    text = "登录后可以把令牌同步进 Linux 终端，git 与 gh 直接可用。",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            } else {
                                M3Text(text = "已绑定：" + current.login, style = MaterialTheme.typography.bodyLarge)
                                M3Text(
                                    text = "令牌保存在应用私有目录，解除绑定会一并清除。",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            if (status.isNotBlank()) {
                                M3Text(
                                    text = status,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(top = 6.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
        item(key = "github_actions") {
            EtaSegmentedColumn(
                modifier = Modifier.padding(
                    start = EtaGroupHorizontalPadding,
                    end = EtaGroupHorizontalPadding,
                    bottom = EtaSegmentedGroupSpacing,
                ),
                title = "操作",
            ) {
                item {
                    EtaSegmentedItemContainer {
                        Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
                            val pending = device
                            if (pending != null) {
                                M3Text(
                                    text = "在浏览器打开 " + pending.verificationUri,
                                    style = MaterialTheme.typography.bodyMedium,
                                )
                                M3Text(
                                    text = "输入代码：" + pending.userCode,
                                    style = MaterialTheme.typography.titleMedium,
                                    modifier = Modifier.padding(top = 4.dp),
                                )
                                M3Text(
                                    text = "等待授权中…",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(top = 4.dp),
                                )
                            }
                            androidx.compose.material3.TextButton(
                                enabled = !busy,
                                onClick = {
                                    busy = true
                                    status = ""
                                    scope.launch {
                                        try {
                                            val code = GitHubDeviceFlow.request()
                                            device = code
                                            val token = GitHubDeviceFlow.awaitToken(code)
                                            val login = GitHubDeviceFlow.fetchLogin(token)
                                                .ifBlank { "github" }
                                            GitHubAccountManager.save(context, login, token)
                                            account = GitHubAccountManager.account(context)
                                            val synced = GitHubTerminalSync.sync(context, login, token)
                                            status = if (synced.ok) "已登录并同步到终端" else "已登录；终端同步失败：" + synced.detail
                                        } catch (cancelled: CancellationException) {
                                            throw cancelled
                                        } catch (failure: Exception) {
                                            status = failure.message ?: "登录失败"
                                        } finally {
                                            device = null
                                            busy = false
                                        }
                                    }
                                },
                            ) { M3Text(text = if (account == null) "登录 GitHub" else "重新登录") }
                            val current = account
                            if (current != null) {
                                androidx.compose.material3.TextButton(
                                    enabled = !busy,
                                    onClick = {
                                        busy = true
                                        scope.launch {
                                            try {
                                                val synced = GitHubTerminalSync.sync(context, current.login, current.token)
                                                status = if (synced.ok) "已重新写入终端凭据" else "同步失败：" + synced.detail
                                            } finally {
                                                busy = false
                                            }
                                        }
                                    },
                                ) { M3Text(text = "重新同步到终端") }
                                androidx.compose.material3.TextButton(
                                    enabled = !busy,
                                    onClick = {
                                        GitHubAccountManager.clear(context)
                                        account = null
                                        status = "已解除绑定；终端里已写入的凭据请手动删除"
                                        Toast.makeText(context, "已解除绑定", Toast.LENGTH_SHORT).show()
                                    },
                                ) { M3Text(text = "解除绑定") }
                            }
                        }
                    }
                }
            }
        }
    }
}
