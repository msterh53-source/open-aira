package com.example.automation

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.example.ai.NetworkChecker
import com.example.ai.UserKeyAiProvider
import com.example.ai.WebSearchService
import com.example.data.local.AppDatabase
import com.example.data.model.AppLanguage
import com.example.data.model.BackgroundTaskType
import com.example.data.model.ChatMessage
import com.example.data.model.MessageRole
import com.example.data.repo.ActivityLogRepository
import com.example.data.repo.BackgroundTaskRepository
import com.example.data.repo.ReminderRepository
import com.example.data.repo.SettingsRepository
import com.example.privacy.ApiKeyStore
import com.example.reminders.Notifications
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

class AiraWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val taskId = inputData.getLong(KEY_TASK_ID, 0L)
        val forceRun = inputData.getBoolean(KEY_FORCE_RUN, false)
        if (taskId <= 0L) return Result.failure()

        val db = AppDatabase.create(applicationContext)
        val taskRepo = BackgroundTaskRepository(db.backgroundTaskDao())
        val logRepo = ActivityLogRepository(db.activityLogDao())
        val reminderRepo = ReminderRepository(db.reminderDao())
        val settingsRepo = SettingsRepository(applicationContext)

        val task = taskRepo.getById(taskId) ?: return Result.success()
        if (!task.isEnabled && !forceRun) return Result.success()

        val settings = settingsRepo.getSnapshot()
        val lang = settings.language

        return try {
            when (task.taskType) {
                BackgroundTaskType.DAILY_BRIEFING,
                BackgroundTaskType.REMINDER_DIGEST -> {
                    val pending = reminderRepo.getAll().filter { !it.isCompleted }
                    val (pct, charging) = readBatterySnapshot()
                    val summary = TaskScheduleHelper.buildOfflineBriefing(
                        language = lang,
                        pendingReminders = pending,
                        batteryPercent = pct,
                        isCharging = charging
                    )
                    Notifications.showReminderNotification(
                        context = applicationContext,
                        reminderId = 20_000L + (task.id % 10_000L),
                        title = task.title,
                        notes = summary,
                        attachMarkDoneAction = false
                    )
                    taskRepo.recordRun(task.id, "SUCCESS", summary)
                    logRepo.log(
                        agentName = "Background Worker",
                        actionName = task.taskType.wireName,
                        status = "SUCCESS",
                        details = "${task.title}: ${summary.take(120)}"
                    )
                    Result.success()
                }

                BackgroundTaskType.AI_TOPIC_CHECK -> {
                    val networkChecker = NetworkChecker(applicationContext)
                    if (settings.offlineOnlyMode || !networkChecker.isOnline()) {
                        val reason = if (lang == AppLanguage.URDU) {
                            "آف لائن یا نیٹ ورک بند ہونے کی وجہ سے عارضی طور پر روکا گیا۔"
                        } else {
                            "Skipped because device is offline or Offline-Only Mode is active."
                        }
                        taskRepo.recordRun(task.id, "SKIPPED", reason)
                        logRepo.log("Background Worker", task.taskType.wireName, "SKIPPED", "${task.title}: $reason")
                        return Result.success()
                    }

                    val httpClient = OkHttpClient.Builder()
                        .connectTimeout(20, TimeUnit.SECONDS)
                        .readTimeout(45, TimeUnit.SECONDS)
                        .build()
                    val keyStore = ApiKeyStore(applicationContext)
                    val aiProvider = UserKeyAiProvider(keyStore, httpClient)
                    if (!aiProvider.isConfiguredFor(settings)) {
                        val reason = if (lang == AppLanguage.URDU) {
                            "کوئی AI API Key محفوظ نہیں — سیٹنگز میں کلید لگائیں۔"
                        } else {
                            "Skipped: no AI API key saved in Settings."
                        }
                        taskRepo.recordRun(task.id, "SKIPPED", reason)
                        logRepo.log("Background Worker", task.taskType.wireName, "SKIPPED", "${task.title}: $reason")
                        return Result.success()
                    }

                    val topic = task.promptOrTopic.trim().ifBlank { task.title }
                    val webService = WebSearchService(keyStore, httpClient)
                    val webContext = webService.search(topic).fold(
                        onSuccess = { webService.formatForPrompt(it) },
                        onFailure = { "" }
                    )

                    val prompt = buildString {
                        appendLine("Topic: $topic")
                        if (webContext.isNotBlank()) {
                            appendLine("Verified Web Search Findings:")
                            appendLine(webContext)
                        }
                        appendLine(
                            if (lang == AppLanguage.URDU) {
                                "صارف کے لیے اس موضوع کا 2 سے 3 سطروں میں مختصر، سچا اور واضح خلاصہ اردو میں لکھیں۔"
                            } else {
                                "Write a concise 2-3 sentence notification summary of these verified findings."
                            }
                        )
                    }

                    val aiResult = aiProvider.chat(
                        history = listOf(ChatMessage(role = MessageRole.USER, text = prompt)),
                        systemPrompt = "You are AIRA background digest agent. Be concise and accurate.",
                        settings = settings
                    )

                    aiResult.fold(
                        onSuccess = { reply ->
                            val cleanReply = reply.trim().take(280)
                            Notifications.showReminderNotification(
                                context = applicationContext,
                                reminderId = 20_000L + (task.id % 10_000L),
                                title = task.title,
                                notes = cleanReply,
                                attachMarkDoneAction = false
                            )
                            taskRepo.recordRun(task.id, "SUCCESS", cleanReply)
                            logRepo.log(
                                agentName = "Background Worker",
                                actionName = task.taskType.wireName,
                                status = "SUCCESS",
                                details = "${task.title}: ${cleanReply.take(120)}"
                            )
                            Result.success()
                        },
                        onFailure = { err ->
                            val errMsg = err.message.orEmpty().take(160)
                            taskRepo.recordRun(task.id, "ERROR", errMsg)
                            logRepo.log(
                                agentName = "Background Worker",
                                actionName = task.taskType.wireName,
                                status = "ERROR",
                                details = "${task.title}: $errMsg"
                            )
                            Result.success()
                        }
                    )
                }
            }
        } catch (t: Throwable) {
            val errMsg = t.message.orEmpty().ifBlank { t::class.simpleName.orEmpty() }
            taskRepo.recordRun(task.id, "ERROR", errMsg)
            logRepo.log("Background Worker", "worker_crash", "ERROR", "${task.title}: $errMsg")
            Result.failure()
        }
    }

    private fun readBatterySnapshot(): Pair<Int, Boolean> {
        val batteryIntent = applicationContext.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = batteryIntent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = batteryIntent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val pct = if (level >= 0 && scale > 0) (level * 100) / scale else -1
        val status = batteryIntent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val charging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
            status == BatteryManager.BATTERY_STATUS_FULL
        return pct to charging
    }

    companion object {
        const val KEY_TASK_ID = "task_id"
        const val KEY_FORCE_RUN = "force_run"
    }
}
