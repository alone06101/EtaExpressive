package io.github.mangi.eta.ui.markdown

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import io.github.mangi.eta.ui.adaptive.EtaTextButton
import io.github.mangi.eta.ui.adaptive.EtaTextField
import org.json.JSONArray
import org.json.JSONObject

/**
 * 表单提交桥：聊天界面挂上 onSubmit，卡片提交时直接把结果当作用户消息发回。
 *
 * 用进程内单例而不是 CompositionLocal：markdown 渲染树太深，
 * 逐层 provide 会牵连大量既有组件签名。
 */
internal object FormSubmitBridge {
    var submit: ((String) -> Unit)? = null
}

/**
 * 交互式表单：模型在对话里直接甩一张可勾选/填写的卡片，提交后回传给模型。
 *
 * 数据是 JSON：
 * {"title":"发布检查","fields":[
 *   {"id":"env","label":"环境","type":"select","options":["测试","生产"]},
 *   {"id":"note","label":"备注","type":"text"},
 *   {"id":"agree","label":"已确认风险","type":"checkbox","required":true}
 * ]}
 */
@Composable
internal fun ChatFormCard(raw: String, modifier: Modifier = Modifier) {
    val spec = remember(raw) { FormSpec.parse(raw) }
    if (spec == null) {
        Text(
            text = "表单数据无法解析（需要 fields 数组）",
            modifier = modifier.padding(8.dp),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        return
    }
    val submit = FormSubmitBridge.submit
    val values = remember(spec) { mutableStateMapOf<String, String>() }
    var submitted by remember(spec) { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(
            text = spec.title.ifBlank { "填写表单" },
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface,
        )
        spec.fields.forEach { field ->
            when (field.type) {
                FormFieldType.CHECKBOX -> Row {
                    Checkbox(
                        checked = values[field.id] == "true",
                        onCheckedChange = { checked ->
                            values[field.id] = if (checked) "true" else "false"
                        },
                    )
                    Text(
                        text = field.label,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(top = 12.dp),
                    )
                }
                FormFieldType.SELECT -> Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = field.label,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        field.options.forEach { option ->
                            FilterChip(
                                selected = values[field.id] == option,
                                onClick = { values[field.id] = option },
                                label = { Text(option) },
                            )
                        }
                    }
                }
                FormFieldType.TEXT -> EtaTextField(
                    value = values[field.id].orEmpty(),
                    onValueChange = { values[field.id] = it },
                    label = field.label,
                )
            }
        }
        val missingRequired = spec.fields.any { field ->
            field.required && values[field.id].isNullOrBlank()
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            EtaTextButton(
                text = if (submitted) "已提交" else (spec.submitLabel.ifBlank { "提交" }),
                enabled = !submitted && (submit != null) && !missingRequired,
                onClick = {
                    submitted = true
                    submit?.invoke(spec.render(values))
                },
            )
            if (!submitted && missingRequired) {
                Text(
                    text = "还有必填项没填",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }
            if (submit == null) {
                Text(
                    text = "当前上下文不支持回传，可手动复制填写结果",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

internal enum class FormFieldType { TEXT, CHECKBOX, SELECT }

internal data class FormField(
    val id: String,
    val label: String,
    val type: FormFieldType,
    val options: List<String>,
    val required: Boolean,
)

internal data class FormSpec(
    val title: String,
    val submitLabel: String,
    val fields: List<FormField>,
) {
    fun render(values: Map<String, String>): String {
        val builder = StringBuilder()
        builder.append("表单「").append(title.ifBlank { "填写表单" }).append("」已填写：\n")
        fields.forEach { field ->
            val value = values[field.id].orEmpty()
            val shown = when (field.type) {
                FormFieldType.CHECKBOX -> if (value == "true") "是" else "否"
                else -> value.ifBlank { "（未填）" }
            }
            builder.append("- ").append(field.label).append("：").append(shown).append('\n')
        }
        return builder.toString().trimEnd()
    }

    companion object {
        fun parse(raw: String): FormSpec? = runCatching {
            val json = JSONObject(raw.trim())
            val array = json.optJSONArray("fields") ?: JSONArray()
            val fields = ArrayList<FormField>()
            for (i in 0 until array.length()) {
                val node = array.optJSONObject(i) ?: continue
                val id = node.optString("id").ifBlank { "f" + i }
                val type = when (node.optString("type").lowercase()) {
                    "checkbox", "check", "bool", "boolean" -> FormFieldType.CHECKBOX
                    "select", "choice", "radio", "option" -> FormFieldType.SELECT
                    else -> FormFieldType.TEXT
                }
                val options = ArrayList<String>()
                node.optJSONArray("options")?.let { list ->
                    for (j in 0 until list.length()) options += list.optString(j)
                }
                fields += FormField(
                    id = id,
                    label = node.optString("label").ifBlank { id },
                    type = type,
                    options = options,
                    required = node.optBoolean("required", false),
                )
            }
            if (fields.isEmpty()) null else {
                FormSpec(
                    title = json.optString("title"),
                    submitLabel = json.optString("submitLabel"),
                    fields = fields,
                )
            }
        }.getOrNull()
    }
}
