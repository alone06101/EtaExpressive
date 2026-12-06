package io.github.mangi.eta.ui.components.plugin

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.mangi.eta.agent.plugin.model.PluginTone
import io.github.mangi.eta.agent.plugin.model.PluginViewDocument
import io.github.mangi.eta.agent.plugin.model.PluginViewNode

/**
 * 插件声明式视图渲染器（expr 版）。
 *
 * 与 eta-flat 原版差别：不引入 Flat 主题体系与自研图表组件，图表/步骤块降级为
 * 「标签 + 数值」文本行，颜色统一走 MaterialTheme。交互一律通过 [onAction] 回传
 * `action` 字符串，宿主再分派给插件 main.js。
 */
@Composable
internal fun PluginViewRenderer(
    document: PluginViewDocument,
    modifier: Modifier = Modifier,
    onAction: (actionId: String, value: Any?) -> Unit = { _, _ -> },
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        document.title?.takeIf { it.isNotBlank() }?.let { title ->
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
        }
        RenderNode(document.root, onAction)
        if (document.truncated) {
            Text(
                text = "视图内容过大，已截断显示",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        document.warnings.firstOrNull()?.let { warning ->
            Text(
                text = warning,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
        }
    }
}

@Composable
private fun RenderNode(node: PluginViewNode, onAction: (String, Any?) -> Unit) {
    when (node) {
        is PluginViewNode.Column -> Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = node.paddingDp.dp),
            verticalArrangement = Arrangement.spacedBy(node.gapDp.dp),
        ) {
            node.title?.takeIf { it.isNotBlank() }?.let {
                Text(it, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            }
            node.children.forEach { RenderNode(it, onAction) }
        }

        is PluginViewNode.Row -> Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(node.gapDp.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            node.children.forEach { child ->
                Box(modifier = Modifier.weight(1f, fill = false)) { RenderNode(child, onAction) }
            }
        }

        is PluginViewNode.Text -> Text(
            text = node.text,
            fontSize = node.sizeSp.sp,
            fontWeight = if (node.bold) FontWeight.SemiBold else FontWeight.Normal,
            color = toneColor(node.tone),
        )

        is PluginViewNode.Metric -> Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(node.label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(
                text = node.value,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.SemiBold,
                color = toneColor(node.tone),
            )
            node.caption?.takeIf { it.isNotBlank() }?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }

        is PluginViewNode.KeyValue -> Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            node.items.forEach { item ->
                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = item.label,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        text = item.value,
                        style = MaterialTheme.typography.bodyMedium,
                        color = toneColor(item.tone),
                    )
                }
            }
        }

        is PluginViewNode.Progress -> {
            val ratio = if (node.max <= 0f) 0f else (node.value / node.max).coerceIn(0f, 1f)
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                node.label?.takeIf { it.isNotBlank() }?.let {
                    Text(it, style = MaterialTheme.typography.bodyMedium)
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(4.dp)),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(ratio)
                            .height(8.dp)
                            .background(toneColor(node.tone), RoundedCornerShape(4.dp)),
                    )
                }
                Text(
                    text = node.caption?.takeIf { it.isNotBlank() } ?: ((ratio * 100).toInt().toString() + "%"),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        is PluginViewNode.Callout -> Surface(
            color = toneColor(node.tone).copy(alpha = 0.12f),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(
                text = node.text,
                style = MaterialTheme.typography.bodyMedium,
                color = toneColor(node.tone),
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            )
        }

        is PluginViewNode.ListBlock -> Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            node.items.forEach { item ->
                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(item.title, style = MaterialTheme.typography.bodyLarge, color = toneColor(item.tone))
                        item.subtitle?.takeIf { it.isNotBlank() }?.let {
                            Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    item.trailing?.takeIf { it.isNotBlank() }?.let {
                        Text(it, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    item.action?.takeIf { it.isNotBlank() }?.let { action ->
                        TextButton(onClick = { onAction(action, item.title) }) { Text("打开") }
                    }
                }
            }
        }

        is PluginViewNode.Table -> Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(modifier = Modifier.fillMaxWidth()) {
                node.columns.forEach { column ->
                    Text(
                        text = column,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
            node.rows.forEach { row ->
                Row(modifier = Modifier.fillMaxWidth()) {
                    row.forEach { cell ->
                        Text(cell, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                    }
                }
            }
        }

        is PluginViewNode.Steps -> Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = node.spec.title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
            )
            node.spec.summary?.takeIf { it.isNotBlank() }?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            node.spec.steps.forEach { step ->
                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .background(MaterialTheme.colorScheme.primary, RoundedCornerShape(3.dp)),
                    )
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(start = 8.dp),
                    ) {
                        Text(step.title, style = MaterialTheme.typography.bodyMedium)
                        step.detail?.takeIf { it.isNotBlank() }?.let {
                            Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    Text(
                        text = step.state.name,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        is PluginViewNode.Chart -> Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = node.spec.title ?: "图表",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
            )
            val labels = node.spec.labels
            if (labels.isNotEmpty()) {
                Text(
                    text = labels.joinToString(" / "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            node.spec.series.forEach { series ->
                Text(
                    text = series.name + ": " + series.values.joinToString(", "),
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            node.spec.slices.forEach { slice ->
                Text(
                    text = slice.label + ": " + slice.value,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }

        is PluginViewNode.Actions -> Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            node.items.forEach { button ->
                if (button.primary) {
                    Button(onClick = { onAction(button.action, null) }) { Text(button.text) }
                } else {
                    OutlinedButton(onClick = { onAction(button.action, null) }) { Text(button.text) }
                }
            }
        }

        is PluginViewNode.Button -> if (node.primary) {
            Button(onClick = { onAction(node.action, null) }) { Text(node.text) }
        } else {
            OutlinedButton(onClick = { onAction(node.action, null) }) { Text(node.text) }
        }

        is PluginViewNode.Switch -> Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(node.label, style = MaterialTheme.typography.bodyLarge)
                node.detail?.takeIf { it.isNotBlank() }?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Switch(checked = node.checked, onCheckedChange = { onAction(node.action, it) })
        }

        is PluginViewNode.Slider -> Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = (node.label ?: "数值") + "：" + node.value.toString() + node.suffix,
                style = MaterialTheme.typography.bodyMedium,
            )
            Text(
                text = "范围 " + node.min.toString() + " ~ " + node.max.toString() + "，步长 " + node.step.toString(),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = {
                    onAction(node.action, (node.value - node.step).coerceAtLeast(node.min))
                }) { Text("-") }
                OutlinedButton(onClick = {
                    onAction(node.action, (node.value + node.step).coerceAtMost(node.max))
                }) { Text("+") }
            }
        }

        is PluginViewNode.Options -> Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            node.options.forEach { option ->
                val selected = option.value in node.selected
                Surface(
                    color = if (selected) MaterialTheme.colorScheme.secondaryContainer
                    else MaterialTheme.colorScheme.surfaceVariant,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    TextButton(onClick = { onAction(node.action, option.value) }) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            Text(option.label, style = MaterialTheme.typography.bodyMedium)
                            option.description?.takeIf { it.isNotBlank() }?.let {
                                Text(it, style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
            }
        }

        is PluginViewNode.TextInput -> {
            var text by remember(node.action, node.value) { mutableStateOf(node.value) }
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    label = { Text(node.label) },
                    placeholder = { Text(node.placeholder) },
                    modifier = Modifier.fillMaxWidth(),
                )
                Button(onClick = { onAction(node.action, text) }) { Text(node.submitLabel) }
            }
        }

        is PluginViewNode.Image -> Surface(
            color = MaterialTheme.colorScheme.surfaceVariant,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.padding(12.dp)) {
                Text(
                    text = node.caption ?: "图片",
                    style = MaterialTheme.typography.bodyMedium,
                )
                Text(
                    text = node.src,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        PluginViewNode.Divider -> Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(MaterialTheme.colorScheme.outlineVariant),
        )

        is PluginViewNode.Spacer -> Box(modifier = Modifier.height(node.sizeDp.dp))

        is PluginViewNode.Fallback -> Text(
            text = node.message,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun toneColor(tone: PluginTone): Color = when (tone) {
    PluginTone.NORMAL -> MaterialTheme.colorScheme.onSurface
    PluginTone.MUTED -> MaterialTheme.colorScheme.onSurfaceVariant
    PluginTone.GOOD -> MaterialTheme.colorScheme.primary
    PluginTone.WARN -> MaterialTheme.colorScheme.tertiary
    PluginTone.BAD -> MaterialTheme.colorScheme.error
    PluginTone.INFO -> MaterialTheme.colorScheme.secondary
}
