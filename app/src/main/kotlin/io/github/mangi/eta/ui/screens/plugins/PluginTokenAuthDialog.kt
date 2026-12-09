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
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import io.github.mangi.eta.agent.plugin.model.PluginAuthSpec
import io.github.mangi.eta.ui.adaptive.EtaDimens

/**
 * token 类鉴权的填写框（例如 GitHub Personal Access Token）。
 *
 * 与网页登录不同：没有 WebView，直接把 manifest 声明的 fields 渲染成输入框。
 * secret=true 的字段用密码样式，只在保存时落盘，不写日志。
 */
@Composable
internal fun PluginTokenAuthDialog(
    pluginName: String,
    spec: PluginAuthSpec,
    initialValues: Map<String, String>,
    onDismiss: () -> Unit,
    onSave: (Map<String, String>) -> Unit,
) {
    val values = remember(spec) { mutableStateMapOf<String, String>().apply { putAll(initialValues) } }
    var error by remember { mutableStateOf<String?>(null) }

    Dialog(onDismissRequest = onDismiss) {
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
                Text("填写 " + pluginName + " 的凭据", style = MaterialTheme.typography.titleMedium)
                spec.hint.takeIf { it.isNotBlank() }?.let { hint ->
                    Text(
                        text = hint,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                spec.fields.forEach { field ->
                    OutlinedTextField(
                        value = values[field.key].orEmpty(),
                        onValueChange = { values[field.key] = it },
                        label = { Text(if (field.required) field.label + " *" else field.label) },
                        placeholder = if (field.placeholder.isBlank()) {
                            null
                        } else {
                            { Text(field.placeholder) }
                        },
                        singleLine = true,
                        visualTransformation = if (field.secret) {
                            PasswordVisualTransformation()
                        } else {
                            VisualTransformation.None
                        },
                        modifier = Modifier.fillMaxWidth(),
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
                            val missing = spec.fields
                                .filter { it.required }
                                .filter { values[it.key].isNullOrBlank() }
                            if (missing.isNotEmpty()) {
                                error = "请填写：" + missing.joinToString("、") { it.label }
                            } else {
                                error = null
                                onSave(values.toMap())
                            }
                        },
                    ) { Text("保存") }
                }
            }
        }
    }
}
