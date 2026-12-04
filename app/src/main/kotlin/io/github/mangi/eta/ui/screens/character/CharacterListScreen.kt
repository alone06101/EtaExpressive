package io.github.mangi.eta.ui.screens.character

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.mangi.eta.R
import io.github.mangi.eta.agent.character.CharacterCard
import io.github.mangi.eta.agent.character.CharacterCardStore
import io.github.mangi.eta.config.Prefs
import java.io.File
import io.github.mangi.eta.ui.adaptive.EtaDimens

/**
 * 角色卡列表：导入（PNG/JSON）、选用、删除。
 *
 * 选用后发送消息时，角色设定会拼在提问最前面（见 CharacterCardInjector）。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun CharacterListScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var cards by remember { mutableStateOf<List<CharacterCard>>(emptyList()) }
    var activeId by remember { mutableStateOf(Prefs.getString(Prefs.Keys.ACTIVE_CHARACTER_CARD)) }
    var notice by remember { mutableStateOf<String?>(null) }

    fun reload() {
        cards = CharacterCardStore.list(context)
    }

    LaunchedEffect(Unit) { reload() }

    val picker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val temp = File(context.cacheDir, "character-import")
        val result = runCatching {
            context.contentResolver.openInputStream(uri)?.use { input ->
                temp.outputStream().use { output -> input.copyTo(output) }
            } ?: error("无法读取所选文件")
            CharacterCardStore.importFrom(context, temp).getOrThrow()
        }
        notice = result.fold(
            onSuccess = { card -> context.getString(R.string.character_imported, card.name) },
            onFailure = { failure ->
                // 带上具体原因：没找到 chara 块 / JSON 不合法 / 读取失败，别只丢一句「导入失败」。
                context.getString(R.string.character_import_failed) + "：" +
                    (failure.message ?: failure.javaClass.simpleName)
            },
        )
        reload()
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.character_list_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = stringResource(R.string.action_back),
                        )
                    }
                },
                actions = {
                    IconButton(onClick = { picker.launch(arrayOf("*/*")) }) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = stringResource(R.string.character_action_import),
                        )
                    }
                },
            )
        },
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding)) {
            notice?.let { text ->
                Text(
                    text = text,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(horizontal = EtaDimens.SpaceLg, vertical = EtaDimens.SpaceSm),
                )
            }
            if (cards.isEmpty()) {
                Text(
                    text = stringResource(R.string.character_empty_hint),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(EtaDimens.SpaceLg),
                )
            } else {
                LazyColumn(
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(EtaDimens.SpaceLg),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    items(cards, key = { it.id }) { card ->
                        Card(modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        activeId = if (activeId == card.id) "" else card.id
                                        Prefs.putString(Prefs.Keys.ACTIVE_CHARACTER_CARD, activeId)
                                        notice = if (activeId.isBlank()) {
                                            context.getString(R.string.character_deactivated)
                                        } else {
                                            context.getString(R.string.character_active_now, card.name)
                                        }
                                    }
                                    .padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = card.name,
                                        style = MaterialTheme.typography.titleMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    val summary = card.description.ifBlank { card.personality }
                                    if (summary.isNotBlank()) {
                                        Text(
                                            text = summary,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                                if (card.id == activeId) {
                                    Icon(
                                        imageVector = Icons.Rounded.Check,
                                        contentDescription = "当前角色",
                                        tint = MaterialTheme.colorScheme.primary,
                                    )
                                }
                                IconButton(onClick = {
                                    val dir = File(
                                        context.getExternalFilesDir(null) ?: context.filesDir,
                                        "character_cards",
                                    ).apply { mkdirs() }
                                    val safeName = card.name.replace(Regex("[^A-Za-z0-9\u4e00-\u9fa5_-]"), "_")
                                    val target = File(dir, safeName.ifBlank { card.id } + ".json")
                                    val ok = runCatching {
                                        target.writeText(
                                            io.github.mangi.eta.agent.character.CharacterCardCodec.encode(card),
                                        )
                                    }.isSuccess
                                    notice = if (ok) {
                                        context.getString(R.string.character_exported, target.absolutePath)
                                    } else {
                                        context.getString(R.string.character_export_failed)
                                    }
                                }) {
                                    Icon(
                                        imageVector = Icons.Rounded.FileDownload,
                                        contentDescription = stringResource(R.string.character_export_action),
                                    )
                                }
                                IconButton(onClick = {
                                    CharacterCardStore.delete(context, card.id)
                                    if (activeId == card.id) {
                                        activeId = ""
                                        Prefs.putString(Prefs.Keys.ACTIVE_CHARACTER_CARD, "")
                                    }
                                    reload()
                                }) {
                                    Icon(
                                        imageVector = Icons.Rounded.Delete,
                                        contentDescription = stringResource(R.string.character_action_delete),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
