package io.github.mangi.eta.agent.terminal

import android.content.Context
import io.github.mangi.eta.data.repository.LinuxEnvironmentSettingsRepository
import java.io.File

/** 两个 Linux rootfs 共用的磁盘布局和就绪判定。 */
internal object LinuxEnvironmentPaths {
    const val READY_MARKER = ".eta-environment-ready"

    fun environmentDir(context: Context, distribution: LinuxDistribution): File =
        environmentDir(context, distribution, LinuxEnvironmentSettingsRepository.backend(context, distribution))

    fun environmentDir(context: Context, distribution: LinuxDistribution, backend: LinuxExecutionBackend): File =
        if (backend == LinuxExecutionBackend.CHROOT) {
            File(context.filesDir, "terminal/${distribution.wireName}")
        } else {
            TerminalPrivateStorage.prootEnvironment(context.filesDir, distribution)
        }

    fun rootfsDir(context: Context, distribution: LinuxDistribution): File =
        File(environmentDir(context, distribution), "rootfs")

    fun rootfsDir(context: Context, distribution: LinuxDistribution, backend: LinuxExecutionBackend): File =
        File(environmentDir(context, distribution, backend), "rootfs")

    fun legacyRootfsDir(context: Context, distribution: LinuxDistribution): File =
        rootfsDir(context, distribution, LinuxExecutionBackend.CHROOT)

    fun backendOf(rootfsPath: String?): LinuxExecutionBackend =
        if (TerminalPrivateStorage.isProotPath(rootfsPath)) LinuxExecutionBackend.PROOT else LinuxExecutionBackend.CHROOT

    fun rootfsReady(rootfsPath: String?): Boolean {
        if (rootfsPath.isNullOrBlank()) return false
        val rootfs = File(rootfsPath)
        if (!File(rootfs, READY_MARKER).isFile) return false
        // 半损坏（/bin 被清过、解压中断过）时 marker 还在，光看它会让界面显示可用、
        // 一跑命令就报错。这里要求至少还有一个 shell 可执行。
        val binDir = File(rootfs, "bin")
        // merged-usr 布局（bin -> usr/bin）或 root 解包后 App 枚举不到时，
        // 不能把「看不到」当成损坏：这时回退为只看 marker。
        if (!binDir.isDirectory) return true
        return File(binDir, "sh").isFile || File(binDir, "ash").isFile
    }

    /** 标记存在即视为已安装；读得到内容时再核对修订。Root 解包后 App 可能暂时读不到正文。 */
    fun markerSatisfied(marker: File, expectedLine: String): Boolean {
        if (!marker.isFile) return false
        val lines = runCatching { marker.readLines() }.getOrNull() ?: return true
        return lines.any { it.trim() == expectedLine }
    }
}
