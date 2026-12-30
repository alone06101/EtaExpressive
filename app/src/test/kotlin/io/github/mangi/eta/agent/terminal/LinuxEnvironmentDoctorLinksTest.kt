package io.github.mangi.eta.agent.terminal

import java.io.File
import java.nio.file.Files
import org.junit.Assert.assertEquals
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
}
