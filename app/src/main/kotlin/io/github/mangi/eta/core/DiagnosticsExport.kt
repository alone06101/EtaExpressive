package io.github.mangi.eta.core

import android.content.Context
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * 一键诊断包：把散落在 files/ 下的运行日志打成一个 zip，便于整包交给排查方。
 *
 * 只收日志类文件（*.log / *.log.1 / crash 快照），不收数据库、会话内容或任何凭据。
 */
internal object DiagnosticsExport {

    fun export(context: Context): File? = runCatching {
        val stamp = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date())
        val dir = File(context.getExternalFilesDir(null) ?: context.filesDir, "diagnostics")
        dir.mkdirs()
        val target = File(dir, "eta-diag-$stamp.zip")

        val sources = buildList {
            File(context.filesDir, "logs").listFiles()?.filter { it.isFile }?.let { addAll(it) }
            listOf(
                "revision_locate.log",
                "revision_locate.log.1",
                "self_review.log",
                "scheduled_run.log",
                "scheduled_run.log.1",
                "eta-crash.log",
            ).forEach { name ->
                File(context.filesDir, name).takeIf { it.isFile }?.let { add(it) }
            }
        }
        if (sources.isEmpty()) return null

        ZipOutputStream(target.outputStream().buffered()).use { zip ->
            sources.forEach { file ->
                zip.putNextEntry(ZipEntry(file.name))
                file.inputStream().use { it.copyTo(zip) }
                zip.closeEntry()
            }
        }
        target
    }.getOrNull()
}
