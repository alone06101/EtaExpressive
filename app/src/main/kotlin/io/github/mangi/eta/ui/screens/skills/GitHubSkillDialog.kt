package io.github.mangi.eta.ui.screens.skills

import androidx.compose.foundation.layout.Column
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import io.github.mangi.eta.agent.model.AgentHttpClient
import io.github.mangi.eta.agent.skill.GitHubSkillCandidate
import io.github.mangi.eta.agent.skill.GitHubSkillInstallService
import io.github.mangi.eta.agent.skill.GitHubSkillInspection
import io.github.mangi.eta.agent.skill.PublicGitHubSkillSource
import io.github.mangi.eta.agent.skill.SkillInstallResult
import io.github.mangi.eta.agent.skill.SkillPackageInstaller
import io.github.mangi.eta.agent.skill.SkillRuntime
import io.github.mangi.eta.ui.adaptive.EtaDimens
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 社区 Skill 库弹窗：列 curated 仓库（openai/skills）的候选，单条安装。
 *
 * 网络与安装都在 IO 线程；归档下载 → 校验 → 按路径安装全走
 * [GitHubSkillInstallService.install]，失败原因写在状态行。
 */
@Composable
internal fun GitHubSkillDialog(
    onDismiss: () -> Unit,
    onInstalled: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var inspection by remember { mutableStateOf<GitHubSkillInspection?>(null) }
    var status by remember { mutableStateOf<String?>("加载中…") }
    var busy by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        val result = withContext(Dispatchers.IO) {
            runCatching {
                PublicGitHubSkillSource(context.cacheDir, AgentHttpClient.client).use { source ->
                    source.listCurated()
                }
            }
        }
        result.onSuccess { loaded ->
            inspection = loaded
            status = if (loaded.candidates.isEmpty()) "curated 仓库里没有 Skill" else "共 ${loaded.candidates.size} 个可安装 Skill"
        }.onFailure { error ->
            status = "加载失败：${error.message ?: "未知错误"}"
        }
    }

    fun install(candidate: GitHubSkillCandidate) {
        val current = inspection ?: return
        busy = true
        status = "安装 ${candidate.name}…"
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    PublicGitHubSkillSource(context.cacheDir, AgentHttpClient.client).use { source ->
                        val installer = SkillPackageInstaller(
                            skillsRoot = SkillRuntime.skillsRoot(context),
                            indexService = SkillRuntime.createIndexService(context),
                        )
                        GitHubSkillInstallService.install(
                            source = source,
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
                    status = "已安装：${candidate.name}"
                    onInstalled()
                }
                outcome is SkillInstallResult.Conflict -> status = "与本地 Skill 冲突：${candidate.name}"
                else -> status = "安装未完成：${candidate.name}"
            }
            busy = false
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { M3Text(text = "从 GitHub 安装 Skill") },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState()).padding(vertical = EtaDimens.SpaceSm)) {
                status?.let { line ->
                    Text(
                        text = line,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                inspection?.candidates.orEmpty().forEach { candidate ->
                    TextButton(
                        onClick = { install(candidate) },
                        enabled = !busy,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column {
                            M3Text(text = candidate.name, style = MaterialTheme.typography.bodyLarge)
                            M3Text(
                                text = candidate.path,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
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
