package com.example.reminders

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationManagerCompat
import com.example.data.local.AppDatabase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            ReminderScheduler.ACTION_TRIGGER_REMINDER -> {
                val id = intent.getLongExtra(ReminderScheduler.EXTRA_REMINDER_ID, 0L)
                val title = intent.getStringExtra(ReminderScheduler.EXTRA_REMINDER_TITLE).orEmpty()
                val notes = intent.getStringExtra(ReminderScheduler.EXTRA_REMINDER_NOTES).orEmpty()
                if (title.isNotBlank()) {
                    Notifications.showReminderNotification(context, id, title, notes)
                }
            }
            ACTION_MARK_DONE -> {
                val id = intent.getLongExtra(ReminderScheduler.EXTRA_REMINDER_ID, 0L)
                if (id > 0L) {
                    runCatching { NotificationManagerCompat.from(context).cancel(id.toInt()) }
                    val pendingResult = goAsync()
                    CoroutineScope(Dispatchers.IO).launch {
                        try {
                            runCatching {
                                val dao = AppDatabase.create(context.applicationContext).reminderDao()
                                val existing = dao.getById(id)
                                if (existing != null && !existing.isCompleted) {
                                    dao.update(existing.copy(isCompleted = true))
                                }
                            }
                        } finally {
                            pendingResult.finish()
                        }
                    }
                }
            }
        }
    }

    companion object {
        const val ACTION_MARK_DONE = "com.example.jarvis.ACTION_MARK_DONE"
    }
}
