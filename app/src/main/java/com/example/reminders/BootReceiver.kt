package com.example.reminders

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.automation.BackgroundTaskScheduler
import com.example.data.local.AppDatabase
import com.example.data.repo.BackgroundTaskRepository
import com.example.data.repo.ReminderRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val appContext = context.applicationContext
                val db = AppDatabase.create(appContext)
                val repo = ReminderRepository(db.reminderDao())
                val scheduler = ReminderScheduler(appContext)
                val pending = repo.getPendingFuture()
                pending.forEach { scheduler.schedule(it) }

                val bgRepo = BackgroundTaskRepository(db.backgroundTaskDao())
                val bgScheduler = BackgroundTaskScheduler(appContext)
                bgScheduler.rescheduleAllEnabled(bgRepo.getAll())
            } finally {
                pendingResult.finish()
            }
        }
    }
}
