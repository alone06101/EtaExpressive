package io.github.mangi.eta.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import io.github.mangi.eta.config.InstructionTemplateStore
import io.github.mangi.eta.ui.adaptive.EtaDimens
import io.github.mangi.eta.ui.adaptive.EtaScaffoldPage

/**
 * 指令注入工作台：把常用的附加指令存成模板，按作用域拼进系统提示。
 *
 * 作用域只有两种，刻意保持简单：全局（所有会话）与指定会话。
 * 模板内容不参与工具声明、不改写内置规则，只追加在系统提示末尾。
 */
@Composable
internal fun InstructionWorkspaceScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    var templates by remember { mutableStateOf(InstructionTemplateStore.list(context)) }
    var editing by remember { mutableStateOf<InstructionTemplateStore.Template?>(null) }
    var creating by remember { mutableStateOf(false) }

    fun reload() {
        templates = InstructionTemplateStore.list(context)
    }

    EtaScaffoldPage(title = "指令注入工作台", onBack = onBack) {
        item {
            SectionCard(title = "说明") {
                Text(
                    text = "这里保存的是「每次都要跟模型说的话」。启用的模板会追加到系统提示末尾，"
                        + "不改写内置规则；全局模板对所有会话生效，会话模板只对指定会话生效。",
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
        if (templates.isEmpty()) {
            item {
                SectionCard(title = "还没有指令模板") {
                    Text(text = "点下方「新建指令」添加第一条。", style = MaterialTheme.typography.bodySmall)
                }
            }
        }
        items(items = templates, key = { it.id }) { template ->
            SectionCard(title = template.title) {
                Text(
                    text = template.content,
                    style = MaterialTheme.typography.bodySmall,
                    fontFamily = FontFamily.Monospace,
                    maxLines = 4,
                )
                Text(
                    text = if (template.scope == InstructionTemplateStore.Scope.SESSION) {
                        "仅会话 " + template.sessionId.take(12)
                    } else {
                        "全局"
                    },
                    style = MaterialTheme.typography.labelSmall,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(EtaDimens.SpaceSm),
                ) {
                    Switch(
                        checked = template.enabled,
                        onCheckedChange = { next ->
                            InstructionTemplateStore.setEnabled(context, template.id, next)
                            reload()
                        },
                    )
                    TextButton(onClick = { editing = template }) { Text("编辑") }
                    TextButton(
                        onClick = {
                            InstructionTemplateStore.remove(context, template.id)
                            reload()
                        },
                    ) { Text("删除") }
                }
            }
        }
        item {
            TextButton(onClick = { creating = true }) { Text("新建指令") }
        }
    }

    if (creating) {
        TemplateEditorDialog(
            existing = null,
            onDismiss = { creating = false },
            onSave = { title, content, scope, sessionId ->
                InstructionTemplateStore.save(context, null, title, content, scope, sessionId, true)
                creating = false
                reload()
            },
        )
    }
    editing?.let { target ->
        TemplateEditorDialog(
            existing = target,
            onDismiss = { editing = null },
            onSave = { title, content, scope, sessionId ->
                InstructionTemplateStore.save(context, target.id, title, content, scope, sessionId, target.enabled)
                editing = null
                reload()
            },
        )
    }
}

/** 新建/编辑模板的对话框。 */
@Composable
private fun TemplateEditorDialog(
    existing: InstructionTemplateStore.Template?,
    onDismiss: () -> Unit,
    onSave: (String, String, InstructionTemplateStore.Scope, String) -> Unit,
) {
    var title by remember { mutableStateOf(existing?.title ?: "") }
    var content by remember { mutableStateOf(existing?.content ?: "") }
    var scope by remember { mutableStateOf(existing?.scope ?: InstructionTemplateStore.Scope.GLOBAL) }
    var sessionId by remember { mutableStateOf(existing?.sessionId ?: "") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "新建指令" else "编辑指令") },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(EtaDimens.SpaceSm),
            ) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("标题") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = content,
                    onValueChange = { content = it },
                    label = { Text("指令内容") },
                    minLines = 4,
                    maxLines = 8,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(
                        onClick = {
                            scope = if (scope == InstructionTemplateStore.Scope.GLOBAL) {
                                InstructionTemplateStore.Scope.SESSION
                            } else {
                                InstructionTemplateStore.Scope.GLOBAL
                            }
                        },
                    ) {
                        Text(
                            if (scope == InstructionTemplateStore.Scope.GLOBAL) "作用域：全局（点击切换）" else "作用域：仅会话（点击切换）",
                        )
                    }
                }
                if (scope == InstructionTemplateStore.Scope.SESSION) {
                    OutlinedTextField(
                        value = sessionId,
                        onValueChange = { sessionId = it },
                        label = { Text("会话 ID") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = content.isNotBlank(),
                onClick = { onSave(title, content, scope, sessionId) },
            ) { Text("保存") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } },
    )
}

/** 本页自带的卡片容器（设置页没有共享的 SectionCard）。 */
@Composable
private fun SectionCard(title: String, content: @Composable () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = EtaDimens.SpaceXs)
            .clip(MaterialTheme.shapes.large)
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .border(
                width = EtaDimens.SmallRingStroke,
                color = MaterialTheme.colorScheme.outlineVariant,
                shape = MaterialTheme.shapes.large,
            )
            .padding(EtaDimens.SpaceMd),
        verticalArrangement = Arrangement.spacedBy(EtaDimens.SpaceXs),
    ) {
        Text(text = title, style = MaterialTheme.typography.titleSmall)
        content()
    }
}
