package com.lingchu.aichef.data

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.SystemClock
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.lingchu.aichef.MainActivity
import com.lingchu.aichef.R

/** 计时页只显示当前步骤实际可用的提醒能力。 */
enum class TimerReminder {
    IN_APP, NOTIFICATIONS_OFF, APPROXIMATE, EXACT, FINISH_ONLY
}

/** 通知折叠后先看见步骤名，能区分同一道菜同时运行的几步。 */
internal fun timerLabel(recipeTitle: String, stepTitle: String) =
    if (stepTitle.isBlank()) recipeTitle else "$stepTitle · $recipeTitle"

/** 持久化的截止时间同时用作本轮计时的标识。前台和广播在同一主线程竞争一次提醒。 */
object CookingTimerNotifier {
    private const val CHANNEL_ONGOING = "lingchu_timer_ongoing"
    private const val CHANNEL_DONE = "lingchu_timer_done"
    private const val ONGOING = 1
    private const val DONE = 2
    private const val REQUESTED = "requested_notifications"
    private const val EXTRA_DEADLINE = "elapsed_deadline"
    private const val EXTRA_RECIPE_TITLE = "extra_recipe_title"
    private const val EXTRA_STEP_TITLE = "extra_step_title"
    private const val ACTION_OPEN = "com.lingchu.aichef.OPEN_TIMER"

    private fun reminders(context: Context) =
        context.getSharedPreferences("cooking_reminders", Context.MODE_PRIVATE)

    fun shouldRequestNotifications(context: Context): Boolean =
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
                PackageManager.PERMISSION_GRANTED && !reminders(context).getBoolean(REQUESTED, false)

    fun markPermissionRequested(context: Context) {
        reminders(context).edit().putBoolean(REQUESTED, true).apply()
    }

    fun settingsIntent(context: Context, reminder: TimerReminder): Intent =
        if (reminder == TimerReminder.APPROXIMATE && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:" + context.packageName))
        } else {
            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
        }

    private fun available(context: Context, channel: String): Boolean {
        val manager = context.getSystemService(NotificationManager::class.java)
        return manager.areNotificationsEnabled() &&
            manager.getNotificationChannel(channel)?.importance != NotificationManager.IMPORTANCE_NONE
    }

    private fun ensureChannels(context: Context) {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return

        val ongoing = NotificationChannel(
            CHANNEL_ONGOING,
            "烹饪倒计时进行中",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "跟做计时进行时在通知栏显示剩余时间"
            setSound(null, null)
            enableVibration(false)
        }

        val alarmSound = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
        val audioAttrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ALARM)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()
        val done = NotificationChannel(
            CHANNEL_DONE,
            "烹饪倒计时到点提醒",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "灶台倒计时结束时响铃与震动提醒"
            enableVibration(true)
            vibrationPattern = longArrayOf(0, 350, 150, 350, 150, 400)
            setSound(alarmSound, audioAttrs)
        }

        nm.createNotificationChannel(ongoing)
        nm.createNotificationChannel(done)
    }

    // 不同菜谱的计时不能共用只按哈希取余的 PendingIntent 或通知编号。
    private fun timerUri(key: String): Uri = Uri.Builder().scheme("lingchu").authority("timer")
        .appendPath(key).build()

    fun openedTimer(intent: Intent): String? =
        intent.data?.takeIf { intent.action == ACTION_OPEN && it.scheme == "lingchu" && it.host == "timer" }
            ?.lastPathSegment

    private fun contentPendingIntent(context: Context, key: String): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            action = ACTION_OPEN
            data = timerUri(key)
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        return PendingIntent.getActivity(context, 0, intent, PendingIntent.FLAG_IMMUTABLE)
    }

    private fun alarmIntent(context: Context, key: String) =
        Intent(context, CookingTimerAlarmReceiver::class.java).setData(timerUri(key))

    private fun removeAlarm(context: Context, key: String) {
        val pi = PendingIntent.getBroadcast(context, 0, alarmIntent(context, key),
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE) ?: return
        context.getSystemService(AlarmManager::class.java).cancel(pi)
        pi.cancel()
    }

    private fun arm(manager: AlarmManager, deadlineMs: Long, alarm: PendingIntent): TimerReminder {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S || manager.canScheduleExactAlarms()) {
            try {
                manager.setExactAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, deadlineMs, alarm)
                return TimerReminder.EXACT
            } catch (_: SecurityException) {
                // 用户可能刚从系统设置撤回权限，仍保留普通后台提醒。
            }
        }
        manager.setAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, deadlineMs, alarm)
        return TimerReminder.APPROXIMATE
    }

    /** 传入和应用内计时完全相同的开机时间截止点，授权、切换时区都不会重启计时。 */
    fun schedule(
        context: Context, key: String, recipeTitle: String, stepTitle: String, deadlineMs: Long
    ): TimerReminder {
        val ctx = context.applicationContext
        if (deadlineMs <= SystemClock.elapsedRealtime()) return TimerReminder.IN_APP
        val prefs = reminders(ctx)
        val fresh = prefs.getLong(key, 0L) != deadlineMs
        if (fresh) prefs.edit().putLong(key, deadlineMs).apply()
        return try {
            ensureChannels(ctx)
            val nm = NotificationManagerCompat.from(ctx)
            if (fresh) nm.cancel(key, DONE)
            if (!available(ctx, CHANNEL_DONE)) {
                removeAlarm(ctx, key)
                nm.cancel(key, ONGOING)
                return TimerReminder.NOTIFICATIONS_OFF
            }
            val intent = alarmIntent(ctx, key)
                .putExtra(EXTRA_DEADLINE, deadlineMs)
                .putExtra(EXTRA_RECIPE_TITLE, recipeTitle)
                .putExtra(EXTRA_STEP_TITLE, stepTitle)
            val alarm = PendingIntent.getBroadcast(ctx, 0, intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            val precision = arm(ctx.getSystemService(AlarmManager::class.java), deadlineMs, alarm)
            if (!available(ctx, CHANNEL_ONGOING)) {
                return if (precision == TimerReminder.EXACT) TimerReminder.FINISH_ONLY else precision
            }
            val title = timerLabel(recipeTitle, stepTitle)
            val notification = NotificationCompat.Builder(ctx, CHANNEL_ONGOING)
                .setSmallIcon(R.drawable.ic_cooking_timer)
                .setContentTitle(title)
                .setContentText("灶台倒计时进行中，点按返回跟做")
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setShowWhen(true)
                .setWhen(System.currentTimeMillis() + (deadlineMs - SystemClock.elapsedRealtime()))
                .setUsesChronometer(true)
                .setChronometerCountDown(true)
                .setCategory(NotificationCompat.CATEGORY_PROGRESS)
                .setContentIntent(contentPendingIntent(ctx, key))
                .build()
            nm.notify(key, ONGOING, notification)
            precision
        } catch (_: SecurityException) {
            TimerReminder.NOTIFICATIONS_OFF
        } catch (_: RuntimeException) {
            TimerReminder.IN_APP
        }
    }

    fun cancel(context: Context, key: String) {
        val ctx = context.applicationContext
        reminders(ctx).edit().remove(key).apply()
        runCatching { removeAlarm(ctx, key) }
        val nm = NotificationManagerCompat.from(ctx)
        nm.cancel(key, ONGOING)
        nm.cancel(key, DONE)
    }

    /** 仅当本轮确已到点且无法发系统通知时，返回 true 供前台播放原有应用内提示。 */
    fun finish(context: Context, key: String, deadlineMs: Long, recipeTitle: String, stepTitle: String): Boolean {
        val ctx = context.applicationContext
        val prefs = reminders(ctx)
        if (deadlineMs <= 0 || prefs.getLong(key, 0L) != deadlineMs ||
            SystemClock.elapsedRealtime() < deadlineMs) return false
        prefs.edit().remove(key).apply()
        runCatching { removeAlarm(ctx, key) }
        return try {
            ensureChannels(ctx)
            val nm = NotificationManagerCompat.from(ctx)
            nm.cancel(key, ONGOING)
            if (!available(ctx, CHANNEL_DONE)) return true
            val title = "时间到：${timerLabel(recipeTitle, stepTitle)}"
            val notification = NotificationCompat.Builder(ctx, CHANNEL_DONE)
                .setSmallIcon(R.drawable.ic_cooking_timer)
                .setContentTitle(title)
                .setContentText("点按返回本步")
                .setAutoCancel(true)
                .setCategory(NotificationCompat.CATEGORY_ALARM)
                .setContentIntent(contentPendingIntent(ctx, key))
                .build()
            nm.notify(key, DONE, notification)
            false
        } catch (_: SecurityException) {
            true
        } catch (_: RuntimeException) {
            true
        }
    }

    internal fun onAlarm(context: Context, intent: Intent) {
        val key = intent.data?.lastPathSegment ?: return
        finish(context, key, intent.getLongExtra(EXTRA_DEADLINE, 0L),
            intent.getStringExtra(EXTRA_RECIPE_TITLE).orEmpty().ifBlank { "灵厨跟做" },
            intent.getStringExtra(EXTRA_STEP_TITLE).orEmpty())
    }
}

class CookingTimerAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        CookingTimerNotifier.onAlarm(context, intent)
    }
}
