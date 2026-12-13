package com.example.reminders

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.example.data.model.Reminder

class ReminderScheduler(private val context: Context) {
    private val alarmManager: AlarmManager?
        get() = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager

    fun canScheduleExactAlarms(): Boolean {
        val mgr = alarmManager ?: return false
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            mgr.canScheduleExactAlarms()
        } else {
            true
        }
    }

    fun schedule(reminder: Reminder) {
        if (reminder.isCompleted || reminder.triggerAtMillis <= System.currentTimeMillis()) return
        val mgr = alarmManager ?: return
        val pendingIntent = buildPendingIntent(reminder.id, reminder.title, reminder.notes)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !mgr.canScheduleExactAlarms()) {
            mgr.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, reminder.triggerAtMillis, pendingIntent)
        } else {
            try {
                mgr.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, reminder.triggerAtMillis, pendingIntent)
            } catch (_: SecurityException) {
                mgr.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, reminder.triggerAtMillis, pendingIntent)
            }
        }
    }

    fun cancel(reminderId: Long) {
        val mgr = alarmManager ?: return
        val pendingIntent = buildPendingIntent(reminderId, "", "")
        mgr.cancel(pendingIntent)
        pendingIntent.cancel()
    }

    private fun buildPendingIntent(reminderId: Long, title: String, notes: String): PendingIntent {
        val intent = Intent(context, ReminderReceiver::class.java).apply {
            action = ACTION_TRIGGER_REMINDER
            putExtra(EXTRA_REMINDER_ID, reminderId)
            putExtra(EXTRA_REMINDER_TITLE, title)
            putExtra(EXTRA_REMINDER_NOTES, notes)
        }
        return PendingIntent.getBroadcast(
            context,
            reminderId.toInt(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    companion object {
        const val ACTION_TRIGGER_REMINDER = "com.example.jarvis.ACTION_TRIGGER_REMINDER"
        const val EXTRA_REMINDER_ID = "extra_reminder_id"
        const val EXTRA_REMINDER_TITLE = "extra_reminder_title"
        const val EXTRA_REMINDER_NOTES = "extra_reminder_notes"
    }
}
