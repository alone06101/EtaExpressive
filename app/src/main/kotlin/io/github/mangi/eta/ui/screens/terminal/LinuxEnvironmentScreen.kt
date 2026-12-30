package io.github.mangi.eta.ui.screens.terminal

import android.content.Context
import android.text.format.Formatter
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Android
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Javascript
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.mangi.eta.R
import io.github.mangi.eta.agent.terminal.AlpineEnvironmentInstaller
import io.github.mangi.eta.agent.terminal.AlpineEnvironmentState
import io.github.mangi.eta.agent.terminal.AlpineEnvironmentStatus
import io.github.mangi.eta.agent.terminal.AlpineInstallProgress
import io.github.mangi.eta.agent.terminal.AlpineInstallResult
import io.github.mangi.eta.agent.terminal.AlpineInstallStage
import io.github.mangi.eta.agent.terminal.ApkAnalysisInstallProgress
import io.github.mangi.eta.agent.terminal.ApkAnalysisInstallResult
import io.github.mangi.eta.agent.terminal.ApkAnalysisInstallStage
import io.github.mangi.eta.agent.terminal.DebianEnvironmentInstaller
import io.github.mangi.eta.agent.terminal.DebianEnvironmentState
import io.github.mangi.eta.agent.terminal.DebianEnvironmentStatus
import io.github.mangi.eta.agent.terminal.DebianInstallProgress
import io.github.mangi.eta.agent.terminal.DebianInstallResult
import io.github.mangi.eta.agent.terminal.DebianInstallStage
import io.github.mangi.eta.agent.terminal.DetachedTaskSupervisor
import io.github.mangi.eta.agent.terminal.LinuxApkAnalysisInstaller
import io.github.mangi.eta.agent.terminal.LinuxDistribution
import io.github.mangi.eta.agent.terminal.LinuxEnvironmentPaths
import io.github.mangi.eta.agent.terminal.LinuxExecutionBackend
import io.github.mangi.eta.agent.terminal.LinuxPackageProfile
import io.github.mangi.eta.agent.terminal.LinuxPackageProfileInstaller
import io.github.mangi.eta.agent.terminal.LinuxPackageProfiles
import io.github.mangi.eta.agent.terminal.PackageProfileInstallProgress
import io.github.mangi.eta.agent.terminal.PackageProfileInstallResult
import io.github.mangi.eta.agent.terminal.PackageProfileInstallStage
import io.github.mangi.eta.agent.terminal.SharedFolderMounts
import io.github.mangi.eta.agent.terminal.terminalEnvironment
import io.github.mangi.eta.core.AndroidAgentLogger
import io.github.mangi.eta.data.repository.LinuxEnvironmentSettingsRepository
import io.github.mangi.eta.ui.app.KimiWebLaunchResult
import io.github.mangi.eta.ui.app.KimiWebLauncher
import io.github.mangi.eta.ui.app.launchForegroundExecution
import io.github.mangi.eta.ui.app.message
import io.github.mangi.eta.ui.app.rememberDeviceCapabilities
import io.github.mangi.eta.ui.app.rememberExecutionNotificationRequest
import io.github.mangi.eta.ui.adaptive.EtaClickableRow
import io.github.mangi.eta.ui.adaptive.EtaDimens
import io.github.mangi.eta.ui.adaptive.EtaGroupHorizontalPadding
import io.github.mangi.eta.ui.adaptive.EtaScaffoldPage
import io.github.mangi.eta.ui.adaptive.EtaSegmentedColumn
import io.github.mangi.eta.ui.adaptive.EtaSegmentedGroupSpacing
import io.github.mangi.eta.ui.adaptive.EtaStatusDot
import io.github.mangi.eta.ui.adaptive.EtaTextButton
import io.github.mangi.eta.ui.navigation.AppRoute
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicBoolean
import io.github.mangi.eta.ui.adaptive.EtaDialog
import io.github.mangi.eta.agent.terminal.LinuxEnvironmentMaintenance
import io.github.mangi.eta.agent.terminal.LinuxEnvironmentDoctor
import io.github.mangi.eta.agent.terminal.LinuxEnvironmentCheck
import androidx.compose.foundation.layout.Column
import io.github.mangi.eta.ui.adaptive.EtaTextStyle
import io.github.mangi.eta.ui.adaptive.EtaText
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.Coffee
import androidx.compose.material.icons.rounded.Usb

private enum class InstallTarget {
    BASE,
    TOOLS,
    APK_ANALYSIS,
    PYTHON,
    NODE,
    SSH,
    KIMI,
    GO,
    RUST,
    JDK,
    ADB,
}

/** 体检里的工具标识（与 LinuxEnvironmentDoctor.toolOwnersFor 对齐）→ 安装目标。 */
private fun doctorToolTarget(tool: String): InstallTarget? = when (tool) {
    "PYTHON" -> InstallTarget.PYTHON
    "NODE" -> InstallTarget.NODE
    "GO" -> InstallTarget.GO
    "RUST" -> InstallTarget.RUST
    "ADB" -> InstallTarget.ADB
    "SSH" -> InstallTarget.SSH
    "KIMI" -> InstallTarget.KIMI
    "APK_ANALYSIS" -> InstallTarget.APK_ANALYSIS
    else -> null
}

private data class PackageProfileUi(
    val target: InstallTarget,
    val profile: LinuxPackageProfile,
    val icon: ImageVector,
    @param:StringRes val titleRes: Int,
    @param:StringRes val summaryRes: Int,
    @param:StringRes val readyRes: Int,
    @param:StringRes val debianSummaryRes: Int = summaryRes,
    @param:StringRes val debianReadyRes: Int = readyRes,
)

/**
 * 安装任务的宿主作用域。
 *
 * 安装是不可中断的长任务（解包 rootfs、apt 装包）：原来挂在 `rememberCoroutineScope()` 上，
 * 用户一离开页面就被取消，留下半残环境——之后所有终端操作都表现为「卡住 / 失败」。
 * 这里改用 App 级作用域，页面销毁只影响进度展示，不影响任务本身。
 */
private val installScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

/** 同一时刻只允许一个安装任务：作用域脱离页面后会话持续存在，必须自己防重入。 */
private val installRunning = AtomicBoolean(false)

private val packageProfileUis = listOf(
    PackageProfileUi(
        target = InstallTarget.PYTHON,
        profile = LinuxPackageProfiles.PYTHON,
        icon = Icons.Rounded.Code,
        titleRes = R.string.linux_python_tools,
        summaryRes = R.string.linux_python_tools_summary,
        readyRes = R.string.linux_python_tools_ready,
        debianSummaryRes = R.string.linux_python_tools_summary_debian,
        debianReadyRes = R.string.linux_python_tools_ready_debian,
    ),
    PackageProfileUi(
        target = InstallTarget.NODE,
        profile = LinuxPackageProfiles.NODE,
        icon = Icons.Rounded.Javascript,
        titleRes = R.string.linux_node_tools,
        summaryRes = R.string.linux_node_tools_summary,
        readyRes = R.string.linux_node_tools_ready,
    ),
    PackageProfileUi(
        target = InstallTarget.ADB,
        profile = LinuxPackageProfiles.ADB,
        icon = Icons.Rounded.Usb,
        titleRes = R.string.linux_adb_tools,
        summaryRes = R.string.linux_adb_tools_summary,
        readyRes = R.string.linux_adb_tools_ready,
    ),
    PackageProfileUi(
        target = InstallTarget.GO,
        profile = LinuxPackageProfiles.GO,
        icon = Icons.Rounded.Code,
        titleRes = R.string.linux_go_tools,
        summaryRes = R.string.linux_go_tools_summary,
        readyRes = R.string.linux_go_tools_ready,
    ),
    PackageProfileUi(
        target = InstallTarget.RUST,
        profile = LinuxPackageProfiles.RUST,
        icon = Icons.Rounded.Build,
        titleRes = R.string.linux_rust_tools,
        summaryRes = R.string.linux_rust_tools_summary,
        readyRes = R.string.linux_rust_tools_ready,
    ),
    PackageProfileUi(
        target = InstallTarget.JDK,
        profile = LinuxPackageProfiles.JDK,
        icon = Icons.Rounded.Coffee,
        titleRes = R.string.linux_jdk_tools,
        summaryRes = R.string.linux_jdk_tools_summary,
        readyRes = R.string.linux_jdk_tools_ready,
    ),
    PackageProfileUi(
        target = InstallTarget.SSH,
        profile = LinuxPackageProfiles.SSH,
        icon = Icons.Rounded.Dns,
        titleRes = R.string.linux_ssh_tools,
        summaryRes = R.string.linux_ssh_tools_summary,
        readyRes = R.string.linux_ssh_tools_ready,
    ),
    PackageProfileUi(
        target = InstallTarget.KIMI,
        profile = LinuxPackageProfiles.KIMI,
        icon = Icons.Rounded.Language,
        titleRes = R.string.linux_kimi_tools,
        summaryRes = R.string.linux_kimi_tools_summary,
        readyRes = R.string.linux_kimi_tools_ready,
    ),
)

@Composable
internal fun LinuxEnvironmentScreen(
    context: Context,
    onNavigate: (AppRoute) -> Unit,
    onBack: () -> Unit,
) {
    val appContext = context.applicationContext
    val capabilities = rememberDeviceCapabilities()
    val requestExecutionNotifications = rememberExecutionNotificationRequest()
    val coroutineScope = rememberCoroutineScope()
    val selectionFlow = remember(appContext) {
        LinuxEnvironmentSettingsRepository.selectedFlow(appContext)
    }
    val selectedDistribution by selectionFlow.collectAsState(
        initial = LinuxEnvironmentSettingsRepository.current(appContext),
    )
    val backendFlow = remember(appContext, selectedDistribution, capabilities.root.isGranted) {
        LinuxEnvironmentSettingsRepository.backendFlow(appContext, selectedDistribution)
    }
    val backend by backendFlow.collectAsState(
        initial = LinuxEnvironmentSettingsRepository.backend(appContext, selectedDistribution),
    )
    val requiresRoot = backend == LinuxExecutionBackend.CHROOT && !capabilities.root.isGranted
    val installer = remember(appContext, backend) { AlpineEnvironmentInstaller(appContext) }
    val debianInstaller = remember(appContext, backend) { DebianEnvironmentInstaller(appContext) }
    val apkAnalysisInstaller = remember(appContext, selectedDistribution, backend) {
        LinuxApkAnalysisInstaller(appContext, selectedDistribution)
    }
    val profileInstallers = remember(appContext, selectedDistribution, backend) {
        packageProfileUis.associate { profileUi ->
            profileUi.target to LinuxPackageProfileInstaller(
                context = appContext,
                distribution = selectedDistribution,
                profile = profileUi.profile,
            )
        }
    }
    // 组合期不读盘：状态初值一律「未安装 / 未就绪」，进页面由下方 LaunchedEffect 在 IO 校正。
    // 校正完成前状态卡按 busy 呈现，不闪现「未安装 + 安装按钮」的错误结论。
    // status 不以 installer 为 key：换运行方式只会重建实例，status() 的语义与 backend 无关。
    var status by remember {
        mutableStateOf(AlpineEnvironmentStatus(AlpineEnvironmentState.NOT_INSTALLED))
    }
    var debianStatus by remember {
        mutableStateOf(DebianEnvironmentStatus(DebianEnvironmentState.NOT_INSTALLED))
    }
    var statusesLoaded by remember { mutableStateOf(false) }
    var busyTarget by remember { mutableStateOf<InstallTarget?>(null) }
    var progress by remember { mutableStateOf<AlpineInstallProgress?>(null) }
    var debianProgress by remember { mutableStateOf<DebianInstallProgress?>(null) }
    var profileProgressSummary by remember { mutableStateOf<String?>(null) }
    var profileProgressFraction by remember { mutableStateOf<Float?>(null) }
    var resultMessage by remember { mutableStateOf<String?>(null) }
    var showRemoveEnvironment by remember { mutableStateOf(false) }
    var environmentRevision by remember { mutableStateOf(0) }
    var pendingDistribution by remember { mutableStateOf<LinuxDistribution?>(null) }
    var doctorChecks by remember { mutableStateOf<List<LinuxEnvironmentCheck>?>(null) }
    var doctorRunning by remember { mutableStateOf(false) }
    var showCustomInstall by remember { mutableStateOf(false) }
    var customPackage by remember { mutableStateOf("") }
    var customInstalling by remember { mutableStateOf(false) }
    var customResult by remember { mutableStateOf<String?>(null) }
    var showAdbTcp by remember { mutableStateOf(false) }
    var adbTcpEnabled by remember { mutableStateOf(false) }
    var adbTcpPort by remember { mutableStateOf(-1) }
    var adbTcpMessage by remember { mutableStateOf<String?>(null) }
    var profileReady by remember(selectedDistribution, backend) {
        mutableStateOf(emptyMap<InstallTarget, Boolean>())
    }
    var apkAnalysisReady by remember(selectedDistribution, backend) { mutableStateOf(false) }
    var apkAnalysisProgress by remember { mutableStateOf<ApkAnalysisInstallProgress?>(null) }
    var kimiWebLaunching by remember { mutableStateOf(false) }
    var kimiWebRunning by remember(selectedDistribution, backend) { mutableStateOf(false) }
    val kimiWebLauncher = remember(appContext) {
        KimiWebLauncher(
            context = appContext,
            daemonSupervisor = DetachedTaskSupervisor(
                logger = AndroidAgentLogger,
                recordsFile = DetachedTaskSupervisor.defaultRecordsFile(appContext),
                linuxRootfsPathProvider = { environment ->
                    environment.linuxDistribution?.let { distribution ->
                        LinuxEnvironmentPaths.rootfsDir(appContext, distribution).absolutePath
                    }
                },
                linuxSharedMountsProvider = { SharedFolderMounts.current() },
            ),
        )
    }
    LaunchedEffect(selectedDistribution, backend, installer, debianInstaller, environmentRevision) {
        // 读盘全部放 IO；读完后一口气落地再翻 statusesLoaded，状态卡从 busy 直接翻到真实状态。
        val (alpine, debian) = withContext(Dispatchers.IO) {
            installer.status() to debianInstaller.status()
        }
        val profiles = withContext(Dispatchers.IO) {
            packageProfileUis.associate { it.target to profileInstallers.getValue(it.target).isReady() }
        }
        val apkReady = withContext(Dispatchers.IO) { apkAnalysisInstaller.isReady() }
        status = alpine
        debianStatus = debian
        profileReady = profiles
        apkAnalysisReady = apkReady
        statusesLoaded = true
    }
    if (showRemoveEnvironment) {
        EtaDialog(
            show = true,
            title = stringResource(R.string.linux_remove_environment),
            summary = stringResource(R.string.linux_remove_confirm_message),
            onDismissRequest = { showRemoveEnvironment = false },
            actions = {
                EtaTextButton(
                    text = stringResource(R.string.action_cancel),
                    onClick = { showRemoveEnvironment = false },
                )
                EtaTextButton(
                    text = stringResource(R.string.action_delete),
                    onClick = {
                        showRemoveEnvironment = false
                        coroutineScope.launch {
                            val removed = withContext(Dispatchers.IO) {
                                LinuxEnvironmentMaintenance.remove(appContext, selectedDistribution)
                            }
                            resultMessage = context.getString(
                                if (removed) R.string.linux_remove_done else R.string.linux_remove_failed,
                            )
                            environmentRevision++
                        }
                    },
                )
            },
        )
    }
    pendingDistribution?.let { target ->
        EtaDialog(
            show = true,
            title = stringResource(R.string.linux_switch_distribution_title),
            summary = stringResource(R.string.linux_switch_distribution_message),
            onDismissRequest = { pendingDistribution = null },
            actions = {
                EtaTextButton(
                    text = stringResource(R.string.action_cancel),
                    onClick = { pendingDistribution = null },
                )
                EtaTextButton(
                    text = stringResource(R.string.action_confirm),
                    onClick = {
                        pendingDistribution = null
                        resultMessage = null
                        coroutineScope.launch { LinuxEnvironmentSettingsRepository.select(target) }
                    },
                )
            },
        )
    }
    if (showAdbTcp) {
        EtaDialog(
            show = true,
            title = stringResource(R.string.adb_tcp_title),
            summary = if (adbTcpEnabled) {
                stringResource(R.string.adb_tcp_enabled_at, adbTcpPort)
            } else {
                stringResource(R.string.adb_tcp_summary)
            },
            onDismissRequest = { showAdbTcp = false },
            actions = {
                EtaTextButton(
                    text = stringResource(R.string.action_cancel),
                    onClick = { showAdbTcp = false },
                )
                EtaTextButton(
                    text = stringResource(
                        if (adbTcpEnabled) R.string.adb_tcp_disable else R.string.adb_tcp_enable,
                    ),
                    onClick = {
                        val outcome = if (adbTcpEnabled) {
                            io.github.mangi.eta.agent.device.AdbTcpController.disable()
                        } else {
                            io.github.mangi.eta.agent.device.AdbTcpController.enable()
                        }
                        outcome.fold(
                            onSuccess = { status ->
                                adbTcpEnabled = status.enabled
                                adbTcpPort = status.port
                                adbTcpMessage = context.getString(
                                    if (status.enabled) R.string.adb_tcp_enabled_at else R.string.adb_tcp_disabled,
                                    status.port,
                                )
                            },
                            onFailure = { error ->
                                adbTcpMessage = context.getString(
                                    R.string.adb_tcp_failed,
                                    error.message.orEmpty(),
                                )
                            },
                        )
                    },
                )
            },
        ) {
            Column {
                EtaText(
                    text = adbTcpMessage ?: stringResource(R.string.adb_tcp_hint),
                    style = EtaTextStyle.Body,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
    if (showCustomInstall) {
        EtaDialog(
            show = true,
            title = stringResource(R.string.linux_custom_install_title),
            summary = stringResource(R.string.linux_custom_install_summary),
            onDismissRequest = { if (!customInstalling) showCustomInstall = false },
            actions = {
                EtaTextButton(
                    text = stringResource(R.string.action_cancel),
                    enabled = !customInstalling,
                    onClick = { showCustomInstall = false },
                )
                EtaTextButton(
                    text = stringResource(R.string.action_confirm),
                    enabled = !customInstalling && customPackage.isNotBlank(),
                    onClick = {
                        customInstalling = true
                        customResult = null
                        coroutineScope.launch {
                            val name = customPackage.trim()
                            val outcome = io.github.mangi.eta.agent.terminal.LinuxCustomPackageInstaller(
                                appContext,
                                selectedDistribution,
                            ).install(name)
                            customInstalling = false
                            customResult = outcome.fold(
                                onSuccess = { context.getString(R.string.linux_custom_install_done, it) },
                                onFailure = { context.getString(R.string.linux_custom_install_failed, it.message.orEmpty()) },
                            )
                        }
                    },
                )
            },
        ) {
            Column {
                io.github.mangi.eta.ui.adaptive.EtaTextField(
                    value = customPackage,
                    onValueChange = { customPackage = it },
                    label = stringResource(R.string.linux_custom_install_hint),
                )
                customResult?.let { text ->
                    EtaText(
                        text = text,
                        style = EtaTextStyle.Body,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = EtaDimens.SpaceSm),
                    )
                }
            }
        }
    }
    LaunchedEffect(selectedDistribution, backend, kimiWebLaunching) {
        if (!kimiWebLaunching) {
            kimiWebRunning = kimiWebLauncher.status(selectedDistribution.terminalEnvironment).running
        }
    }
    val selectedBaseReady = when (selectedDistribution) {
        LinuxDistribution.ALPINE -> status.state != AlpineEnvironmentState.NOT_INSTALLED
        LinuxDistribution.DEBIAN -> debianStatus.state != DebianEnvironmentState.NOT_INSTALLED
    }
    val selectedToolsReady = when (selectedDistribution) {
        LinuxDistribution.ALPINE -> status.state == AlpineEnvironmentState.READY
        LinuxDistribution.DEBIAN -> debianStatus.state == DebianEnvironmentState.READY
    }

    fun launchInstallation(block: suspend () -> Unit) {
        if (!installRunning.compareAndSet(false, true)) {
            // 上一个安装任务还在后台跑（用户可能刚从别的页面绕回来）。
            resultMessage = context.getString(R.string.linux_installing)
            busyTarget = null
            return
        }
        val operation: suspend () -> Unit = {
            try {
                block()
            } finally {
                progress = null
                debianProgress = null
                profileProgressSummary = null
                profileProgressFraction = null
                apkAnalysisProgress = null
                busyTarget = null
                installRunning.set(false)
                if (doctorChecks != null) {
                    // 装完/删完后立刻重跑体检，弹窗里的结果不会停在旧快照上。
                    runCatching { LinuxEnvironmentDoctor.run(appContext, selectedDistribution) }
                        .onSuccess { doctorChecks = it }
                }
            }
        }
        if (backend == LinuxExecutionBackend.PROOT) {
            requestExecutionNotifications()
            installScope.launchForegroundExecution(
                context = appContext,
                onUnavailable = {
                    installRunning.set(false)
                    busyTarget = null
                    resultMessage = context.getString(R.string.capability_background_failed)
                },
                block = operation,
            )
        } else {
            installScope.launch { operation() }
        }
    }

    fun installBase() {
        if (busyTarget != null || requiresRoot) return
        busyTarget = InstallTarget.BASE
        resultMessage = null
        launchInstallation {
            resultMessage = when (selectedDistribution) {
                LinuxDistribution.ALPINE -> installer.installBase { update ->
                    withContext(Dispatchers.Main.immediate) { progress = update }
                }.toMessage(context)
                LinuxDistribution.DEBIAN -> debianInstaller.installBase { update ->
                    withContext(Dispatchers.Main.immediate) { debianProgress = update }
                }.toMessage(context)
            }
            // 安装完成后的状态读盘同样放 IO，落回主线程再写状态。
            val (alpine, debian) = withContext(Dispatchers.IO) {
                installer.status() to debianInstaller.status()
            }
            status = alpine
            debianStatus = debian
            progress = null
            debianProgress = null
            busyTarget = null
        }
    }

    fun installTools() {
        if (busyTarget != null || requiresRoot) return
        busyTarget = InstallTarget.TOOLS
        resultMessage = null
        launchInstallation {
            resultMessage = when (selectedDistribution) {
                LinuxDistribution.ALPINE -> installer.installTools { update ->
                    withContext(Dispatchers.Main.immediate) { progress = update }
                }.toMessage(context)
                LinuxDistribution.DEBIAN -> debianInstaller.installTools { update ->
                    withContext(Dispatchers.Main.immediate) { debianProgress = update }
                }.toMessage(context)
            }
            val (alpine, debian) = withContext(Dispatchers.IO) {
                installer.status() to debianInstaller.status()
            }
            val profiles = withContext(Dispatchers.IO) {
                packageProfileUis.associate { it.target to profileInstallers.getValue(it.target).isReady() }
            }
            val apkReady = withContext(Dispatchers.IO) { apkAnalysisInstaller.isReady() }
            status = alpine
            debianStatus = debian
            profileReady = profiles
            apkAnalysisReady = apkReady
            progress = null
            debianProgress = null
            profileProgressFraction = null
            busyTarget = null
        }
    }

    /** 装/重装某个可选工具（force=true 时忽略「已就绪」，用于体检里一键修断链）。 */
    fun startProfileInstall(profileUi: PackageProfileUi, force: Boolean = false) {
        if (busyTarget != null || requiresRoot) return
        if (!force && profileReady[profileUi.target] == true) return
        busyTarget = profileUi.target
        resultMessage = null
        val profileTitle = context.getString(profileUi.titleRes)
        launchInstallation {
            val profileInstaller = profileInstallers.getValue(profileUi.target)
            val result = profileInstaller.install { update ->
                withContext(Dispatchers.Main.immediate) {
                    profileProgressSummary = update.summary(context, profileTitle)
                    profileProgressFraction = update.fraction()
                }
            }
            val ready = withContext(Dispatchers.IO) { profileInstaller.isReady() }
            profileReady = profileReady + (profileUi.target to ready)
            profileProgressSummary = null
            profileProgressFraction = null
            busyTarget = null
            resultMessage = result.toMessage(context, profileTitle)
        }
    }

    fun startApkAnalysisInstall(force: Boolean = false) {
        if (busyTarget != null || requiresRoot) return
        if (!force && apkAnalysisReady) return
        busyTarget = InstallTarget.APK_ANALYSIS
        resultMessage = null
        launchInstallation {
            val result = apkAnalysisInstaller.install { update ->
                withContext(Dispatchers.Main.immediate) { apkAnalysisProgress = update }
            }
            apkAnalysisReady = withContext(Dispatchers.IO) { apkAnalysisInstaller.isReady() }
            apkAnalysisProgress = null
            busyTarget = null
            resultMessage = result.toMessage(context)
        }
    }

    /** Kimi 就绪后按钮变为启动 Web UI：守护任务常驻 kimi web，解析地址后拉起浏览器。 */
    fun launchKimiWeb() {
        if (kimiWebLaunching || requiresRoot) return
        requestExecutionNotifications()
        kimiWebLaunching = true
        resultMessage = null
        coroutineScope.launch {
            val result = try {
                kimiWebLauncher.launch(selectedDistribution.terminalEnvironment)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                KimiWebLaunchResult.Failed("LAUNCH_FAILED")
            } finally {
                // 异常也必须复位，否则按钮永久停在「启动中」不可再点。
                kimiWebLaunching = false
            }
            if (result is KimiWebLaunchResult.Failed) {
                resultMessage = result.message(context)
            }
        }
    }

    var doctorBrokenLinks by remember { mutableStateOf<List<String>>(emptyList()) }
    LaunchedEffect(doctorChecks, selectedDistribution) {
        if (doctorChecks != null) {
            doctorBrokenLinks = LinuxEnvironmentDoctor.brokenToolLinksResolved(appContext, selectedDistribution)
        }
    }
    doctorChecks?.let { checks ->
        val brokenOwners = remember(doctorBrokenLinks) {
            LinuxEnvironmentDoctor.toolOwnersFor(doctorBrokenLinks)
        }
        EtaDialog(
            show = true,
            title = stringResource(R.string.linux_doctor_title),
            onDismissRequest = { doctorChecks = null },
            actions = {
                EtaTextButton(
                    text = stringResource(R.string.linux_doctor_copy),
                    onClick = {
                        val clipboard = appContext.getSystemService(android.content.ClipboardManager::class.java)
                        val text = checks.joinToString("\n") { check ->
                            (if (check.ok) "✓ " else "✕ ") + check.label + " · " + check.detail
                        }
                        clipboard?.setPrimaryClip(android.content.ClipData.newPlainText("eta-linux-doctor", text))
                        resultMessage = context.getString(R.string.linux_doctor_copy_done)
                    },
                )
                EtaTextButton(
                    text = stringResource(R.string.action_confirm),
                    onClick = { doctorChecks = null },
                )
            },
        ) {
            Column {
                checks.forEach { check ->
                    EtaText(
                        text = (if (check.ok) "✓ " else "✕ ") + check.label + " · " + check.detail,
                        style = EtaTextStyle.Body,
                        color = if (check.ok) {
                            MaterialTheme.colorScheme.onSurface
                        } else {
                            MaterialTheme.colorScheme.error
                        },
                    )
                }
                if (brokenOwners.isNotEmpty()) {
                    EtaText(
                        text = stringResource(R.string.linux_doctor_reinstall_hint),
                        style = EtaTextStyle.Body,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = EtaDimens.SpaceSm),
                    )
                    brokenOwners.forEach { owner ->
                        val target = doctorToolTarget(owner)
                        val label = if (target == InstallTarget.APK_ANALYSIS) {
                            context.getString(R.string.ui_apk_analysis_95ad17)
                        } else {
                            packageProfileUis.firstOrNull { it.target == target }?.let {
                                context.getString(it.titleRes)
                            }.orEmpty()
                        }
                        EtaTextButton(
                            text = stringResource(R.string.linux_doctor_reinstall, label),
                            enabled = busyTarget == null && !requiresRoot,
                            onClick = {
                                doctorChecks = null
                                if (target == InstallTarget.APK_ANALYSIS) {
                                    startApkAnalysisInstall(force = true)
                                } else {
                                    packageProfileUis.firstOrNull { it.target == target }?.let {
                                        startProfileInstall(it, force = true)
                                    }
                                }
                            },
                        )
                    }
                }
            }
        }
    }
    EtaScaffoldPage(
        title = stringResource(R.string.ui_linux_tool_environment_314d22),
        onBack = onBack,
    ) {
        item(key = "status-card") {
            val version = when (selectedDistribution) {
                LinuxDistribution.ALPINE -> status.version
                LinuxDistribution.DEBIAN -> debianStatus.version
            }
            val activeProgress = when (busyTarget) {
                InstallTarget.BASE, InstallTarget.TOOLS -> when (selectedDistribution) {
                    LinuxDistribution.ALPINE -> progress?.summary(context)
                    LinuxDistribution.DEBIAN -> debianProgress?.summary(context)
                }
                InstallTarget.APK_ANALYSIS -> apkAnalysisProgress?.summary(context)
                else -> profileProgressSummary
            }
            val activeProgressFraction = when (busyTarget) {
                InstallTarget.BASE, InstallTarget.TOOLS -> when (selectedDistribution) {
                    LinuxDistribution.ALPINE -> progress?.fraction()
                    LinuxDistribution.DEBIAN -> debianProgress?.fraction()
                }
                InstallTarget.APK_ANALYSIS -> apkAnalysisProgress?.fraction()
                else -> profileProgressFraction
            }
            LinuxEnvironmentStatusCard(
                distribution = selectedDistribution.displayName(),
                version = version,
                ready = selectedBaseReady,
                backend = backend.displayName(),
                summary = when {
                    requiresRoot -> stringResource(R.string.capability_linux_root_lost)
                    kimiWebLaunching -> stringResource(R.string.linux_kimi_web_starting)
                    busyTarget != null -> activeProgress ?: stringResource(R.string.linux_installing)
                    // 状态校正完成前不给结论，busy 指示器表达「检查中」。
                    !statusesLoaded -> ""
                    selectedToolsReady -> stringResource(R.string.linux_environment_tools_ready)
                    selectedBaseReady -> stringResource(R.string.linux_environment_base_ready)
                    else -> stringResource(R.string.linux_not_installed) + "\n" + stringResource(
                        when {
                            backend == LinuxExecutionBackend.PROOT -> R.string.capability_linux_proot_requirements
                            selectedDistribution == LinuxDistribution.ALPINE -> R.string.linux_requirements
                            else -> R.string.linux_debian_requirements
                        },
                    )
                },
                // requiresRoot 是同步事实（capabilities + backend），root 丢失的呈现不依赖读盘。
                busy = (!statusesLoaded && !requiresRoot) || busyTarget != null || kimiWebLaunching,
                progress = activeProgressFraction,
                message = resultMessage,
                actionText = when {
                    requiresRoot -> stringResource(R.string.capability_enhancements)
                    // 校正完成前不出安装动作，避免闪现「安装基础环境」。
                    !statusesLoaded -> null
                    selectedToolsReady -> null
                    busyTarget != null -> stringResource(R.string.linux_installing)
                    selectedBaseReady -> stringResource(R.string.linux_install_base_tools)
                    else -> stringResource(R.string.linux_install_base)
                },
                actionEnabled = busyTarget == null && !kimiWebLaunching,
                onAction = {
                    if (requiresRoot) onNavigate(AppRoute.SystemEnhance)
                    else if (selectedBaseReady) installTools() else installBase()
                },
            )
        }
        item(key = "configuration-card") {
            LinuxEnvironmentConfiguration(
                title = stringResource(R.string.linux_environment_configuration),
                distribution = selectedDistribution,
                backend = backend,
                rootGranted = capabilities.root.isGranted,
                enabled = busyTarget == null && !kimiWebLaunching,
                onDistributionSelected = { distribution ->
                    if (busyTarget == null && !kimiWebLaunching && distribution != selectedDistribution) {
                        // 两个发行版各有一套 rootfs，切换不会搬运已装工具与文件；目标已装过时先说明这一点。
                        if (LinuxEnvironmentMaintenance.isInstalled(appContext, distribution)) {
                            pendingDistribution = distribution
                        } else {
                            resultMessage = null
                            coroutineScope.launch { LinuxEnvironmentSettingsRepository.select(distribution) }
                        }
                    }
                },
                onAdbTcp = {
                    if (busyTarget == null && !kimiWebLaunching) {
                        val status = io.github.mangi.eta.agent.device.AdbTcpController.status()
                        adbTcpEnabled = status.enabled
                        adbTcpPort = status.port
                        adbTcpMessage = null
                        showAdbTcp = true
                    }
                },
                onCustomInstall = {
                    if (busyTarget == null && !kimiWebLaunching) {
                        customPackage = ""
                        customResult = null
                        showCustomInstall = true
                    }
                },
                onRunDoctor = {
                    if (!doctorRunning) {
                        doctorRunning = true
                        coroutineScope.launch {
                            doctorChecks = LinuxEnvironmentDoctor.run(appContext, selectedDistribution)
                            doctorRunning = false
                        }
                    }
                },
                onRemoveEnvironment = {
                    if (busyTarget == null && !kimiWebLaunching) showRemoveEnvironment = true
                },
                onBackendSelected = { selectedBackend ->
                    if (busyTarget == null && !kimiWebLaunching && selectedBackend != backend &&
                        (selectedBackend == LinuxExecutionBackend.PROOT || capabilities.root.isGranted)
                    ) {
                        resultMessage = null
                        coroutineScope.launch {
                            LinuxEnvironmentSettingsRepository.selectBackend(selectedDistribution, selectedBackend)
                        }
                    }
                },
            )
        }
        if (selectedToolsReady) {
            item(key = "optional-tools-card") {
                EtaSegmentedColumn(
                    modifier = Modifier.padding(start = EtaGroupHorizontalPadding, end = EtaGroupHorizontalPadding, bottom = EtaSegmentedGroupSpacing),
                    title = stringResource(R.string.ui_optional_tools_3097d6),
                ) {
                    packageProfileUis.forEach { profileUi ->
                        val ready = profileReady[profileUi.target] == true
                        val isKimi = profileUi.target == InstallTarget.KIMI
                        val summaryRes = if (selectedDistribution == LinuxDistribution.DEBIAN) {
                            profileUi.debianSummaryRes
                        } else {
                            profileUi.summaryRes
                        }
                        val readyRes = if (selectedDistribution == LinuxDistribution.DEBIAN) {
                            profileUi.debianReadyRes
                        } else {
                            profileUi.readyRes
                        }
                        item {
                            EtaClickableRow(
                                title = stringResource(profileUi.titleRes),
                                summary = if (busyTarget == profileUi.target) {
                                    profileProgressSummary ?: stringResource(summaryRes)
                                } else if (ready) {
                                    stringResource(readyRes)
                                } else {
                                    stringResource(summaryRes)
                                },
                                showChevron = false,
                                // 行首类别图标统一 onSurfaceVariant（与设置页 PreferenceIcon 同档）。
                                leading = {
                                    Icon(
                                        imageVector = profileUi.icon,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                },
                                endActions = {
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(EtaDimens.TrailingElementGap),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        EtaStatusDot(active = ready)
                                        if (isKimi && kimiWebRunning) {
                                            EtaTextButton(
                                                text = stringResource(R.string.action_stop),
                                                enabled = !kimiWebLaunching && !requiresRoot,
                                                onClick = {
                                                    coroutineScope.launch {
                                                        val stopped = kimiWebLauncher.stop(
                                                            selectedDistribution.terminalEnvironment,
                                                        )
                                                        kimiWebRunning = !stopped
                                                    }
                                                },
                                            )
                                        }
                                        EtaTextButton(
                                            text = when {
                                                isKimi && ready -> stringResource(
                                                    if (kimiWebLaunching) {
                                                        R.string.linux_kimi_web_starting
                                                    } else if (kimiWebRunning) {
                                                        R.string.action_open
                                                    } else {
                                                        R.string.linux_kimi_web_launch
                                                    },
                                                )
                                                ready -> stringResource(R.string.linux_installed)
                                                busyTarget == profileUi.target -> stringResource(R.string.linux_installing)
                                                else -> stringResource(R.string.linux_install)
                                            },
                                            enabled = !requiresRoot && if (isKimi && ready) {
                                                !kimiWebLaunching && busyTarget == null
                                            } else {
                                                busyTarget == null && !ready
                                            },
                                            onClick = {
                                                if (isKimi && ready) {
                                                    launchKimiWeb()
                                                    return@EtaTextButton
                                                }
                                                if (busyTarget != null || ready) return@EtaTextButton
                                                startProfileInstall(profileUi)
                                            },
                                        )
                                    }
                                },
                            )
                        }
                    }
                    item {
                        EtaClickableRow(
                            title = stringResource(R.string.ui_apk_analysis_95ad17),
                            summary = apkAnalysisProgress?.summary(context) ?: if (apkAnalysisReady) {
                                context.getString(R.string.linux_apk_tools_ready)
                            } else {
                                context.getString(R.string.linux_apk_tools_summary)
                            },
                            showChevron = false,
                            leading = {
                                Icon(
                                    imageVector = Icons.Rounded.Android,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            },
                            endActions = {
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(EtaDimens.TrailingElementGap),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    EtaStatusDot(active = apkAnalysisReady)
                                    EtaTextButton(
                                        text = when {
                                            apkAnalysisReady -> context.getString(R.string.linux_installed)
                                            busyTarget == InstallTarget.APK_ANALYSIS -> context.getString(R.string.linux_installing)
                                            else -> context.getString(R.string.linux_install)
                                        },
                                        enabled = busyTarget == null && !requiresRoot && !apkAnalysisReady,
                                        onClick = {
                                            if (busyTarget != null || apkAnalysisReady) return@EtaTextButton
                                            startApkAnalysisInstall()
                                        },
                                    )
                                }
                            },
                        )
                    }
                }
            }
        }
        item(key = "files-card") {
            EtaSegmentedColumn(
                modifier = Modifier.padding(start = EtaGroupHorizontalPadding, end = EtaGroupHorizontalPadding, bottom = EtaSegmentedGroupSpacing),
                title = stringResource(R.string.linux_environment_files),
            ) {
                item {
                    EtaClickableRow(
                        title = stringResource(R.string.capability_workspace),
                        summary = stringResource(R.string.capability_workspace_summary),
                        leading = {
                            Icon(
                                imageVector = Icons.Rounded.Folder,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        },
                        onClick = { onNavigate(AppRoute.Workspace) },
                    )
                }
                item(visible = selectedBaseReady) {
                    EtaClickableRow(
                        title = stringResource(R.string.shared_folders_entry_title),
                        summary = stringResource(R.string.linux_environment_shared_folders_summary),
                        leading = {
                            Icon(
                                imageVector = Icons.Rounded.Share,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        },
                        onClick = { onNavigate(AppRoute.SharedFolders) },
                    )
                }
                item(visible = selectedBaseReady) {
                    EtaClickableRow(
                        title = stringResource(R.string.linux_files_entry_title),
                        summary = stringResource(R.string.linux_files_entry_summary),
                        leading = {
                            Icon(
                                imageVector = Icons.Rounded.Description,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        },
                        onClick = { onNavigate(AppRoute.LinuxFiles(selectedDistribution.wireName)) },
                    )
                }
            }
        }
    }
}

private fun Long.toReadableSize(context: Context): String = Formatter.formatShortFileSize(context, this)

private fun AlpineInstallProgress.fraction(): Float? =
    if (stage == AlpineInstallStage.DOWNLOADING && totalBytes > 0L) {
        (downloadedBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
    } else {
        null
    }

private fun DebianInstallProgress.fraction(): Float? =
    if (stage == DebianInstallStage.DOWNLOADING && totalBytes > 0L) {
        (downloadedBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
    } else {
        null
    }

private fun PackageProfileInstallProgress.fraction(): Float? =
    if (stage == PackageProfileInstallStage.DOWNLOADING && totalBytes > 0L) {
        (downloadedBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
    } else {
        null
    }

private fun ApkAnalysisInstallProgress.fraction(): Float? =
    if (stage == ApkAnalysisInstallStage.DOWNLOADING && totalBytes > 0L) {
        (downloadedBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
    } else {
        null
    }


private fun AlpineInstallProgress.summary(context: Context): String {
    val stageName = stage.displayName(context)
    if (stage != AlpineInstallStage.DOWNLOADING || totalBytes <= 0L) {
        return stageName
    }
    val percent = (downloadedBytes * 100L / totalBytes).coerceIn(0L, 100L)
    return context.getString(R.string.linux_progress_percent, stageName, percent)
}

private fun DebianInstallProgress.summary(context: Context): String {
    val stageName = stage.displayName(context)
    if (stage != DebianInstallStage.DOWNLOADING || totalBytes <= 0L) return stageName
    val percent = (downloadedBytes * 100L / totalBytes).coerceIn(0L, 100L)
    return context.getString(R.string.linux_progress_percent, stageName, percent)
}

private fun PackageProfileInstallProgress.summary(context: Context, profileTitle: String): String =
    when (stage) {
        PackageProfileInstallStage.CHECKING -> context.getString(R.string.linux_profile_stage_checking)
        PackageProfileInstallStage.DOWNLOADING -> if (totalBytes > 0L) {
            context.getString(
                R.string.linux_profile_stage_downloading_percent,
                profileTitle,
                (downloadedBytes * 100L / totalBytes).coerceIn(0L, 100L),
            )
        } else {
            context.getString(R.string.linux_profile_stage_downloading, profileTitle)
        }
        PackageProfileInstallStage.INSTALLING ->
            context.getString(R.string.linux_profile_stage_installing, profileTitle)
        PackageProfileInstallStage.COMPLETE -> context.getString(R.string.linux_profile_stage_complete)
    }

private fun ApkAnalysisInstallProgress.summary(context: Context): String {
    val stageName = stage.displayName(context)
    if (stage != ApkAnalysisInstallStage.DOWNLOADING || totalBytes <= 0L) {
        return stageName
    }
    val percent = (downloadedBytes * 100L / totalBytes).coerceIn(0L, 100L)
    val name = when (artifactName) {
        "jadx" -> "JADX"
        "apktool" -> "Apktool"
        "smali" -> "smali"
        "baksmali" -> "baksmali"
        else -> context.getString(R.string.linux_tool)
    }
    return context.getString(R.string.linux_tool_progress_percent, stageName, name, percent)
}

private fun AlpineInstallResult.toMessage(context: Context): String = when (this) {
    AlpineInstallResult.AlreadyReady -> context.getString(R.string.linux_already_ready)
    is AlpineInstallResult.BaseInstalled -> context.getString(R.string.linux_base_install_complete, version)
    is AlpineInstallResult.ToolsInstalled -> context.getString(R.string.linux_install_complete, version)
    AlpineInstallResult.BaseNotInstalled -> context.getString(R.string.linux_base_required)
    is AlpineInstallResult.UnsupportedAbi -> context.getString(R.string.linux_unsupported_abi, abi)
    AlpineInstallResult.RootUnavailable -> context.getString(R.string.linux_root_unavailable)
    AlpineInstallResult.BusyBoxUnavailable -> context.getString(R.string.linux_busybox_unavailable)
    AlpineInstallResult.EnvironmentUnavailable -> context.getString(R.string.linux_environment_unavailable)
    is AlpineInstallResult.Failed -> message ?: context.getString(R.string.linux_stage_failed, stage.displayName(context))
}

private fun DebianInstallResult.toMessage(context: Context): String = when (this) {
    DebianInstallResult.AlreadyReady -> context.getString(R.string.linux_debian_already_ready)
    is DebianInstallResult.BaseInstalled -> context.getString(R.string.linux_debian_base_install_complete, version)
    is DebianInstallResult.ToolsInstalled -> context.getString(R.string.linux_debian_install_complete, version)
    DebianInstallResult.BaseNotInstalled -> context.getString(R.string.linux_base_required)
    is DebianInstallResult.UnsupportedAbi -> context.getString(R.string.linux_unsupported_abi, abi)
    DebianInstallResult.RootUnavailable -> context.getString(R.string.linux_root_unavailable)
    DebianInstallResult.BusyBoxUnavailable -> context.getString(R.string.linux_busybox_unavailable)
    DebianInstallResult.EnvironmentUnavailable -> context.getString(R.string.linux_environment_unavailable)
    is DebianInstallResult.Failed -> message ?: context.getString(R.string.linux_stage_failed, stage.displayName(context))
}

private fun PackageProfileInstallResult.toMessage(
    context: Context,
    profileTitle: String,
): String = when (this) {
    PackageProfileInstallResult.AlreadyReady ->
        context.getString(R.string.linux_profile_already_ready, profileTitle)
    PackageProfileInstallResult.EnvironmentNotReady -> context.getString(R.string.linux_base_required)
    is PackageProfileInstallResult.DependencyMissing -> {
        val dependencyTitle = packageProfileUis
            .firstOrNull { it.profile.id == profileId }
            ?.let { context.getString(it.titleRes) }
            ?: profileId
        context.getString(R.string.linux_profile_dependency_missing, dependencyTitle)
    }
    PackageProfileInstallResult.Installed ->
        context.getString(R.string.linux_profile_installed, profileTitle)
    is PackageProfileInstallResult.Failed -> context.getString(
        R.string.linux_profile_stage_failed,
        PackageProfileInstallProgress(stage).summary(context, profileTitle),
    )
}

private fun ApkAnalysisInstallResult.toMessage(context: Context): String = when (this) {
    ApkAnalysisInstallResult.AlreadyReady -> context.getString(R.string.linux_apk_analysis_ready)
    ApkAnalysisInstallResult.EnvironmentNotReady -> context.getString(R.string.linux_base_required)
    is ApkAnalysisInstallResult.InsufficientSpace ->
        context.getString(
            R.string.linux_insufficient_space,
            requiredBytes.toReadableSize(context),
            availableBytes.toReadableSize(context),
        )
    ApkAnalysisInstallResult.Installed -> context.getString(R.string.linux_apk_analysis_installed)
    is ApkAnalysisInstallResult.Failed -> context.getString(R.string.linux_apk_stage_failed, stage.displayName(context))
}

private fun AlpineInstallStage.displayName(context: Context): String = context.getString(
    when (this) {
        AlpineInstallStage.CHECKING -> R.string.linux_stage_checking
        AlpineInstallStage.DOWNLOADING -> R.string.linux_stage_downloading
        AlpineInstallStage.EXTRACTING -> R.string.linux_stage_extracting
        AlpineInstallStage.INSTALLING_TOOLS -> R.string.linux_stage_installing_tools
        AlpineInstallStage.COMPLETE -> R.string.linux_stage_complete
    },
)

private fun DebianInstallStage.displayName(context: Context): String = context.getString(
    when (this) {
        DebianInstallStage.CHECKING -> R.string.linux_stage_checking
        DebianInstallStage.DOWNLOADING -> R.string.linux_stage_downloading
        DebianInstallStage.EXTRACTING -> R.string.linux_stage_extracting
        DebianInstallStage.INSTALLING_TOOLS -> R.string.linux_stage_installing_tools
        DebianInstallStage.COMPLETE -> R.string.linux_stage_complete
    },
)

private fun ApkAnalysisInstallStage.displayName(context: Context): String = context.getString(
    when (this) {
        ApkAnalysisInstallStage.CHECKING -> R.string.linux_apk_stage_checking
        ApkAnalysisInstallStage.DOWNLOADING -> R.string.linux_apk_stage_downloading
        ApkAnalysisInstallStage.PREPARING -> R.string.linux_apk_stage_preparing
        ApkAnalysisInstallStage.INSTALLING_JAVA -> R.string.linux_apk_stage_installing_java
        ApkAnalysisInstallStage.ACTIVATING -> R.string.linux_apk_stage_activating
        ApkAnalysisInstallStage.VERIFYING -> R.string.linux_apk_stage_verifying
        ApkAnalysisInstallStage.COMPLETE -> R.string.linux_apk_stage_complete
    },
)
