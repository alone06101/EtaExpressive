package io.github.mangi.eta.ui.screens.plugins

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.mangi.eta.agent.plugin.model.InstalledPluginRecord
import io.github.mangi.eta.agent.plugin.model.PendingPluginInstall
import io.github.mangi.eta.ui.adaptive.EtaDimens
import io.github.mangi.eta.ui.adaptive.EtaExtendedFab
import io.github.mangi.eta.ui.adaptive.EtaScaffoldPage
import io.github.mangi.eta.ui.state.AgentPluginsStore
import io.github.mangi.eta.ui.state.AgentPluginsUiState

/**
 * 插件中心（expr 版）。
 *
 * 与 eta-flat 三屏（列表/详情/面板）的差别：合并为单页，用 expr 的 EtaScaffoldPage
 * 与 Material3 基件重写；面板打开仍走 [AgentPluginsStore.openPanel]。
 */
@Composable
internal fun PluginCenterScreen(
    state: AgentPluginsUiState,
    store: AgentPluginsStore,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val listState = rememberLazyListState()
    var deleteTarget by remember { mutableStateOf<InstalledPluginRecord?>(null) }
    var showConnectorDialog by remember { mutableStateOf(false) }
    var authTarget by remember { mutableStateOf<InstalledPluginRecord?>(null) }
    // 登录态存在 SharedPreferences 里，不是 Compose state；
    // 保存后自增这个令牌，让下面读登录状态的 remember 重新求值。
    var authTick by remember { androidx.compose.runtime.mutableIntStateOf(0) }
    val picker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) store.importArchive(uri.toString())
    }

    EtaScaffoldPage(
        title = "插件",
        onBack = onBack,
        modifier = modifier,
        listState = listState,
        floatingActionButton = {
            EtaExtendedFab(
                text = "导入插件",
                icon = Icons.Rounded.Add,
                expanded = true,
                onClick = {
                    if (!state.isImporting) {
                        picker.launch(
                            arrayOf(
                                "application/zip",
                                "application/x-zip-compressed",
                                "application/octet-stream",
                                "*/*",
                            ),
                        )
                    }
                },
            )
        },
    ) {
        // 内置连接器：四个模板，点一下就走标准安装通道。
        items(
            items = io.github.mangi.eta.agent.plugin.connector.BuiltinConnectors.all,
            key = { "builtin-" + it.id },
        ) { template ->
            val installed = state.plugins.any { it.manifest.id == template.id }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = EtaDimens.SpaceLg, vertical = EtaDimens.SpaceSm),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(template.name, style = MaterialTheme.typography.bodyLarge)
                    Text(
                        text = template.description,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (installed) {
                    Text(
                        text = "已启用",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                } else {
                    TextButton(onClick = { store.installBuiltinConnector(template) }) {
                        Text("启用")
                    }
                }
            }
        }
        item(key = "custom-connector") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
                    .clickable { showConnectorDialog = true },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Language,
                    contentDescription = null,
                )
                Column(modifier = Modifier.padding(start = 12.dp)) {
                    Text("自定义网站连接器", style = MaterialTheme.typography.bodyLarge)
                    Text(
                        text = "填站点名和登录页，自动生成带登录态复用能力的插件",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        if (state.isImporting) {
            item(key = "importing") {
                Text(
                    text = "正在解包与校验插件…",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = EtaDimens.SpaceLg, vertical = EtaDimens.SpaceSm),
                )
            }
        }

        if (state.pendingInstalls.isNotEmpty()) {
            item(key = "pending-header") { SectionTitle("待确认安装") }
            items(state.pendingInstalls, key = { "pending-" + it.stagingId }) { pending ->
                PendingInstallRow(
                    pending = pending,
                    onConfirm = { store.confirmPendingInstall(pending.stagingId) },
                    onDismiss = { store.dismissPendingInstall(pending.stagingId) },
                )
            }
        }

        item(key = "installed-header") { SectionTitle("已安装 · " + state.plugins.size) }

        if (state.plugins.isEmpty()) {
            item(key = "empty") {
                Text(
                    text = "还没有安装插件。可以让 AI 用 plugin-builder 生成一个 .etaplugin，或点右下角直接导入。",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = EtaDimens.SpaceLg, vertical = EtaDimens.SpaceSm),
                )
            }
        }

        items(state.plugins, key = { "plugin-" + it.manifest.id }) { record ->
            PluginRow(
                record = record,
                busy = state.busyPluginId == record.manifest.id,
                onToggle = { enabled -> store.togglePlugin(record.manifest.id, enabled) },
                onDelete = { deleteTarget = record },
                onLogin = { authTarget = record },
                authTick = authTick,
            )
        }
    }

    authTarget?.let { record ->
        record.manifest.auth?.let { auth ->
            if (auth.type == "token") {
                PluginTokenAuthDialog(
                    pluginName = record.manifest.name,
                    spec = auth,
                    initialValues = auth.fields.associate { field ->
                        field.key to (io.github.mangi.eta.agent.plugin.runtime.PluginAuthStore
                            .field(context, record.manifest.id, field.key) ?: "")
                    },
                    onDismiss = { authTarget = null },
                    onSave = { values ->
                        values.forEach { (key, value) ->
                            io.github.mangi.eta.agent.plugin.runtime.PluginAuthStore
                                .saveField(context, record.manifest.id, key, value)
                        }
                        authTick++
                        authTarget = null
                    },
                )
            } else {
            PluginAuthLoginDialog(
                pluginName = record.manifest.name,
                spec = auth,
                onDismiss = { authTarget = null },
                onLoggedIn = { cookie ->
                    io.github.mangi.eta.agent.plugin.runtime.PluginAuthStore
                        .save(context, record.manifest.id, cookie)
                    authTick++
                    authTarget = null
                },
            )
            }
        }
    }

    if (showConnectorDialog) {
        CustomConnectorDialog(
            onDismiss = { showConnectorDialog = false },
            onCreate = { spec ->
                showConnectorDialog = false
                store.installGeneratedConnector(spec)
            },
        )
    }

    deleteTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = { Text("删除插件") },
            text = {
                Text(
                    "将删除「" + target.manifest.name + "」及其私有存储（" +
                        (store.storageSizeBytes(target.manifest.id) / 1024).toString() +
                        " KB）。该操作不可撤销。",
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    store.uninstallPlugin(target.manifest.id)
                    deleteTarget = null
                }) { Text("删除") }
            },
            dismissButton = {
                TextButton(onClick = { deleteTarget = null }) { Text("取消") }
            },
        )
    }

    state.notice?.let { notice ->
        AlertDialog(
            onDismissRequest = { store.dismissNotice() },
            title = { Text(notice.title) },
            text = { Text(notice.message) },
            confirmButton = {
                TextButton(onClick = { store.dismissNotice() }) {
                    Text(if (notice.isError) "知道了" else "好")
                }
            },
        )
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = EtaDimens.SpaceLg, end = EtaDimens.SpaceLg, top = EtaDimens.SpaceLg, bottom = EtaDimens.SpaceSm),
    )
}

@Composable
private fun PluginRow(
    record: InstalledPluginRecord,
    busy: Boolean,
    onToggle: (Boolean) -> Unit,
    onDelete: () -> Unit,
    onLogin: () -> Unit,
    authTick: Int = 0,
) {
    val manifest = record.manifest
    val context = androidx.compose.ui.platform.LocalContext.current
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = EtaDimens.SpaceLg, vertical = EtaDimens.SpaceXs),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = EtaDimens.SpaceLg, vertical = EtaDimens.SpaceMd),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = manifest.name + "  v" + manifest.version,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = manifest.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                val permissions = manifest.permissions.joinToString(", ") { it.key }
                if (permissions.isNotBlank()) {
                    Text(
                        text = "权限：" + permissions,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (record.registeredTools.isNotEmpty()) {
                    Text(
                        text = "工具 · " + record.registeredTools.size,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                if (record.circuitBroken) {
                    Text(
                        text = "已熔断：" + (record.lastError ?: "连续失败"),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
                // 需要网页登录态的插件：给出登录入口与当前状态。
                manifest.auth?.let { auth ->
                    val isToken = auth.type == "token"
                    // remember(authTick)：登录态不在 Compose 的 state 里，
                    // 靠这个令牌在保存后重新读一次，否则按钮文案会一直停在旧值。
                    val ready = androidx.compose.runtime.remember(authTick, manifest.id, isToken) {
                        if (isToken) {
                            // token：必填字段都填了才算就绪。
                            auth.fields.filter { it.required }.all { field ->
                                io.github.mangi.eta.agent.plugin.runtime.PluginAuthStore
                                    .field(context, manifest.id, field.key) != null
                            }
                        } else {
                            io.github.mangi.eta.agent.plugin.runtime.PluginAuthStore
                                .isLoggedIn(context, manifest.id)
                        }
                    }
                    TextButton(onClick = onLogin) {
                        Text(
                            when {
                                isToken && ready -> "已填写 · 修改凭据"
                                isToken -> "填写凭据"
                                ready -> "已登录 · 重新登录"
                                else -> "去登录"
                            },
                        )
                    }
                    Text(
                        text = when {
                            isToken -> if (ready) {
                                "凭据已保存"
                            } else {
                                "需要 " + auth.fields.joinToString("、") { it.label }
                            }
                            ready -> "登录态可用于 " + auth.cookieDomains.joinToString(", ").ifBlank { "未声明站点" }
                            else -> "需要登录 " + auth.loginUrl
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Switch(
                checked = record.enabled && !record.circuitBroken,
                enabled = !busy,
                onCheckedChange = onToggle,
            )
            IconButton(onClick = onDelete, enabled = !busy) {
                Icon(Icons.Rounded.Delete, contentDescription = "删除插件")
            }
        }
    }
}

@Composable
private fun PendingInstallRow(
    pending: PendingPluginInstall,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    val manifest = pending.manifest
    Surface(
        color = MaterialTheme.colorScheme.secondaryContainer,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = EtaDimens.SpaceLg, vertical = EtaDimens.SpaceXs),
    ) {
        Column(
            modifier = Modifier.padding(EtaDimens.SpaceLg),
            verticalArrangement = Arrangement.spacedBy(EtaDimens.SpaceSm),
        ) {
            Text(
                text = manifest.name + "（来自 " + pending.sourceLabel + "）",
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = manifest.description,
                style = MaterialTheme.typography.bodySmall,
            )
            Text(
                text = "权限：" + manifest.permissions.joinToString(", ") { it.key },
                style = MaterialTheme.typography.labelSmall,
            )
            // 安装前明确告知：这个插件要复用网页登录态，并给出登录页地址。
            manifest.auth?.let { auth ->
                Text(
                    text = "该插件要求复用网页登录态（登录页 " + auth.loginUrl + "）" +
                        if (auth.cookieDomains.isEmpty()) "" else "，站点 " + auth.cookieDomains.joinToString(", "),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }
            if (pending.registeredTools.isNotEmpty()) {
                Text(
                    text = "将注册工具：" + pending.registeredTools.joinToString(", ") { it.name },
                    style = MaterialTheme.typography.labelSmall,
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(EtaDimens.SpaceSm)) {
                TextButton(onClick = onConfirm) { Text("确认安装") }
                TextButton(onClick = onDismiss) { Text("忽略") }
            }
        }
    }
}
