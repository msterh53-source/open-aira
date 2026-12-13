package com.example.automation

import android.content.Context
import androidx.work.Configuration
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.example.data.model.BackgroundTaskItem
import com.example.data.model.BackgroundTaskType
import java.util.concurrent.TimeUnit

class BackgroundTaskScheduler(context: Context) {
    private val appContext = context.applicationContext

    private fun workManager(): WorkManager? = runCatching {
        if (!WorkManager.isInitialized()) {
            WorkManager.initialize(appContext, Configuration.Builder().build())
        }
        WorkManager.getInstance(appContext)
    }.getOrNull()

    fun scheduleOrCancel(task: BackgroundTaskItem) {
        val wm = workManager() ?: return
        val workName = TaskScheduleHelper.uniqueWorkName(task.id)
        if (!task.isEnabled || task.id <= 0L) {
            runCatching { wm.cancelUniqueWork(workName) }
            return
        }

        val needsNetwork = task.requiresNetwork || task.taskType == BackgroundTaskType.AI_TOPIC_CHECK
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(if (needsNetwork) NetworkType.CONNECTED else NetworkType.NOT_REQUIRED)
            .setRequiresBatteryNotLow(true)
            .build()

        val data = workDataOf(
            AiraWorker.KEY_TASK_ID to task.id,
            AiraWorker.KEY_FORCE_RUN to false
        )

        if (task.intervalMinutes <= 0L) {
            val request = OneTimeWorkRequestBuilder<AiraWorker>()
                .setConstraints(constraints)
                .setInputData(data)
                .build()
            runCatching { wm.enqueueUniqueWork(workName, ExistingWorkPolicy.REPLACE, request) }
        } else {
            val interval = TaskScheduleHelper.clampPeriodicMinutes(task.intervalMinutes)
            val request = PeriodicWorkRequestBuilder<AiraWorker>(interval, TimeUnit.MINUTES)
                .setConstraints(constraints)
                .setInputData(data)
                .build()
            runCatching {
                wm.enqueueUniquePeriodicWork(
                    workName,
                    ExistingPeriodicWorkPolicy.UPDATE,
                    request
                )
            }
        }
    }

    fun runNow(taskId: Long) {
        if (taskId <= 0L) return
        val wm = workManager() ?: return
        val request = OneTimeWorkRequestBuilder<AiraWorker>()
            .setInputData(
                workDataOf(
                    AiraWorker.KEY_TASK_ID to taskId,
                    AiraWorker.KEY_FORCE_RUN to true
                )
            )
            .build()
        runCatching { wm.enqueueUniqueWork("aira_run_now_$taskId", ExistingWorkPolicy.REPLACE, request) }
    }

    fun cancel(taskId: Long) {
        if (taskId <= 0L) return
        runCatching { workManager()?.cancelUniqueWork(TaskScheduleHelper.uniqueWorkName(taskId)) }
    }

    fun rescheduleAllEnabled(tasks: List<BackgroundTaskItem>) {
        tasks.forEach { scheduleOrCancel(it) }
    }
}
