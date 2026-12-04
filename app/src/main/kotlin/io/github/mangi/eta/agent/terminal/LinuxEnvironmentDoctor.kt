package io.github.mangi.eta.agent.terminal

import android.content.Context
import io.github.mangi.eta.core.AndroidAgentLogger
import java.io.File
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request

/** 一条体检结果。 */
internal data class LinuxEnvironmentCheck(
    val label: String,
    val ok: Boolean,
    val detail: String,
)

/**
 * 环境体检：把「装不上 / 跑不起来」的常见原因一次查清。
 *
 * 只做只读检查，不修复任何东西；失败项由用户决定是否删环境重装。
 */
internal object LinuxEnvironmentDoctor {
    private const val MIN_FREE_BYTES = 320L * 1024 * 1024
    private val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(8, TimeUnit.SECONDS)
            .readTimeout(8, TimeUnit.SECONDS)
            .build()
    }

    suspend fun run(context: Context, distribution: LinuxDistribution): List<LinuxEnvironmentCheck> =
        withContext(Dispatchers.IO) {
            val checks = mutableListOf<LinuxEnvironmentCheck>()
            val usable = context.filesDir.usableSpace
            checks += LinuxEnvironmentCheck(
                label = "可用空间",
                ok = usable >= MIN_FREE_BYTES,
                detail = "${usable / (1024 * 1024)}MB 可用（建议 ≥ ${MIN_FREE_BYTES / (1024 * 1024)}MB）",
            )
            val rootfs = LinuxEnvironmentPaths.environmentDir(context, distribution)
            val structureOk = File(rootfs, "rootfs").isDirectory
            checks += LinuxEnvironmentCheck(
                label = "rootfs 目录",
                ok = structureOk,
                detail = if (structureOk) "存在" else "未安装",
            )
            val marker = File(File(rootfs, "rootfs"), LinuxEnvironmentPaths.READY_MARKER)
            checks += LinuxEnvironmentCheck(
                label = "就绪标记",
                ok = marker.isFile,
                detail = if (marker.isFile) "存在" else "缺失（安装可能中断过）",
            )
            val shell = listOf("bin/sh", "bin/ash").firstOrNull { File(File(rootfs, "rootfs"), it).isFile }
            checks += LinuxEnvironmentCheck(
                label = "最小 shell",
                ok = shell != null,
                detail = shell?.let { "有 /$it" } ?: "缺失（rootfs 可能半损坏）",
            )
            val mirror = mirrorUrlFor(distribution)
            checks += checkMirror(mirror)
            AndroidAgentLogger.info(
                "linux doctor: distribution=${distribution.wireName} " +
                    "ok=${checks.count { it.ok }}/${checks.size}",
            )
            checks
        }

    private fun mirrorUrlFor(distribution: LinuxDistribution): String = when (distribution) {
        LinuxDistribution.ALPINE -> AlpineEnvironmentInstaller.APK_MIRROR_BASE_URLS.first()
        LinuxDistribution.DEBIAN -> DebianEnvironmentInstaller.APT_MIRRORS.first().archiveBaseUrl
    }

    private fun checkMirror(url: String): LinuxEnvironmentCheck = runCatching {
        val request = Request.Builder().url(url).head().build()
        httpClient.newCall(request).execute().use { response ->
            LinuxEnvironmentCheck(
                label = "镜像可达",
                ok = response.isSuccessful || response.code in 300..399,
                detail = "${response.code} $url",
            )
        }
    }.getOrElse { error ->
        LinuxEnvironmentCheck(
            label = "镜像可达",
            ok = false,
            detail = (error.message ?: error.javaClass.simpleName).take(120),
        )
    }
}
