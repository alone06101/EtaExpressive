package io.github.mangi.eta.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import io.github.mangi.eta.R
import io.github.mangi.eta.agent.localserver.LocalChatServerManager
import io.github.mangi.eta.agent.localserver.LocalServerSettings
import io.github.mangi.eta.agent.localserver.LocalServerStatus
import io.github.mangi.eta.ui.adaptive.EtaSwitchRow

/**
 * 设置页「本地对话服务」：总开关 + 局域网开关 + 运行状态（端点与令牌）。
 * 开关直接驱动 [LocalChatServerManager]；状态取自其 StateFlow，配置取自 [LocalServerSettings]。
 */
@Composable
internal fun LocalServerSettings(
    modifier: Modifier = Modifier,
    leading: (@Composable () -> Unit)? = null,
) {
    val context = LocalContext.current
    val status by LocalChatServerManager.status.collectAsState()
    val config = remember(status) { LocalServerSettings.load(context) }
    val running = status is LocalServerStatus.Running
    val summary = when (val current = status) {
        is LocalServerStatus.Running -> current.addresses.joinToString(" · ")
        is LocalServerStatus.Failed -> stringResource(R.string.local_server_failed, current.reason)
        LocalServerStatus.Starting -> stringResource(R.string.local_server_starting)
        LocalServerStatus.Stopped -> stringResource(R.string.local_server_off)
    }
    EtaSwitchRow(
        title = stringResource(R.string.local_server_title),
        summary = summary,
        summaryOff = stringResource(R.string.local_server_summary),
        checked = running,
        modifier = modifier,
        leading = leading,
        onCheckedChange = { enabled ->
            if (enabled) LocalChatServerManager.start(context) else LocalChatServerManager.stop(context)
        },
    )
    if (running) {
        EtaSwitchRow(
            title = stringResource(R.string.local_server_lan),
            summary = stringResource(R.string.local_server_token) + ": " + config.token,
            checked = config.lanAccess,
            modifier = modifier,
            onCheckedChange = { lan ->
                LocalServerSettings.save(context, LocalServerSettings.load(context).copy(lanAccess = lan))
                LocalChatServerManager.start(context)
            },
        )
    }
}
