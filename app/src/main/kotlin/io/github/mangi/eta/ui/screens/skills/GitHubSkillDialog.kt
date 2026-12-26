package io.github.mangi.eta.ui.screens.skills

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.Text as M3Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import io.github.mangi.eta.agent.model.AgentHttpClient
import io.github.mangi.eta.agent.skill.GitHubSkillCandidate
import io.github.mangi.eta.agent.skill.GitHubSkillInstallService
import io.github.mangi.eta.agent.skill.GitHubSkillInspection
import io.github.mangi.eta.agent.skill.PublicGitHubSkillSource
import io.github.mangi.eta.agent.skill.SkillInstallResult
import io.github.mangi.eta.agent.skill.SkillPackageInstaller
import io.github.mangi.eta.agent.skill.SkillRuntime
import io.github.mangi.eta.ui.adaptive.EtaDimens
import io.github.mangi.eta.ui.adaptive.EtaLoadingSlot
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 社区 Skill 库弹窗：拉 curated 仓库（`openai/skills`）候选并单条安装。
 *
 * 加载与安装中都有 [EtaLoadingSlot] 转圈；已安装的候选直接标「已安装」并禁用点击。
 * 候选来自 git tree（只有 name/path）；每行入组合后懒拉一次该路径的 SKILL.md，
 * 只取 frontmatter 的 description 显示在 path 下方，在加载失败时不阻断安装。
 */
@Composable
internal fun GitHubSkillDialog(
    installedSkillIds: Set<String>,
    onDismiss: () -> Unit,
    onInstalled: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var inspection by remember { mutableStateOf<GitHubSkillInspection?>(null) }
    var status by remember { mutableStateOf<String?>(null) }
    var loading by remember { mutableStateOf(true) }
    var busyPath by remember { mutableStateOf<String?>(null) }
    var justInstalled by remember { mutableStateOf(emptySet<String>()) }
    var descriptions by remember { mutableStateOf(emptyMap<String, String>()) }
    val source = remember { PublicGitHubSkillSource(context.cacheDir, AgentHttpClient.client) }
    DisposableEffect(Unit) { onDispose { source.close() } }

    LaunchedEffect(Unit) {
        val result = withContext(Dispatchers.IO) {
            runCatching { source.listCurated() }
        }
        loading = false
        result.onSuccess { loaded ->
            inspection = loaded
            status = if (loaded.candidates.isEmpty()) "curated 仓库里没有 Skill" else null
        }.onFailure { error ->
            status = "加载失败：${error.message ?: "未知错误"}"
        }
    }

    fun install(candidate: GitHubSkillCandidate) {
        val current = inspection ?: return
        busyPath = candidate.path
        status = null
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    PublicGitHubSkillSource(context.cacheDir, AgentHttpClient.client).use { installSource ->
                        val installer = SkillPackageInstaller(
                            skillsRoot = SkillRuntime.skillsRoot(context),
                            indexService = SkillRuntime.createIndexService(context),
                        )
                        GitHubSkillInstallService.install(
                            source = installSource,
                            installer = installer,
                            inspection = current,
                            selectedPaths = listOf(candidate.path),
                        )
                    }
                }
            }
            val outcome = result.getOrNull()
            when {
                result.isFailure -> status = "安装失败：${result.exceptionOrNull()?.message ?: "未知错误"}"
                outcome is SkillInstallResult.Success -> {
                    justInstalled = justInstalled + candidate.name
                    status = "已安装：${candidate.name}"
                    onInstalled()
                }
                outcome is SkillInstallResult.Conflict -> status = "与本地 Skill 冲突：${candidate.name}"
                else -> status = "安装未完成：${candidate.name}"
            }
            busyPath = null
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { M3Text(text = "从 GitHub 安装 Skill") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(vertical = EtaDimens.SpaceSm),
            ) {
                inspection?.let { info ->
                    Text(
                        text = "${info.repository} · ${info.commitSha.take(7)} · 共 ${info.candidates.size} 个候选",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (loading || busyPath != null) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = EtaDimens.SpaceSm),
                        horizontalArrangement = Arrangement.Center,
                    ) {
                        EtaLoadingSlot(progress = null, size = EtaDimens.DenseIconSize)
                    }
                }
                status?.let { line ->
                    Text(
                        text = line,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                inspection?.candidates.orEmpty().forEach { candidate ->
                    val installed = candidate.name in justInstalled || candidate.name in installedSkillIds
                    val installing = busyPath == candidate.path
                    val info = inspection
                    if (info != null && candidate.path !in descriptions) {
                        LaunchedEffect(candidate.path) {
                            val loaded = withContext(Dispatchers.IO) {
                                runCatching { source.candidateDescription(info, candidate) }.getOrNull()
                            }
                            if (!loaded.isNullOrBlank()) {
                                descriptions = descriptions + (candidate.path to loaded)
                            }
                        }
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(enabled = busyPath == null && !installed) { install(candidate) }
                            .padding(vertical = EtaDimens.SpaceSm),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            M3Text(
                                text = candidate.name,
                                style = MaterialTheme.typography.bodyLarge,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            M3Text(
                                text = candidate.path,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            descriptions[candidate.path]?.let { line ->
                                M3Text(
                                    text = line,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        when {
                            installing -> EtaLoadingSlot(progress = null, size = EtaDimens.DenseIconSize)
                            installed -> M3Text(
                                text = "已安装",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 1,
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
