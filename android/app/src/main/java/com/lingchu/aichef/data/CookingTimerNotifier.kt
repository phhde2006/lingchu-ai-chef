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
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.lingchu.aichef.MainActivity
import com.lingchu.aichef.R
import kotlin.math.abs

/**
 * 烹饪步骤倒计时后台提醒：
 * - 运行中：发送带 Chronometer 实时倒数的常驻通知（锁屏/通知栏可直接查看剩余时间）
 * - 到点保活：通过 AlarmManager.setAndAllowWhileIdle 触发 BroadcastReceiver，即使 App 切后台或被回收也能响铃提醒
 */
object CookingTimerNotifier {
    private const val CHANNEL_ONGOING = "lingchu_timer_ongoing"
    private const val CHANNEL_DONE = "lingchu_timer_done"
    internal const val EXTRA_TIMER_KEY = "extra_timer_key"
    internal const val EXTRA_RECIPE_TITLE = "extra_recipe_title"
    internal const val EXTRA_STEP_TITLE = "extra_step_title"

    private fun notificationId(key: String, done: Boolean): Int {
        val base = 20_000 + abs(key.hashCode() % 10_000)
        return if (done) base + 10_000 else base
    }

    private fun requestCode(key: String): Int = 40_000 + abs(key.hashCode() % 10_000)

    fun hasNotificationPermission(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return true
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun ensureChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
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

    private fun contentPendingIntent(context: Context, key: String): PendingIntent {
        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        return PendingIntent.getActivity(
            context,
            requestCode(key),
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun alarmPendingIntent(
        context: Context,
        key: String,
        recipeTitle: String,
        stepTitle: String
    ): PendingIntent {
        val intent = Intent(context, CookingTimerAlarmReceiver::class.java).apply {
            putExtra(EXTRA_TIMER_KEY, key)
            putExtra(EXTRA_RECIPE_TITLE, recipeTitle)
            putExtra(EXTRA_STEP_TITLE, stepTitle)
        }
        return PendingIntent.getBroadcast(
            context,
            requestCode(key),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    fun schedule(
        context: Context,
        key: String,
        recipeTitle: String,
        stepTitle: String,
        remainingMillis: Long
    ) {
        if (remainingMillis <= 0L) return
        val appCtx = context.applicationContext
        runCatching {
            ensureChannels(appCtx)
            val triggerAtEpochMs = System.currentTimeMillis() + remainingMillis

            // 1. 注册后台到点提醒闹钟（setAndAllowWhileIdle 无需高危精确闹钟特殊权限）
            val am = appCtx.getSystemService(Context.ALARM_SERVICE) as? AlarmManager
            val pi = alarmPendingIntent(appCtx, key, recipeTitle, stepTitle)
            am?.cancel(pi)
            am?.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtEpochMs, pi)

            // 2. 展示常驻倒计时通知（锁屏/通知栏可实时看到剩余时间）
            if (!hasNotificationPermission(appCtx)) return@runCatching
            val title = if (stepTitle.isNotBlank()) "$recipeTitle · $stepTitle" else recipeTitle
            val notification = NotificationCompat.Builder(appCtx, CHANNEL_ONGOING)
                .setSmallIcon(R.mipmap.ic_launcher)
                .setContentTitle(title)
                .setContentText("灶台倒计时进行中，点按返回跟做")
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setShowWhen(true)
                .setWhen(triggerAtEpochMs)
                .setUsesChronometer(true)
                .setChronometerCountDown(true)
                .setCategory(NotificationCompat.CATEGORY_PROGRESS)
                .setContentIntent(contentPendingIntent(appCtx, key))
                .build()
            try {
                NotificationManagerCompat.from(appCtx).notify(notificationId(key, done = false), notification)
            } catch (_: SecurityException) {
                // 无通知权限时静默降级，不阻断应用内计时
            }
        }
    }

    fun cancel(context: Context, key: String, clearDoneNotification: Boolean = true) {
        val appCtx = context.applicationContext
        runCatching {
            val am = appCtx.getSystemService(Context.ALARM_SERVICE) as? AlarmManager
            val pi = alarmPendingIntent(appCtx, key, "", "")
            am?.cancel(pi)
            val nm = NotificationManagerCompat.from(appCtx)
            nm.cancel(notificationId(key, done = false))
            if (clearDoneNotification) {
                nm.cancel(notificationId(key, done = true))
            }
        }
    }

    fun notifyFinished(context: Context, key: String, recipeTitle: String, stepTitle: String) {
        val appCtx = context.applicationContext
        runCatching {
            ensureChannels(appCtx)
            val nm = NotificationManagerCompat.from(appCtx)
            nm.cancel(notificationId(key, done = false))
            if (!hasNotificationPermission(appCtx)) return@runCatching
            val title = if (stepTitle.isNotBlank()) "时间到：$recipeTitle · $stepTitle" else "时间到：$recipeTitle"
            val notification = NotificationCompat.Builder(appCtx, CHANNEL_DONE)
                .setSmallIcon(R.mipmap.ic_launcher)
                .setContentTitle(title)
                .setContentText("点击返回灵厨查看下一步")
                .setAutoCancel(true)
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setCategory(NotificationCompat.CATEGORY_ALARM)
                .setDefaults(NotificationCompat.DEFAULT_ALL)
                .setContentIntent(contentPendingIntent(appCtx, key))
                .build()
            try {
                nm.notify(notificationId(key, done = true), notification)
            } catch (_: SecurityException) {
                // 无通知权限时静默降级
            }
        }
    }
}

class CookingTimerAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val key = intent.getStringExtra(CookingTimerNotifier.EXTRA_TIMER_KEY) ?: return
        val recipeTitle = intent.getStringExtra(CookingTimerNotifier.EXTRA_RECIPE_TITLE).orEmpty().ifBlank { "灵厨跟做" }
        val stepTitle = intent.getStringExtra(CookingTimerNotifier.EXTRA_STEP_TITLE).orEmpty()
        CookingTimerNotifier.notifyFinished(context, key, recipeTitle, stepTitle)
    }
}
