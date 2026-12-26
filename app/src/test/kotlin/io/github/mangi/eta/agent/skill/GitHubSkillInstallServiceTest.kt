package io.github.mangi.eta.agent.skill

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GitHubSkillInstallServiceTest {
    private val inspection = GitHubSkillInspection(
        repository = "openai/skills",
        ref = "0123456789abcdef0123456789abcdef01234567",
        commitSha = "0123456789abcdef0123456789abcdef01234567",
        prefix = null,
        candidates = listOf(GitHubSkillCandidate(name = "demo", path = "skills/demo")),
    )

    @Test
    fun pinnedRepositoryKeepsOwnerSlugAndPinsRef() {
        val repository = GitHubSkillInstallService.pinnedRepository(inspection)
        assertEquals("openai", repository.owner)
        assertEquals("skills", repository.repository)
        assertEquals("openai/skills", repository.slug)
        assertEquals(inspection.ref, repository.ref)
        assertEquals(null, repository.path)
    }

    @Test
    fun pinnedRepositoryAcceptsFullUrlInspectionSlug() {
        val fromUrl = inspection.copy(repository = "https://github.com/openai/skills")
        val repository = GitHubSkillInstallService.pinnedRepository(fromUrl)
        assertEquals("openai/skills", repository.slug)
        assertEquals(inspection.ref, repository.ref)
    }

    @Test
    fun pinnedRepositoryRejectsEmptySlug() {
        val broken = inspection.copy(repository = "not-a-repo")
        val result = runCatching { GitHubSkillInstallService.pinnedRepository(broken) }
        assertTrue(result.isFailure)
    }
}
