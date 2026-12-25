package io.github.mangi.eta.agent.skill

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class BuiltinSkillArchiveTest {
    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun sha256MatchesKnownVector() {
        assertEquals(
            "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad",
            BuiltinSkillArchive.sha256Hex("abc".toByteArray()),
        )
    }

    @Test
    fun extractVerifiedWritesEntriesWhenDigestMatches() {
        val archive = zipOf("SKILL.md" to "# skill", "references/guide.md" to "guide")
        val digest = BuiltinSkillArchive.sha256Hex(archive)
        val target = File(tempFolder.root, "out")

        BuiltinSkillArchive.extractVerified(archive, digest, target)

        assertEquals("# skill", File(target, "SKILL.md").readText())
        assertEquals("guide", File(target, "references/guide.md").readText())
    }

    @Test
    fun extractVerifiedRejectsDigestMismatch() {
        val archive = zipOf("SKILL.md" to "# skill")
        val target = File(tempFolder.root, "out")
        try {
            BuiltinSkillArchive.extractVerified(archive, "0".repeat(64), target)
            fail("摘要不符应当抛错")
        } catch (error: IllegalStateException) {
            assertTrue(error.message.orEmpty().contains("SHA-256"))
        }
        assertTrue(target.listFiles().orEmpty().isEmpty())
    }

    @Test
    fun extractVerifiedRejectsPathTraversal() {
        val archive = zipOf("../escape.txt" to "boom")
        val digest = BuiltinSkillArchive.sha256Hex(archive)
        val target = File(tempFolder.root, "out")
        try {
            BuiltinSkillArchive.extractVerified(archive, digest, target)
            fail("越界路径应当抛错")
        } catch (error: IllegalStateException) {
            assertTrue(error.message.orEmpty().contains("越界"))
        }
        assertTrue(File(tempFolder.root, "escape.txt").exists().not())
    }

    @Test
    fun shippedArchivesCoverManifestSkillsWithSkillFileInside() {
        val workingDirectory = File(requireNotNull(System.getProperty("user.dir")))
        val assetsRoot = listOf(
            File(workingDirectory, "app/src/main/assets"),
            File(workingDirectory, "src/main/assets"),
        ).first { it.isDirectory }
        val manifest = org.json.JSONObject(File(assetsRoot, "builtin_skills/manifest.json").readText())
        val manifestSkills = manifest.getJSONArray("skills")
        val manifestIds = (0 until manifestSkills.length())
            .map { manifestSkills.getJSONObject(it).getString("id") }
            .toSet()
        val archives = org.json.JSONObject(File(assetsRoot, "builtin_skill_archives/index.json").readText())
            .getJSONArray("archives")
        val entries = (0 until archives.length()).map { archives.getJSONObject(it) }
        assertTrue(entries.isNotEmpty())

        entries.forEach { entry ->
            val id = entry.getString("id")
            assertTrue("归档 $id 不在 manifest 里", manifestIds.contains(id))
            val target = tempFolder.newFolder("archive-" + id)
            BuiltinSkillArchive.extractVerified(
                File(assetsRoot, entry.getString("archiveAssetPath")).readBytes(),
                entry.getString("archiveSha256"),
                target,
            )
            assertTrue("归档 $id 缺 SKILL.md", File(target, "SKILL.md").isFile)
            assertTrue("assetPath 目录仍然存在：$id", File(assetsRoot, "builtin_skills/$id").exists().not())
        }
    }

    private fun zipOf(vararg entries: Pair<String, String>): ByteArray {
        val buffer = ByteArrayOutputStream()
        ZipOutputStream(buffer).use { zip ->
            entries.forEach { (name, content) ->
                zip.putNextEntry(ZipEntry(name))
                zip.write(content.toByteArray())
                zip.closeEntry()
            }
        }
        return buffer.toByteArray()
    }
}
