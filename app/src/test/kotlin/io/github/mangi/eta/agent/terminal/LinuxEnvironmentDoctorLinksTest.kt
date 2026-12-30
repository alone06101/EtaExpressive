package io.github.mangi.eta.agent.terminal

import java.io.File
import java.nio.file.Files
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LinuxEnvironmentDoctorLinksTest {
    @Test
    fun `reports broken symlinks and ignores resolvable ones`() {
        val root = Files.createTempDirectory("eta-doctor-links-").toFile()
        try {
            val pythonTarget = File(root, "opt/eta/python/cpython-3.14/bin/python3.14").apply {
                parentFile.mkdirs()
                writeText("x")
            }
            val jadxTarget = File(root, "opt/eta/apk-analysis/current/jadx/bin/jadx").apply {
                parentFile.mkdirs()
                writeText("x")
            }
            val binDir = File(root, "usr/local/bin").apply { mkdirs() }
            Files.createSymbolicLink(File(binDir, "python3").toPath(), File("/opt/eta/python/cpython-3.14/bin/python3.14").toPath())
            assertTrue(pythonTarget.exists())
            Files.createSymbolicLink(
                File(binDir, "jadx").toPath(),
                File("../../../opt/eta/apk-analysis/current/jadx/bin/jadx").toPath(),
            )
            Files.createSymbolicLink(File(binDir, "node").toPath(), "/opt/eta/node/26.8.1/bin/node".let { File(it).toPath() })
            Files.createSymbolicLink(File(binDir, "java").toPath(), File("/opt/eta/apk-analysis/current/bin/java").toPath())
            File(binDir, "eta-apt").writeText("#!/bin/sh\n")

            val broken = LinuxEnvironmentDoctor.brokenToolLinks(root)
            assertEquals(listOf("java", "node"), broken)
            assertTrue(File(root, "opt/eta/apk-analysis/current/jadx/bin/jadx").exists())
            assertTrue(jadxTarget.exists())
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun `missing usr local bin yields no entries`() {
        val root = Files.createTempDirectory("eta-doctor-empty-").toFile()
        try {
            assertTrue(LinuxEnvironmentDoctor.brokenToolLinks(root).isEmpty())
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun `root link scan output is parsed and chroot state wins`() {
        val output = listOf(
            "bash: warning: something",
            "ETA-STATE|python3|BROKEN|host",
            "ETA-STATE|python3|OK|chroot",
            "ETA-STATE|java|OK|chroot",
            "ETA-STATE|jadx|BROKEN|chroot",
            "ETA-LINK|python3|/opt/eta/python/cpython-3.14-linux-aarch64-gnu/bin/python3.14",
            "ETA-LINK|jadx|../../../opt/eta/apk-analysis/current/jadx/bin/jadx",
            "ETA-SMOKE|OK",
            "ETA-WRITE|BROKEN",
        ).joinToString("\n")
        val links = LinuxEnvironmentDoctor.parseRootToolLinks(output)
        assertNotNull(links)
        assertEquals(listOf("jadx"), links!!.broken)
        assertEquals(
            "/opt/eta/python/cpython-3.14-linux-aarch64-gnu/bin/python3.14",
            links.targets["python3"],
        )
        assertTrue(links!!.smokeOk == true)
        assertTrue(links!!.writable == false)
        assertNull(LinuxEnvironmentDoctor.parseRootToolLinks("noise only"))
        val smokeOnly = LinuxEnvironmentDoctor.parseRootToolLinks("ETA-SMOKE|OK")
        assertNotNull(smokeOnly)
        assertTrue(smokeOnly!!.smokeOk == true)
        assertTrue(smokeOnly.broken.isEmpty())
    }

    @Test
    fun `broken links map to the tool that owns them`() {
        val owners = LinuxEnvironmentDoctor.toolOwnersFor(
            listOf("java", "jadx", "node", "npm", "python3", "uv", "adb", "ssh-keygen", "unknown-tool"),
        )
        assertEquals(listOf("APK_ANALYSIS", "NODE", "PYTHON", "ADB", "SSH"), owners)
        assertTrue(LinuxEnvironmentDoctor.toolOwnersFor(emptyList()).isEmpty())
    }

    @Test
    fun `tool versions come from link targets and wrapper scripts`() {
        val root = Files.createTempDirectory("eta-doctor-versions-").toFile()
        try {
            val binDir = File(root, "usr/local/bin").apply { mkdirs() }
            File(root, "opt/eta/node/26.8.1/bin/node").apply {
                parentFile.mkdirs()
                writeText("x")
            }
            File(root, "opt/eta/python/cpython-3.14-linux-aarch64-gnu/bin/python3.14").apply {
                parentFile.mkdirs()
                writeText("x")
            }
            Files.createSymbolicLink(
                File(binDir, "node").toPath(),
                File("../../../opt/eta/node/26.8.1/bin/node").toPath(),
            )
            Files.createSymbolicLink(
                File(binDir, "python3").toPath(),
                File("/opt/eta/python/cpython-3.14-linux-aarch64-gnu/bin/python3.14").toPath(),
            )
            File(binDir, "uv").writeText("#!/bin/sh\nexec /opt/eta/uv/0.12.7/uv \"$@\"\n")
            // 断链不进版本行：链接存在但目标不存在。
            Files.createSymbolicLink(File(binDir, "java").toPath(), File("/opt/eta/apk-analysis/current/bin/java").toPath())

            val versions = LinuxEnvironmentDoctor.toolVersions(root)
            assertEquals(mapOf("node" to "26.8.1", "python3" to "3.14", "uv" to "0.12.7"), versions)
        } finally {
            root.deleteRecursively()
        }
    }
}
