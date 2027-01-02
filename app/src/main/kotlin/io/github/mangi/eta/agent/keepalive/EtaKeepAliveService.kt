package io.github.mangi.eta.agent.keepalive

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.IBinder
import android.os.SystemClock
import io.github.mangi.eta.R
import io.github.mangi.eta.ui.MainActivity

/**
 * 常驻保活：用户打开设置里的「后台保活」后，用一个低优先级前台服务把进程钉住。
 *
 * - `START_STICKY`：被系统回收后由系统按权重拉起；
 * - `onTaskRemoved`：从最近任务划掉时用 AlarmManager 5 秒后补拉一次；
 * - [KeepAliveRestartReceiver]：开机 / 覆盖安装后按已保存的开关自动恢复。
 */
internal object EtaKeepAlive {
    const val CHANNEL = "eta_keepalive"
    const val NOTIFICATION_ID = 1110
    const val ACTION_RESTART = "io.github.mangi.eta.action.KEEP_ALIVE_RESTART"
    const val EXTRA_ATTEMPT = "attempt"
    private const val RESTART_DELAY_MS = 5_000L
    const val RETRY_DELAY_MS = 15_000L
    const val MAX_RETRIES = 2

    private const val PREFS = "eta_keepalive"
    private const val KEY_ENABLED = "keep_alive_enabled"

    fun isEnabled(context: Context): Boolean = runCatching {
        context.applicationContext
            .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getBoolean(KEY_ENABLED, false)
    }.getOrDefault(false)

    fun setEnabled(context: Context, enabled: Boolean): Boolean {
        val committed = runCatching {
            context.applicationContext
                .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit()
                .putBoolean(KEY_ENABLED, enabled)
                .commit()
        }.getOrDefault(false)
        if (committed) sync(context, enabled)
        return committed
    }

    fun sync(context: Context, enabled: Boolean = isEnabled(context)) {
        if (enabled) start(context) else stop(context)
    }

    @Volatile
    private var serviceRunning: Boolean = false

    /** 当前进程里常驻服务是否在跑（用于设置页状态与健康检查）。 */
    fun isRunning(): Boolean = serviceRunning

    internal fun markRunning(running: Boolean) {
        serviceRunning = running
    }

    fun start(context: Context) {
        runCatching {
            context.startForegroundService(Intent(context, EtaKeepAliveService::class.java))
        }
    }

    /**
     * 有 root 时把 Eta 加进 Doze 白名单，比仅靠前台服务更抗杀。
     * 在 IO 线程调用；无 root / 命令失败都静默返回 false。
     */
    fun applyRootWhitelist(context: Context): Boolean {
        if (!io.github.mangi.eta.agent.device.RootAccess.isGranted) return false
        val pkg = context.packageName
        // Doze 白名单 + 允许后台启动 + 待机桶 active：三条一起做才接近系统级白名单的存活能力。
        val commands = listOf(
            "dumpsys deviceidle whitelist +$pkg",
            "cmd appops set $pkg RUN_ANY_IN_BACKGROUND allow",
            "am set-standby-bucket $pkg active",
        )
        var allOk = true
        for (command in commands) {
            val ok = runCatching {
                val process = io.github.mangi.eta.agent.device.RootSu.process(command).start()
                process.waitFor(5, java.util.concurrent.TimeUnit.SECONDS)
                process.exitValue() == 0
            }.getOrDefault(false)
            if (!ok) allOk = false
        }
        return allOk
    }

    /** 打开厂商自启动管理（小米安全中心自启动页）；找不到就退回应用详情页。 */
    fun openAutoStartSettings(context: Context): Boolean {
        val candidates = listOf(
            Intent().setComponent(
                android.content.ComponentName(
                    "com.miui.securitycenter",
                    "com.miui.permcenter.autostart.AutoStartManagementActivity",
                ),
            ),
            Intent("miui.intent.action.OP_AUTO_START"),
        )
        for (intent in candidates) {
            val ok = runCatching {
                context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                true
            }.getOrDefault(false)
            if (ok) return true
        }
        return runCatching {
            context.startActivity(
                Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
                    .setData(android.net.Uri.parse("package:${context.packageName}"))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
            true
        }.getOrDefault(false)
    }

    fun stop(context: Context) {
        runCatching { context.stopService(Intent(context, EtaKeepAliveService::class.java)) }
    }

    internal fun scheduleRestart(
        context: Context,
        delayMs: Long = RESTART_DELAY_MS,
        attempt: Int = 0,
    ) {
        val alarm = context.getSystemService(AlarmManager::class.java) ?: return
        val pending = PendingIntent.getBroadcast(
            context,
            NOTIFICATION_ID,
            Intent(context, KeepAliveRestartReceiver::class.java)
                .setAction(ACTION_RESTART)
                .putExtra(EXTRA_ATTEMPT, attempt),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val triggerAt = SystemClock.elapsedRealtime() + delayMs
        runCatching {
            // 有精确闹钟权限就精确投放；没有就退到 allow-while-idle，深度休眠下也能到点。
            val exact = runCatching { alarm.canScheduleExactAlarms() }.getOrDefault(false)
            if (exact) {
                alarm.setExactAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, triggerAt, pending)
            } else {
                alarm.setAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, triggerAt, pending)
            }
        }
    }
}

internal class EtaKeepAliveService : Service() {
    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        EtaKeepAlive.markRunning(true)
        val manager = getSystemService(NotificationManager::class.java)
        runCatching {
            manager?.createNotificationChannel(
                NotificationChannel(
                    EtaKeepAlive.CHANNEL,
                    getString(R.string.keep_alive_channel),
                    NotificationManager.IMPORTANCE_LOW,
                ).apply { setShowBadge(false) },
            )
        }
        runCatching {
            startForeground(
                EtaKeepAlive.NOTIFICATION_ID,
                buildNotification(),
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE,
            )
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (!EtaKeepAlive.isEnabled(applicationContext)) {
            stopSelf()
            return START_NOT_STICKY
        }
        return START_STICKY
    }

    override fun onDestroy() {
        EtaKeepAlive.markRunning(false)
        super.onDestroy()
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        if (EtaKeepAlive.isEnabled(applicationContext)) {
            // 先当场顶一次（进程还活着时即刻续上），再排 5 秒后补拉闹钟兜底。
            EtaKeepAlive.start(applicationContext)
            EtaKeepAlive.scheduleRestart(applicationContext)
        }
        super.onTaskRemoved(rootIntent)
    }

    private fun buildNotification(): Notification {
        val open = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        return Notification.Builder(this, EtaKeepAlive.CHANNEL)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(getString(R.string.keep_alive_notification_title))
            .setContentText(getString(R.string.keep_alive_notification_text))
            .setOngoing(true)
            .setContentIntent(open)
            .build()
    }
}

/** 开机 / 覆盖安装 / 被划掉后的补拉广播。 */
internal class KeepAliveRestartReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        if (action != EtaKeepAlive.ACTION_RESTART &&
            action != Intent.ACTION_BOOT_COMPLETED &&
            action != Intent.ACTION_MY_PACKAGE_REPLACED
        ) {
            return
        }
        if (!EtaKeepAlive.isEnabled(context)) return
        EtaKeepAlive.start(context)
        if (action == EtaKeepAlive.ACTION_RESTART) {
            // 重试阶梯：一次没拉起就 15 秒后再试，最多 2 次，避免被压住一次就永久掉线。
            val attempt = intent?.getIntExtra(EtaKeepAlive.EXTRA_ATTEMPT, 0) ?: 0
            if (attempt < EtaKeepAlive.MAX_RETRIES) {
                EtaKeepAlive.scheduleRestart(
                    context,
                    delayMs = EtaKeepAlive.RETRY_DELAY_MS,
                    attempt = attempt + 1,
                )
            }
        }
    }
}
