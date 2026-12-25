package io.github.mangi.eta.ui.screens.character

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text as M3Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import io.github.mangi.eta.R
import io.github.mangi.eta.agent.character.LoreBookEntry
import io.github.mangi.eta.ui.adaptive.EtaDimens

/** 一个条目的编辑草稿：关键词保持逗号分隔文本，保存时再切分。 */
private data class LoreEntryDraft(
    val keys: String,
    val secondaryKeys: String,
    val content: String,
    val constant: Boolean,
    val caseSensitive: Boolean,
    val order: String,
) {
    fun toEntry(): LoreBookEntry = LoreBookEntry(
        keys = splitKeys(keys),
        secondaryKeys = splitKeys(secondaryKeys),
        content = content.trim(),
        constant = constant,
        caseSensitive = caseSensitive,
        insertionOrder = order.trim().toIntOrNull() ?: 0,
    )

    companion object {
        fun from(entry: LoreBookEntry) = LoreEntryDraft(
            keys = entry.keys.joinToString(", "),
            secondaryKeys = entry.secondaryKeys.joinToString(", "),
            content = entry.content,
            constant = entry.constant,
            caseSensitive = entry.caseSensitive,
            order = entry.insertionOrder.toString(),
        )

        private fun splitKeys(raw: String): List<String> =
            raw.split(',', '，').map { it.trim() }.filter { it.isNotEmpty() }
    }
}

/** 角色卡世界书条目编辑：增删条目、主次关键词、常驻与大小写、插入顺序。 */
@Composable
internal fun LorebookEditDialog(
    initial: List<LoreBookEntry>,
    onDismiss: () -> Unit,
    onSave: (List<LoreBookEntry>) -> Unit,
) {
    var drafts by remember(initial) { mutableStateOf(initial.map(LoreEntryDraft::from)) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { M3Text(stringResource(R.string.character_lorebook_title)) },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth().heightIn(max = EtaDimens.SpaceLg * 22).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(EtaDimens.SpaceSm),
            ) {
                if (drafts.isEmpty()) {
                    M3Text(
                        text = stringResource(R.string.character_lorebook_empty),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                drafts.forEachIndexed { index, draft ->
                    Column(verticalArrangement = Arrangement.spacedBy(EtaDimens.SpaceXs)) {
                        OutlinedTextField(
                            value = draft.keys,
                            onValueChange = { value -> drafts = drafts.toMutableList().also { it[index] = draft.copy(keys = value) } },
                            label = { M3Text(stringResource(R.string.character_lorebook_keys)) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        OutlinedTextField(
                            value = draft.secondaryKeys,
                            onValueChange = { value -> drafts = drafts.toMutableList().also { it[index] = draft.copy(secondaryKeys = value) } },
                            label = { M3Text(stringResource(R.string.character_lorebook_secondary)) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        OutlinedTextField(
                            value = draft.content,
                            onValueChange = { value -> drafts = drafts.toMutableList().also { it[index] = draft.copy(content = value) } },
                            label = { M3Text(stringResource(R.string.character_lorebook_content)) },
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(
                                checked = draft.constant,
                                onCheckedChange = { value -> drafts = drafts.toMutableList().also { it[index] = draft.copy(constant = value) } },
                            )
                            M3Text(stringResource(R.string.character_lorebook_constant), style = MaterialTheme.typography.bodySmall)
                            Checkbox(
                                checked = draft.caseSensitive,
                                onCheckedChange = { value -> drafts = drafts.toMutableList().also { it[index] = draft.copy(caseSensitive = value) } },
                            )
                            M3Text(stringResource(R.string.character_lorebook_case_sensitive), style = MaterialTheme.typography.bodySmall)
                            TextButton(onClick = { drafts = drafts.toMutableList().also { it.removeAt(index) } }) {
                                M3Text(stringResource(R.string.character_lorebook_delete))
                            }
                        }
                        OutlinedTextField(
                            value = draft.order,
                            onValueChange = { value -> drafts = drafts.toMutableList().also { it[index] = draft.copy(order = value.filter(Char::isDigit)) } },
                            label = { M3Text(stringResource(R.string.character_lorebook_order)) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
                TextButton(onClick = { drafts = drafts + LoreEntryDraft("", "", "", false, false, "0") }) {
                    M3Text(stringResource(R.string.character_lorebook_add))
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(drafts.map(LoreEntryDraft::toEntry).filter { it.content.isNotBlank() }) }) {
                M3Text(stringResource(R.string.character_lorebook_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { M3Text(stringResource(R.string.character_lorebook_cancel)) }
        },
    )
}
