package com.auratask.app

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat

object Reminders {
    private const val CHANNEL_ID = "auratask_reminders"
    const val EXTRA_TASK_ID = "task_id"
    const val EXTRA_TITLE = "task_title"
    const val EXTRA_LANG = "lang"

    fun ensureChannel(context: Context, isPersian: Boolean) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val name = if (isPersian) "یادآوری‌های آوراتسک" else "AuraTask reminders"
            val channel = NotificationChannel(CHANNEL_ID, name, NotificationManager.IMPORTANCE_HIGH).apply {
                description = if (isPersian) "اعلان سررسید کارها" else "Task due-time notifications"
                enableVibration(true)
            }
            nm.createNotificationChannel(channel)
        }
    }

    fun canExact(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            am.canScheduleExactAlarms()
        } else {
            true
        }
    }

    private fun pendingIntent(context: Context, taskId: Long, title: String, lang: String): PendingIntent {
        val intent = Intent(context, ReminderReceiver::class.java).apply {
            putExtra(EXTRA_TASK_ID, taskId)
            putExtra(EXTRA_TITLE, title)
            putExtra(EXTRA_LANG, lang)
        }
        val reqCode = (taskId xor (taskId ushr 32)).toInt()
        return PendingIntent.getBroadcast(
            context,
            reqCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    fun schedule(context: Context, task: TaskItem, lang: String) {
        val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val pi = pendingIntent(context, task.id, task.title, lang)
        if (task.completed || task.dueMillis <= System.currentTimeMillis()) {
            am.cancel(pi)
            return
        }
        ensureChannel(context, lang != "en")
        runCatching {
            if (canExact(context)) {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, task.dueMillis, pi)
            } else {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, task.dueMillis, pi)
            }
        }
    }

    fun cancel(context: Context, taskId: Long) {
        val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        am.cancel(pendingIntent(context, taskId, "", "fa"))
    }

    fun scheduleAll(context: Context, data: AppData) {
        data.tasks.forEach { task ->
            if (!task.completed && task.dueMillis > System.currentTimeMillis()) {
                schedule(context, task, data.language)
            } else {
                cancel(context, task.id)
            }
        }
    }
}

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val taskId = intent.getLongExtra(Reminders.EXTRA_TASK_ID, 0L)
        val title = intent.getStringExtra(Reminders.EXTRA_TITLE).orEmpty()
        val lang = intent.getStringExtra(Reminders.EXTRA_LANG) ?: "fa"
        if (title.isBlank()) return
        val isFa = lang != "en"
        Reminders.ensureChannel(context, isFa)

        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pi = PendingIntent.getActivity(
            context,
            taskId.toInt(),
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val notif = NotificationCompat.Builder(context, "auratask_reminders")
            .setSmallIcon(R.drawable.ic_stat_aura)
            .setContentTitle(if (isFa) "یادآوری آوراتسک" else "AuraTask reminder")
            .setContentText(title)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pi)
            .build()

        runCatching {
            NotificationManagerCompat.from(context).notify((taskId and 0x7FFFFFFFL).toInt(), notif)
        }
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        if (action == Intent.ACTION_BOOT_COMPLETED ||
            action == Intent.ACTION_MY_PACKAGE_REPLACED ||
            action == Intent.ACTION_TIME_CHANGED ||
            action == Intent.ACTION_TIMEZONE_CHANGED
        ) {
            val data = Store.load(context)
            Reminders.scheduleAll(context, data)
        }
    }
}
