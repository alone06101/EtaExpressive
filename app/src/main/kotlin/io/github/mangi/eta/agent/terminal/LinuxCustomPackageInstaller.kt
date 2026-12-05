package io.github.mangi.eta.agent.terminal

import android.content.Context
import io.github.mangi.eta.core.AndroidAgentLogger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 自定义安装：把用户输入的包名交给发行版自己的包管理器。
 *
 * 复用工具档那条执行路径（`InstallerShellRunner` + `linuxRootfsPath`），
 * 所以 PRoot 与 chroot 都自动适用；包名严格白名单，不允许空格、斜杠与选项注入。
 */
internal class LinuxCustomPackageInstaller(
    private val context: Context,
    private val distribution: LinuxDistribution,
) {
    suspend fun install(rawName: String): Result<String> = withContext(Dispatchers.IO) {
        val name = rawName.trim()
        if (name.isEmpty()) return@withContext Result.failure(IllegalArgumentException("请输入包名"))
        if (!PACKAGE_NAME.matches(name)) {
            return@withContext Result.failure(
                IllegalArgumentException("包名只能包含小写字母、数字与 + . _ -，长度不超过 64"),
            )
        }
        val rootfs = LinuxEnvironmentPaths.rootfsDir(context, distribution)
        if (!LinuxEnvironmentPaths.rootfsReady(rootfs.absolutePath)) {
            return@withContext Result.failure(IllegalStateException("环境未就绪，请先安装基础环境"))
        }
        val helper = when (distribution) {
            LinuxDistribution.ALPINE -> "/usr/local/bin/eta-apk"
            LinuxDistribution.DEBIAN -> "/usr/local/bin/eta-apt"
        }
        val result = InstallerShellRunner.run(
            command = helper + " install " + name,
            timeoutSeconds = INSTALL_TIMEOUT_SECONDS,
            environment = distribution.terminalEnvironment,
            linuxRootfsPath = rootfs.absolutePath,
        )
        AndroidAgentLogger.info(
            "custom package: distribution=" + distribution.wireName + " pkg=" + name +
                " exitCode=" + result.exitCode,
        )
        if (result.exitCode == 0) {
            Result.success(name)
        } else {
            Result.failure(
                IllegalStateException(
                    "安装失败（exit " + result.exitCode + "）：" + result.output.takeLast(300).trim(),
                ),
            )
        }
    }

    private companion object {
        private val PACKAGE_NAME = Regex("^[a-z0-9][a-z0-9+._-]{0,63}$")
        private const val INSTALL_TIMEOUT_SECONDS = 240L
    }
}
