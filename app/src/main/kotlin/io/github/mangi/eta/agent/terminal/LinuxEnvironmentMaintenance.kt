package io.github.mangi.eta.agent.terminal

import android.content.Context
import io.github.mangi.eta.core.AndroidAgentLogger
import java.io.File
import java.nio.file.Files

/**
 * 环境维护：整块删除某个发行版的 rootfs。
 *
 * 没有这个入口时，rootfs 半损坏（解压中断、/bin 被清、apk 库崩）只能靠手动删目录
 * 或清空 App 数据，用户等于被锁死在「已安装但用不了」的状态。
 * 删除后界面会回到「未安装」，重新点安装即相当于重装。
 */
internal object LinuxEnvironmentMaintenance {
    fun environmentDir(context: Context, distribution: LinuxDistribution): File =
        LinuxEnvironmentPaths.environmentDir(context, distribution)

    fun isInstalled(context: Context, distribution: LinuxDistribution): Boolean {
        val dir = environmentDir(context, distribution)
        return File(dir, "rootfs").isDirectory
    }

    fun remove(context: Context, distribution: LinuxDistribution): Boolean {
        val dir = environmentDir(context, distribution)
        if (!dir.exists() && !Files.isSymbolicLink(dir.toPath())) return true
        // 旧版迁移可能留下 alpine -> debian 这类符号链接；直接 deleteRecursively 会顺着链接
        // 把另一个发行版的 rootfs 一起删掉。是链接就只删链接本身。
        if (Files.isSymbolicLink(dir.toPath())) {
            val unlinked = runCatching { Files.delete(dir.toPath()) }.isSuccess
            AndroidAgentLogger.info(
                "linux environment remove: distribution=${distribution.wireName} symlink=$unlinked",
            )
            return unlinked
        }
        val removed = runCatching { dir.deleteRecursively() }.getOrDefault(false)
        if (removed && !dir.exists()) {
            AndroidAgentLogger.info(
                "linux environment remove: distribution=${distribution.wireName} ok=true path=${dir.name}",
            )
            return true
        }
        // chroot 的 rootfs 由 root 解包，目录属主是 root，App 进程删不掉：
        // 这时退回 root shell 执行删除（仅在有 root 授权时可用）。
        val forced = runCatching {
            val process = ProcessBuilder("su", "-c", "rm -rf '" + dir.absolutePath + "'")
                .redirectErrorStream(true)
                .start()
            process.waitFor(20, java.util.concurrent.TimeUnit.SECONDS) && !dir.exists()
        }.getOrDefault(false)
        AndroidAgentLogger.info(
            "linux environment remove: distribution=${distribution.wireName} " +
                "ok=false rootFallback=$forced path=${dir.name}",
        )
        return forced
    }
}
