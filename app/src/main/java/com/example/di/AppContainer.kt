package com.example.di

import android.content.Context
import com.example.ai.AiRepository
import com.example.ai.ImageGenService
import com.example.ai.JarvisAgentEngine
import com.example.ai.McpClient
import com.example.ai.NetworkChecker
import com.example.ai.OfflineCommandEngine
import com.example.ai.UserKeyAiProvider
import com.example.ai.WebSearchService
import com.example.automation.BackgroundTaskScheduler
import com.example.data.local.AppDatabase
import com.example.data.repo.ActivityLogRepository
import com.example.data.repo.BackgroundTaskRepository
import com.example.data.repo.ChatRepository
import com.example.data.repo.MemoryRepository
import com.example.data.repo.ReminderRepository
import com.example.data.repo.SafeFolderRepository
import com.example.data.repo.SettingsRepository
import com.example.data.repo.SkillRepository
import com.example.files.SafeFileManager
import com.example.privacy.ApiKeyStore
import com.example.reminders.ReminderScheduler
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

class AppContainer(context: Context) {
    private val appContext = context.applicationContext
    private val database: AppDatabase = AppDatabase.create(appContext)

    val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()

    val settingsRepository = SettingsRepository(appContext)
    val chatRepository = ChatRepository(database.chatDao())
    val memoryRepository = MemoryRepository(database.memoryDao())
    val skillRepository = SkillRepository(database.skillDao())
    val reminderRepository = ReminderRepository(database.reminderDao())
    val activityLogRepository = ActivityLogRepository(database.activityLogDao())
    val safeFolderRepository = SafeFolderRepository(database.safeFolderDao())
    val backgroundTaskRepository = BackgroundTaskRepository(database.backgroundTaskDao())
    val safeFileManager = SafeFileManager(appContext)
    val backgroundTaskScheduler = BackgroundTaskScheduler(appContext)
    val reminderScheduler = ReminderScheduler(appContext)
    val networkChecker = NetworkChecker(appContext)
    val apiKeyStore = ApiKeyStore(appContext)
    val aiProvider = UserKeyAiProvider(apiKeyStore, httpClient)
    val aiRepository = AiRepository(aiProvider)
    val webSearchService = WebSearchService(apiKeyStore, httpClient)
    val mcpClient = McpClient(apiKeyStore, httpClient)
    val imageGenService = ImageGenService(appContext, apiKeyStore, httpClient)
    val offlineCommandEngine = OfflineCommandEngine(
        context = appContext,
        memoryRepository = memoryRepository,
        skillRepository = skillRepository,
        reminderRepository = reminderRepository,
        reminderScheduler = reminderScheduler,
        activityLogRepository = activityLogRepository,
        safeFolderRepository = safeFolderRepository,
        backgroundTaskRepository = backgroundTaskRepository
    )
    val jarvisAgentEngine = JarvisAgentEngine(
        context = appContext,
        aiRepository = aiRepository,
        webSearchService = webSearchService,
        memoryRepository = memoryRepository,
        skillRepository = skillRepository,
        reminderRepository = reminderRepository,
        reminderScheduler = reminderScheduler,
        mcpClient = mcpClient,
        imageGenService = imageGenService,
        activityLogRepository = activityLogRepository,
        safeFileManager = safeFileManager,
        safeFolderRepository = safeFolderRepository,
        backgroundTaskRepository = backgroundTaskRepository,
        backgroundTaskScheduler = backgroundTaskScheduler
    )
}
