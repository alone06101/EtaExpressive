package io.github.mangi.eta.agent.terminal

import android.content.Context
import io.github.mangi.eta.core.AndroidAgentLogger
import java.io.File
import java.nio.file.Files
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
            val rootfsTree = File(rootfs, "rootfs")
            // 只试 bin/sh 会误报：merged-usr（bin -> usr/bin）或某些布局下 bin/sh 是二级符号链接，
            // App 进程 stat 可能拿不到；这里把常见位置都试一遍，任一可读即视为健康。
            val shellCandidates = listOf(
                "bin/sh", "bin/ash", "bin/bash",
                "usr/bin/sh", "usr/bin/dash", "usr/bin/ash", "usr/bin/bash",
            )
            val shell = shellCandidates.firstOrNull { File(rootfsTree, it).isFile }
            AndroidAgentLogger.info(
                "linux doctor shells: " +
                    shellCandidates.joinToString(" ") { path ->
                        val node = File(rootfsTree, path)
                        path + "=" + (if (node.isFile) "file" else if (node.exists()) "exists" else "missing")
                    },
            )
            checks += LinuxEnvironmentCheck(
                label = "最小 shell",
                ok = shell != null,
                detail = shell?.let { "有 /$it" } ?: "缺失（rootfs 可能半损坏）",
            )
            val toolBin = File(rootfsTree, "usr/local/bin")
            val brokenTools = brokenToolLinks(rootfsTree)
            checks += LinuxEnvironmentCheck(
                label = "工具链接",
                ok = toolBin.isDirectory && brokenTools.isEmpty(),
                detail = when {
                    !toolBin.isDirectory -> "usr/local/bin 缺失（未安装或 rootfs 半损坏）"
                    brokenTools.isEmpty() -> "全部可解析"
                    else -> "断链 ${brokenTools.size} 个：" + brokenTools.take(6).joinToString(", ") +
                        "（在可选工具里重装对应项即可恢复）"
                },
            )
            val mirror = mirrorUrlFor(distribution)
            checks += checkMirror(mirror)
            AndroidAgentLogger.info(
                "linux doctor: distribution=${distribution.wireName} " +
                    "ok=${checks.count { it.ok }}/${checks.size}",
            )
            checks.forEach { check ->
                AndroidAgentLogger.info(
                    "linux doctor item: ${check.label}=" + (if (check.ok) "ok" else "fail") + " " + check.detail,
                )
            }
            checks
        }

    /**
     * 扫 `<rootfs>/usr/local/bin` 里的符号链接，把目标解析回 rootfs 内再判存在。
     *
     * 绝对链接（如 python3 -> /opt/eta/python/...）在宿主进程会被当成手机根目录的 /opt/eta，
     * 必须按 rootfs 前缀重映射；相对链接（jadx -> ../../../opt/eta/...）直接以链接所在目录拼接。
     */
    internal fun brokenToolLinks(rootfsTree: File): List<String> {
        val toolBin = File(rootfsTree, "usr/local/bin")
        if (!toolBin.isDirectory) return emptyList()
        return toolBin.listFiles()
            .orEmpty()
            .sortedBy { it.name }
            .filter { entry ->
                if (!Files.isSymbolicLink(entry.toPath())) return@filter false
                val link = runCatching { Files.readSymbolicLink(entry.toPath()).toString() }.getOrNull()
                val resolved = when {
                    link == null -> null
                    link.startsWith("/") -> File(rootfsTree, link.removePrefix("/"))
                    else -> File(entry.parentFile, link)
                }
                resolved == null || !resolved.exists()
            }
            .map { it.name }
    }

    private fun mirrorUrlFor(distribution: LinuxDistribution): String = when (distribution) {
        LinuxDistribution.ALPINE -> AlpineEnvironmentInstaller.APK_MIRROR_BASE_URLS.first()
        LinuxDistribution.DEBIAN -> DebianEnvironmentInstaller.APT_MIRRORS.first().archiveBaseUrl
    }

    private fun checkMirror(url: String): LinuxEnvironmentCheck {
        fun probe(method: String): Int? = runCatching {
            val builder = Request.Builder().url(url)
            when (method) {
                "HEAD" -> builder.head()
                else -> builder.get().header("Range", "bytes=0-0")
            }
            httpClient.newCall(builder.build()).execute().use { it.code }
        }.getOrNull()
        val head = probe("HEAD")
        // 403/405/501 说明服务器活着、只是不欢迎 HEAD 或不允许列目录；
        // 这时再用 GET Range 复核，避免把「可达但拒绝」误判成不可达。
        val code = if (head == null || head in setOf(403, 405, 501)) probe("GET") ?: head else head
        val ok = code != null && (code in 200..399 || code == 403 || code == 405)
        return LinuxEnvironmentCheck(
            label = "镜像可达",
            ok = ok,
            detail = (code?.toString() ?: "无响应") + " " + url,
        )
    }
}
