package io.github.mangi.eta.ui.screens.assistants

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.Text as M3Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import io.github.mangi.eta.agent.community.CommunityPromptEntry
import io.github.mangi.eta.agent.community.CommunityPromptSource
import io.github.mangi.eta.agent.community.CommunityPromptSubmissionBuilder
import io.github.mangi.eta.agent.community.CommunityPromptStore
import io.github.mangi.eta.ui.adaptive.EtaDimens
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient

/**
 * 社区提示词库弹窗：拉索引 → 列条目 → 一键安装/移除。
 *
 * 网络与磁盘都在 IO 线程，失败只把错误文案显示在列表位置（HTTP 状态码/超限字节数由
 * [CommunityPromptSource] 给出），不弹二次提示。
 */
@Composable
internal fun CommunityPromptDialog(
    onDismiss: () -> Unit,
    onInstalled: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val source = remember { CommunityPromptSource(OkHttpClient()) }
    var entries by remember { mutableStateOf<List<CommunityPromptEntry>?>(null) }
    var installedIds by remember { mutableStateOf(emptySet<String>()) }
    var status by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }

    fun refreshInstalled() {
        installedIds = CommunityPromptStore.installed(context).map { it.id }.toSet()
    }

    LaunchedEffect(Unit) {
        refreshInstalled()
        status = "加载中…"
        val result = withContext(Dispatchers.IO) { runCatching { source.fetchIndex() } }
        result.onSuccess { list ->
            entries = list
            status = if (list.isEmpty()) "社区索引暂时为空" else null
        }.onFailure { error ->
            entries = emptyList()
            status = "加载失败：${error.message ?: "未知错误"}"
        }
    }

    fun install(entry: CommunityPromptEntry) {
        busy = true
        status = "安装 ${entry.name}…"
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val raw = source.fetchPreset(entry)
                    CommunityPromptStore.install(context, entry.id, raw)
                }
            }
            result.onSuccess {
                refreshInstalled()
                onInstalled()
                status = "已安装：${entry.name}"
            }.onFailure { error ->
                status = "安装失败：${error.message ?: "未知错误"}"
            }
            busy = false
        }
    }

    fun submit(entry: CommunityPromptEntry, newFile: Boolean = false) {
        val file = java.io.File(CommunityPromptStore.directory(context), entry.id + ".json")
        val raw = runCatching { file.readText() }.getOrNull()
        if (raw == null) {
            status = "投稿失败：找不到本地预设文件"
            return
        }
        val submission = runCatching {
            CommunityPromptSubmissionBuilder.prepare(entry.id, raw, author = entry.author)
        }.getOrElse { error ->
            status = "投稿失败：${error.message ?: "未知错误"}"
            return
        }
        val target = if (newFile) submission.newFileUrl else submission.issueUrl
        val opened = runCatching {
            context.startActivity(
                Intent(Intent.ACTION_VIEW, Uri.parse(target))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        }
        val success = if (newFile) {
            "已生成新建文件链接，去浏览器里提交 PR"
        } else {
            "已生成投稿 issue 链接，去浏览器里提交"
        }
        status = if (opened.isSuccess) success else "无法打开浏览器：${opened.exceptionOrNull()?.message ?: "未知错误"}"
    }

    fun remove(entry: CommunityPromptEntry) {
        busy = true
        CommunityPromptStore.remove(context, entry.id)
        refreshInstalled()
        onInstalled()
        status = "已移除：${entry.name}"
        busy = false
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { M3Text(text = "社区提示词库") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(EtaDimens.SpaceSm),
            ) {
                status?.let { line ->
                    Text(
                        text = line,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                entries.orEmpty().forEach { entry ->
                    val installed = installedIds.contains(entry.id)
                    TextButton(
                        onClick = { if (installed) remove(entry) else install(entry) },
                        enabled = !busy,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column {
                            M3Text(
                                text = entry.name + if (installed) "（已安装，点击移除）" else "",
                                style = MaterialTheme.typography.bodyLarge,
                            )
                            val subtitle = listOf(entry.description, entry.author.takeIf { it.isNotBlank() }?.let { "作者：$it" })
                                .filterNotNull()
                                .filter { it.isNotBlank() }
                                .joinToString(" · ")
                            if (subtitle.isNotBlank()) {
                                M3Text(
                                    text = subtitle,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                    if (installed) {
                        TextButton(
                            onClick = { submit(entry) },
                            enabled = !busy,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            M3Text(text = "投稿到社区（生成 issue）", style = MaterialTheme.typography.bodySmall)
                        }
                        TextButton(
                            onClick = { submit(entry, newFile = true) },
                            enabled = !busy,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            M3Text(
                                text = "在 GitHub 新建预设文件（预填 JSON）",
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { M3Text(text = "关闭") }
        },
    )
}
