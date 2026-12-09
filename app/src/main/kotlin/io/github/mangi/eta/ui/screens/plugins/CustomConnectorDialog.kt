package io.github.mangi.eta.ui.screens.plugins

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.unit.dp
import io.github.mangi.eta.ui.adaptive.EtaDimens
import androidx.compose.ui.window.Dialog
import io.github.mangi.eta.agent.plugin.connector.CustomWebConnectorGenerator

/**
 * 「零代码自定义网站连接器」的填写表单。
 *
 * 用户只需给站点名和登录页地址，其余（manifest、权限、main.js 工具）全部自动生成。
 * 生成失败的原因直接显示在表单里，不静默吞掉——大部分是网址写错或域名不合法。
 */
@Composable
internal fun CustomConnectorDialog(
    onDismiss: () -> Unit,
    onCreate: (io.github.mangi.eta.agent.plugin.connector.GeneratedConnectorSpec) -> Unit,
) {
    var name by remember { mutableStateOf("") }
    var loginUrl by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var desktopMode by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    Dialog(onDismissRequest = onDismiss) {
        // 必须有 Surface：Dialog 默认透明，内容直接叠在插件页上会糊成一片。
        Surface(
            shape = MaterialTheme.shapes.large,
            tonalElevation = 6.dp,
            color = MaterialTheme.colorScheme.surface,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(EtaDimens.SpaceLg),
                verticalArrangement = Arrangement.spacedBy(EtaDimens.SpaceMd),
            ) {
            Text("自定义网站连接器", style = MaterialTheme.typography.titleMedium)
            Text(
                text = "填站点名与登录页地址，自动生成一个带登录态复用能力的插件。" +
                    "生成后到插件详情点「去登录」完成一次登录。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            OutlinedTextField(
                value = name,
                onValueChange = { name = it.take(48) },
                label = { Text("站点名称") },
                placeholder = { Text("例如 Pixiv") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = loginUrl,
                onValueChange = { loginUrl = it },
                label = { Text("登录页地址") },
                placeholder = { Text("https://www.example.com/login") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = description,
                onValueChange = { description = it.take(200) },
                label = { Text("说明（可选）") },
                modifier = Modifier.fillMaxWidth(),
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Switch(checked = desktopMode, onCheckedChange = { desktopMode = it })
                Text(
                    text = "用桌面版页面登录",
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(start = EtaDimens.SpaceSm),
                )
            }
            error?.let { message ->
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(EtaDimens.SpaceSm)) {
                TextButton(onClick = onDismiss) { Text("取消") }
                TextButton(
                    onClick = {
                        val spec = runCatching {
                            CustomWebConnectorGenerator.generate(
                                rawName = name,
                                rawLoginUrl = loginUrl,
                                rawDescription = description,
                                desktopMode = desktopMode,
                            )
                        }
                        spec.fold(
                            onSuccess = { error = null; onCreate(it) },
                            onFailure = { error = it.message ?: "生成失败，请检查填写内容" },
                        )
                    },
                    ) { Text("创建") }
                }
            }
        }
    }
}
