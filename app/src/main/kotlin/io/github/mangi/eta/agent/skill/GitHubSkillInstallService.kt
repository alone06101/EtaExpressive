package io.github.mangi.eta.agent.skill

/**
 * 社区 Skill 库的安装编排：检查（curated 或任意仓库）→ 下载该 commit 的仓库归档 →
 * 交给 [SkillPackageInstaller.installRepositoryZip] 按所选路径安装。
 *
 * 关键约束：安装用的仓库 ref 必须钉死在检查时解析出的 [GitHubSkillInspection.ref]，
 * 否则检查到的候选路径和实际下载的归档可能不是同一版本。
 */
internal object GitHubSkillInstallService {
    /** 检查结果 → 安装时使用的仓库坐标（ref 钉死）。 */
    fun pinnedRepository(inspection: GitHubSkillInspection): GitHubSkillRepository =
        GitHubSkillRepositoryParser.resolve(
            repository = inspection.repository,
            explicitRef = inspection.ref,
            explicitPath = null,
        )

    fun install(
        source: PublicGitHubSkillSource,
        installer: SkillPackageInstaller,
        inspection: GitHubSkillInspection,
        selectedPaths: List<String>,
        replaceUserSkills: Boolean = false,
        expectedReplacementIds: Set<String> = emptySet(),
    ): SkillInstallResult {
        require(selectedPaths.isNotEmpty()) { "至少选择一个 Skill 路径" }
        val repository = pinnedRepository(inspection)
        val archive = source.downloadArchive(repository)
        try {
            return installer.installRepositoryZip(
                openStream = { archive.file.inputStream() },
                selectedPaths = selectedPaths,
                replaceUserSkills = replaceUserSkills,
                expectedReplacementIds = expectedReplacementIds,
            )
        } finally {
            archive.close()
            archive.file.delete()
        }
    }
}
