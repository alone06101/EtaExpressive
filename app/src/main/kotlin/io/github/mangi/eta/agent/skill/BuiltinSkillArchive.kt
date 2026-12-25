package io.github.mangi.eta.agent.skill

import java.io.ByteArrayInputStream
import java.io.File
import java.security.MessageDigest
import java.util.zip.ZipInputStream

/**
 * 内置 Skill 归档的 SHA-256 校验与安全解包（纯 JVM，单测可直接跑）。
 *
 * 摘要不符或路径越界一律抛 [IllegalStateException]，调用方按「内置 skill 安装失败」处理，
 * 不做静默降级——宁可报错也不把来源不明的字节落进技能目录。
 */
internal object BuiltinSkillArchive {
    private const val MAX_ENTRIES = 512
    private const val MAX_TOTAL_BYTES = 32L * 1024 * 1024

    fun sha256Hex(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

    /** 校验 [expectedSha256] 后把 [archive] 解到 [targetDir]（归档根即技能目录）。 */
    fun extractVerified(archive: ByteArray, expectedSha256: String, targetDir: File) {
        val actual = sha256Hex(archive)
        check(actual.equals(expectedSha256, ignoreCase = true)) {
            "内置 Skill 归档 SHA-256 校验失败：期望 $expectedSha256，实际 $actual"
        }
        targetDir.mkdirs()
        val root = targetDir.canonicalFile
        var entries = 0
        var total = 0L
        ZipInputStream(ByteArrayInputStream(archive)).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                entries += 1
                check(entries <= MAX_ENTRIES) { "内置 Skill 归档条目过多：$entries" }
                val name = entry.name.replace('\\', '/')
                check(!name.startsWith("/") && name.split('/').none { it == ".." }) {
                    "内置 Skill 归档路径越界：$name"
                }
                val out = File(root, name)
                val canonical = out.canonicalFile
                check(canonical.path == root.path || canonical.path.startsWith(root.path + File.separator)) {
                    "内置 Skill 归档路径越界：$name"
                }
                if (entry.isDirectory) {
                    out.mkdirs()
                    zip.closeEntry()
                    continue
                }
                out.parentFile?.mkdirs()
                out.outputStream().use { sink ->
                    val buffer = ByteArray(8 * 1024)
                    while (true) {
                        val read = zip.read(buffer)
                        if (read <= 0) break
                        total += read
                        check(total <= MAX_TOTAL_BYTES) { "内置 Skill 归档解包体积超限" }
                        sink.write(buffer, 0, read)
                    }
                }
                zip.closeEntry()
            }
        }
        check(entries > 0) { "内置 Skill 归档为空" }
    }
}
