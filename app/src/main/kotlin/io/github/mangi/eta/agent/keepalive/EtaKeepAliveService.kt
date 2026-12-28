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
        return runCatching {
            val process = io.github.mangi.eta.agent.device.RootSu
                .process("dumpsys deviceidle whitelist +${context.packageName}")
                .start()
            process.waitFor(5, java.util.concurrent.TimeUnit.SECONDS)
            process.exitValue() == 0
        }.getOrDefault(false)
    }

    fun stop(context: Context) {
        runCatching { context.stopService(Intent(context, EtaKeepAliveService::class.java)) }
    }

    internal fun scheduleRestart(context: Context) {
        val alarm = context.getSystemService(AlarmManager::class.java) ?: return
        val pending = PendingIntent.getBroadcast(
            context,
            NOTIFICATION_ID,
            Intent(context, KeepAliveRestartReceiver::class.java).setAction(ACTION_RESTART),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        runCatching {
            alarm.set(AlarmManager.ELAPSED_REALTIME_WAKEUP, SystemClock.elapsedRealtime() + 5_000L, pending)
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
        if (EtaKeepAlive.isEnabled(context)) EtaKeepAlive.start(context)
    }
}
