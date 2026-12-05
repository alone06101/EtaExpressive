package io.github.mangi.eta.ui.markdown

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import io.github.mangi.eta.ui.adaptive.EtaDialog
import io.github.mangi.eta.ui.adaptive.EtaTextButton
import io.github.mangi.eta.ui.adaptive.EtaTextField
import org.json.JSONObject

/**
 * 可编辑文档卡：长文不再糊在聊天里，而是一张卡片，弹窗可二次编辑并导出。
 *
 * 数据是 JSON：{"title":"周报","content":"## 本周\n..."} 或纯文本（视为 content）。
 */
@Composable
internal fun ChatDocumentCard(raw: String, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val spec = remember(raw) { DocumentSpec.parse(raw) }
    var editing by remember { mutableStateOf(false) }
    var text by remember(spec) { mutableStateOf(spec.content) }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .clickable { editing = true }
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = Icons.Rounded.Description,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(end = 8.dp),
            )
            Text(
                text = spec.title.ifBlank { "文档" },
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
        Text(
            text = spec.summary(text),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 3,
        )
        Text(
            text = "点开编辑 / 导出",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.primary,
        )
    }

    if (editing) {
        EtaDialog(
            show = true,
            title = spec.title.ifBlank { "文档" },
            summary = "可编辑，导出为 Markdown",
            onDismissRequest = { editing = false },
            actions = {
                EtaTextButton(text = "关闭", onClick = { editing = false })
                EtaTextButton(
                    text = "导出",
                    onClick = {
                        val intent = Intent(Intent.ACTION_SEND).apply {
                            type = "text/markdown"
                            putExtra(Intent.EXTRA_SUBJECT, spec.title.ifBlank { "文档" })
                            putExtra(Intent.EXTRA_TEXT, text)
                        }
                        runCatching {
                            context.startActivity(Intent.createChooser(intent, null))
                        }
                    },
                )
            },
        ) {
            EtaTextField(
                value = text,
                onValueChange = { text = it },
                label = "内容（Markdown）",
                singleLine = false,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 200.dp)
                    .verticalScroll(rememberScrollState()),
            )
        }
    }
}

internal data class DocumentSpec(val title: String, val content: String) {
    fun summary(text: String): String = text.lineSequence()
        .map { it.trim() }
        .filter { it.isNotEmpty() && !it.startsWith("#") }
        .take(3)
        .joinToString(" ")

    companion object {
        fun parse(raw: String): DocumentSpec = runCatching {
            val json = JSONObject(raw.trim())
            DocumentSpec(
                title = json.optString("title"),
                content = json.optString("content"),
            )
        }.getOrElse { DocumentSpec(title = "", content = raw.trim()) }
    }
}
