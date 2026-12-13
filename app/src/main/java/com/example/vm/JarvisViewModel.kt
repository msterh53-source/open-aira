package com.example.vm

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.ai.AiErrorKind
import com.example.ai.ErrorMessages
import com.example.ai.OfflineCommandEngine
import com.example.data.model.ActiveBrainPreference
import com.example.data.model.ActivityLogItem
import com.example.data.model.AppLanguage
import com.example.data.model.AppSettings
import com.example.data.model.BackgroundTaskItem
import com.example.data.model.BackupProviderPreset
import com.example.data.model.ChatMessage
import com.example.data.model.ImageGenPreset
import com.example.data.model.McpToolInfo
import com.example.data.model.MemoryItem
import com.example.data.model.MessageRole
import com.example.data.model.ParsedAction
import com.example.data.model.Reminder
import com.example.data.model.SafeActionType
import com.example.data.model.SafeFolderItem
import com.example.data.model.Skill
import com.example.data.model.ThemeMode
import com.example.data.model.VoiceProviderPreset
import com.example.di.AppContainer
import com.example.files.SafeFileManager
import com.example.privacy.ApiKeySlot
import com.example.privacy.AttachedImage
import com.example.privacy.DataExport
import com.example.skills.ActionParser
import com.example.skills.SkillMarkdownParser
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class JarvisViewModel(val container: AppContainer) : ViewModel() {

    val settings: StateFlow<AppSettings> = container.settingsRepository.settingsFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, AppSettings())

    val messages: StateFlow<List<ChatMessage>> = container.chatRepository.messagesFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val memories: StateFlow<List<MemoryItem>> = container.memoryRepository.memoriesFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val skills: StateFlow<List<Skill>> = container.skillRepository.skillsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val reminders: StateFlow<List<Reminder>> = container.reminderRepository.remindersFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val activityLogs: StateFlow<List<ActivityLogItem>> = container.activityLogRepository.logsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val safeFolders: StateFlow<List<SafeFolderItem>> = container.safeFolderRepository.foldersFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val backgroundTasks: StateFlow<List<BackgroundTaskItem>> = container.backgroundTaskRepository.tasksFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _draftText = MutableStateFlow("")
    val draftText: StateFlow<String> = _draftText.asStateFlow()

    private val _attachedImage = MutableStateFlow<AttachedImage?>(null)
    val attachedImage: StateFlow<AttachedImage?> = _attachedImage.asStateFlow()

    private val _isGenerating = MutableStateFlow(false)
    val isGenerating: StateFlow<Boolean> = _isGenerating.asStateFlow()

    private val _agentStatus = MutableStateFlow<String?>(null)
    val agentStatus: StateFlow<String?> = _agentStatus.asStateFlow()

    private val _prefilledReminderTitle = MutableStateFlow<String?>(null)
    val prefilledReminderTitle: StateFlow<String?> = _prefilledReminderTitle.asStateFlow()

    private val _latestSpokenReply = MutableStateFlow<Pair<Long, String>?>(null)
    val latestSpokenReply: StateFlow<Pair<Long, String>?> = _latestSpokenReply.asStateFlow()

    private val _keyPreviews = MutableStateFlow(readKeyPreviews())
    val keyPreviews: StateFlow<Map<ApiKeySlot, String?>> = _keyPreviews.asStateFlow()

    private val _mcpTools = MutableStateFlow<List<McpToolInfo>>(emptyList())
    val mcpTools: StateFlow<List<McpToolInfo>> = _mcpTools.asStateFlow()

    val isAiConfigured: StateFlow<Boolean> = combine(_keyPreviews, settings) { map, currentSettings ->
        val customEndpointReady = currentSettings.activeBrain == ActiveBrainPreference.BACKUP_ONLY &&
            currentSettings.backupProvider == BackupProviderPreset.CUSTOM &&
            currentSettings.customEndpointUrl.startsWith("http")
        !map[ApiKeySlot.GEMINI].isNullOrBlank() ||
            !map[ApiKeySlot.BACKUP_LLM].isNullOrBlank() ||
            customEndpointReady
    }.stateIn(viewModelScope, SharingStarted.Eagerly, container.apiKeyStore.hasAnyAiKey())

    private var activeGenerationJob: Job? = null

    init {
        viewModelScope.launch {
            container.skillRepository.ensureBuiltInsSeeded()
            val url = container.settingsRepository.getSnapshot().mcpServerUrl
            if (url.isNotBlank() && container.networkChecker.isOnline()) {
                container.mcpClient.discoverTools(url).onSuccess { _mcpTools.value = it }
            }
        }
    }

    private fun readKeyPreviews(): Map<ApiKeySlot, String?> =
        ApiKeySlot.entries.associateWith { slot -> container.apiKeyStore.maskedPreview(slot) }

    private fun refreshKeyPreviews() {
        _keyPreviews.value = readKeyPreviews()
    }

    fun updateDraftText(value: String) {
        _draftText.value = value
    }

    fun attachImage(image: AttachedImage?) {
        _attachedImage.value = image
    }

    fun consumePrefilledReminderTitle() {
        _prefilledReminderTitle.value = null
    }

    fun requestReminderWithTitle(title: String) {
        _prefilledReminderTitle.value = title
    }

    fun setLanguage(language: AppLanguage) {
        viewModelScope.launch {
            container.settingsRepository.setLanguage(language)
        }
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch {
            container.settingsRepository.setThemeMode(mode)
        }
    }

    fun setTtsAutoSpeak(enabled: Boolean) {
        viewModelScope.launch {
            container.settingsRepository.setTtsAutoSpeak(enabled)
        }
    }

    fun setOfflineOnlyMode(enabled: Boolean) {
        viewModelScope.launch {
            container.settingsRepository.setOfflineOnlyMode(enabled)
        }
    }

    fun setReduceAnimations(enabled: Boolean) {
        viewModelScope.launch {
            container.settingsRepository.setReduceAnimations(enabled)
        }
    }

    fun setGeminiModel(model: String) {
        viewModelScope.launch {
            container.settingsRepository.setGeminiModel(model)
        }
    }

    fun setBackupProvider(preset: BackupProviderPreset) {
        viewModelScope.launch {
            container.settingsRepository.setBackupProvider(preset)
        }
    }

    fun setBackupModel(model: String) {
        viewModelScope.launch {
            container.settingsRepository.setBackupModel(model)
        }
    }

    fun setCustomEndpointUrl(url: String) {
        viewModelScope.launch {
            container.settingsRepository.setCustomEndpointUrl(url)
        }
    }

    fun setActiveBrain(brain: ActiveBrainPreference) {
        viewModelScope.launch {
            container.settingsRepository.setActiveBrain(brain)
        }
    }

    fun setVoiceProvider(preset: VoiceProviderPreset) {
        viewModelScope.launch {
            container.settingsRepository.setVoiceProvider(preset)
        }
    }

    fun setVoiceEndpointUrl(url: String) {
        viewModelScope.launch {
            container.settingsRepository.setVoiceEndpointUrl(url)
        }
    }

    fun setElevenLabsVoiceId(voiceId: String) {
        viewModelScope.launch {
            container.settingsRepository.setElevenLabsVoiceId(voiceId)
        }
    }

    fun setImageGenProvider(preset: ImageGenPreset) {
        viewModelScope.launch {
            container.settingsRepository.setImageGenProvider(preset)
        }
    }

    fun setImageGenModel(model: String) {
        viewModelScope.launch {
            container.settingsRepository.setImageGenModel(model)
        }
    }

    fun setImageGenEndpointUrl(url: String) {
        viewModelScope.launch {
            container.settingsRepository.setImageGenEndpointUrl(url)
        }
    }

    fun saveApiKey(slot: ApiKeySlot, rawKey: String) {
        container.apiKeyStore.saveKey(slot, rawKey)
        refreshKeyPreviews()
    }

    fun deleteApiKey(slot: ApiKeySlot) {
        container.apiKeyStore.deleteKey(slot)
        refreshKeyPreviews()
    }

    fun deleteAllApiKeys() {
        container.apiKeyStore.deleteAllKeys()
        refreshKeyPreviews()
    }

    fun setMcpServerUrl(url: String) {
        viewModelScope.launch {
            container.settingsRepository.setMcpServerUrl(url)
            if (url.isBlank()) _mcpTools.value = emptyList()
        }
    }

    suspend fun testMcpConnection(serverUrl: String, bearerToken: String): Result<List<McpToolInfo>> {
        val cleanUrl = serverUrl.trim()
        container.settingsRepository.setMcpServerUrl(cleanUrl)
        val cleanToken = bearerToken.trim()
        if (cleanToken.isNotEmpty()) {
            container.apiKeyStore.saveKey(ApiKeySlot.MCP_TOKEN, cleanToken)
            refreshKeyPreviews()
        }
        return container.mcpClient.discoverTools(cleanUrl, cleanToken.ifEmpty { null }).onSuccess { tools ->
            _mcpTools.value = tools
        }
    }

    suspend fun testApiKey(slot: ApiKeySlot, inputKey: String): Result<Unit> {
        val raw = inputKey.trim().ifEmpty { container.apiKeyStore.getKey(slot).orEmpty() }
        val currentSettings = settings.value
        return when (slot) {
            ApiKeySlot.GEMINI -> container.aiProvider.testGeminiKey(raw, currentSettings.geminiModel)
            ApiKeySlot.BACKUP_LLM -> container.aiProvider.testBackupKey(
                rawKey = raw,
                endpointUrl = currentSettings.resolvedBackupEndpoint(),
                model = currentSettings.backupModel
            )
            ApiKeySlot.TAVILY_SEARCH -> container.webSearchService.search("test", overrideKey = raw).map { }
            ApiKeySlot.ELEVENLABS -> when (currentSettings.voiceProvider) {
                VoiceProviderPreset.ELEVENLABS -> container.aiProvider.testElevenLabsKey(raw)
                VoiceProviderPreset.OPENAI_COMPATIBLE -> container.aiProvider.testOpenAiVoiceEndpoint(
                    rawKey = raw,
                    endpointUrl = currentSettings.resolvedVoiceEndpoint()
                )
                VoiceProviderPreset.SYSTEM_FREE -> Result.success(Unit)
            }
            ApiKeySlot.IMAGE_GEN -> container.imageGenService.testImageGenKey(raw, currentSettings)
            ApiKeySlot.MCP_TOKEN -> container.mcpClient.discoverTools(currentSettings.mcpServerUrl, raw).map { }
        }
    }

    fun sendQuickPrompt(prompt: String) {
        _draftText.value = prompt
        sendMessage()
    }

    fun sendMessage(forceSpeakReply: Boolean = false) {
        val text = _draftText.value.trim()
        val image = _attachedImage.value
        if (text.isEmpty() && image == null) return
        if (_isGenerating.value) return

        val currentSettings = settings.value
        val shouldSpeak = currentSettings.ttsAutoSpeak || forceSpeakReply
        _draftText.value = ""
        _attachedImage.value = null

        activeGenerationJob = viewModelScope.launch {
            _isGenerating.value = true
            _agentStatus.value = null
            try {
                val userMsg = ChatMessage(
                    role = MessageRole.USER,
                    text = text.ifEmpty {
                        if (currentSettings.language == AppLanguage.URDU) "منسلک تصویر" else "Attached photo"
                    },
                    hasImage = image != null
                )
                container.chatRepository.addMessage(userMsg)

                val recent = container.chatRepository.getRecentMessages(12)
                val localHints = ActionParser.inferLocalActionsFromPrompt(text, currentSettings.language)

                val isLocalCustomEndpoint = currentSettings.activeBrain == ActiveBrainPreference.BACKUP_ONLY &&
                    currentSettings.backupProvider == BackupProviderPreset.CUSTOM &&
                    currentSettings.resolvedBackupEndpoint().startsWith("http://")

                val networkOffline = !container.networkChecker.isOnline()
                if (currentSettings.offlineOnlyMode || (networkOffline && !isLocalCustomEndpoint)) {
                    val offlineRes = container.offlineCommandEngine.tryHandle(
                        prompt = text,
                        language = currentSettings.language,
                        isNetworkOffline = networkOffline
                    )
                    val assistantId = container.chatRepository.addMessage(
                        ChatMessage(
                            role = MessageRole.ASSISTANT,
                            text = offlineRes.reply,
                            actionChips = (offlineRes.actionChips + localHints).distinctBy { it.type to it.payload }
                        )
                    )
                    if (shouldSpeak) {
                        _latestSpokenReply.value = assistantId to offlineRes.reply
                    }
                    return@launch
                }

                // Free No-Key Mode: run local tools + free DuckDuckGo/Wikipedia search when no AI key is added
                if (!container.aiRepository.isConfiguredFor(currentSettings)) {
                    if (image != null) {
                        val visionMsg = if (currentSettings.language == AppLanguage.URDU) {
                            "تصویر سمجھنے (Vision) کے لیے سیٹنگز میں Gemini یا کوئی AI API Key پیسٹ کرنا ضروری ہے۔"
                        } else {
                            "Photo analysis requires pasting a Gemini or Vision API key in Settings."
                        }
                        container.activityLogRepository.log("AIRA", "free_mode_vision_needs_key", "INFO", "Image attached without AI key")
                        val assistantId = container.chatRepository.addMessage(
                            ChatMessage(
                                role = MessageRole.ASSISTANT,
                                text = visionMsg,
                                isError = true,
                                isNotConfiguredError = true,
                                actionChips = localHints
                            )
                        )
                        if (shouldSpeak) {
                            _latestSpokenReply.value = assistantId to visionMsg
                        }
                        return@launch
                    }

                    val localHit = container.offlineCommandEngine.tryLocalCommandOnly(text, currentSettings.language)
                    if (localHit != null) {
                        val assistantId = container.chatRepository.addMessage(
                            ChatMessage(
                                role = MessageRole.ASSISTANT,
                                text = localHit.reply,
                                actionChips = (localHit.actionChips + localHints).distinctBy { it.type to it.payload }
                            )
                        )
                        if (shouldSpeak) {
                            _latestSpokenReply.value = assistantId to localHit.reply
                        }
                        return@launch
                    }

                    _agentStatus.value = if (currentSettings.language == AppLanguage.URDU) {
                        "مفت ویب سرچ (DuckDuckGo / Wikipedia)…"
                    } else {
                        "Free Web Search (DuckDuckGo / Wikipedia)…"
                    }
                    val searchQuery = OfflineCommandEngine.cleanFreeWebQuery(text)
                    val searchRes = container.webSearchService.search(searchQuery).getOrNull()
                    val openSettingsChip = ParsedAction(
                        SafeActionType.OPEN_SETTINGS,
                        ActionParser.defaultLabel(SafeActionType.OPEN_SETTINGS, currentSettings.language),
                        ""
                    )
                    val webChip = ParsedAction(
                        SafeActionType.WEB_SEARCH,
                        ActionParser.defaultLabel(SafeActionType.WEB_SEARCH, currentSettings.language),
                        searchQuery
                    )

                    if (searchRes != null && (!searchRes.answer.isNullOrBlank() || searchRes.snippets.isNotEmpty())) {
                        val replyText = OfflineCommandEngine.formatFreeWebReply(
                            query = searchQuery,
                            answer = searchRes.answer,
                            snippets = searchRes.snippets,
                            sourceEngine = searchRes.sourceEngine,
                            language = currentSettings.language
                        )
                        container.activityLogRepository.log(
                            agentName = "Web & Free Mode",
                            actionName = "free_web_search",
                            status = "SUCCESS",
                            details = "${searchRes.sourceEngine}: ${searchQuery.take(80)}"
                        )
                        val assistantId = container.chatRepository.addMessage(
                            ChatMessage(
                                role = MessageRole.ASSISTANT,
                                text = replyText,
                                actionChips = (listOf(webChip, openSettingsChip) + localHints).distinctBy { it.type to it.payload }
                            )
                        )
                        if (shouldSpeak) {
                            _latestSpokenReply.value = assistantId to replyText
                        }
                    } else {
                        val guideReply = OfflineCommandEngine.formatFreeModeFallbackReply(text, currentSettings.language)
                        container.activityLogRepository.log("AIRA", "free_mode_guide", "INFO", text.take(80))
                        val assistantId = container.chatRepository.addMessage(
                            ChatMessage(
                                role = MessageRole.ASSISTANT,
                                text = guideReply,
                                actionChips = (listOf(openSettingsChip, webChip) + localHints).distinctBy { it.type to it.payload }
                            )
                        )
                        if (shouldSpeak) {
                            _latestSpokenReply.value = assistantId to guideReply
                        }
                    }
                    return@launch
                }

                val result = container.jarvisAgentEngine.run(
                    history = recent,
                    image = image?.previewBitmap,
                    settings = currentSettings,
                    skills = skills.value,
                    memories = memories.value,
                    reminders = reminders.value,
                    mcpTools = _mcpTools.value,
                    onStepUpdate = { status -> _agentStatus.value = status }
                )

                result.onSuccess { agentResult ->
                    val parsed = ActionParser.parse(agentResult.replyText, currentSettings.language)
                    val finalReply = parsed.cleanText.ifBlank { agentResult.replyText }
                    val assistantId = container.chatRepository.addMessage(
                        ChatMessage(
                            role = MessageRole.ASSISTANT,
                            text = finalReply,
                            generatedImagePath = agentResult.generatedImagePath,
                            actionChips = (parsed.actions + localHints).distinctBy { it.type to it.payload }
                        )
                    )
                    if (shouldSpeak) {
                        _latestSpokenReply.value = assistantId to finalReply
                    }
                }.onFailure { throwable ->
                    val kind = ErrorMessages.classifyThrowable(throwable)
                    container.activityLogRepository.log(
                        agentName = "AIRA",
                        actionName = "chat_error",
                        status = "ERROR",
                        details = "${throwable::class.simpleName}: ${throwable.message.orEmpty()}"
                    )
                    val errText = ErrorMessages.messageFor(kind, currentSettings.language)
                    val assistantId = container.chatRepository.addMessage(
                        ChatMessage(
                            role = MessageRole.ASSISTANT,
                            text = errText,
                            isError = true,
                            isNotConfiguredError = kind == AiErrorKind.PROVIDER_NOT_CONFIGURED ||
                                kind == AiErrorKind.INVALID_API_KEY ||
                                kind == AiErrorKind.RATE_LIMITED,
                            errorDetails = "${throwable::class.simpleName}: ${throwable.message.orEmpty()}",
                            actionChips = localHints
                        )
                    )
                    if (shouldSpeak) {
                        _latestSpokenReply.value = assistantId to errText
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } finally {
                _isGenerating.value = false
                _agentStatus.value = null
                activeGenerationJob = null
            }
        }
    }

    fun stopGeneration() {
        activeGenerationJob?.cancel()
        activeGenerationJob = null
        _isGenerating.value = false
        _agentStatus.value = null
    }

    fun clearChatHistory() {
        viewModelScope.launch {
            container.chatRepository.clearAll()
        }
    }

    fun clearActivityLogs() {
        viewModelScope.launch {
            container.activityLogRepository.clearAll()
        }
    }

    fun saveMemory(item: MemoryItem) {
        viewModelScope.launch {
            container.memoryRepository.save(item)
        }
    }

    fun saveNoteFromAction(payload: String) {
        val cleaned = payload.trim()
        if (cleaned.isEmpty()) return
        val parts = cleaned.split("::", limit = 2)
        val title = if (parts.size == 2) parts[0].trim() else cleaned.take(40)
        val body = if (parts.size == 2) parts[1].trim() else cleaned
        saveMemory(MemoryItem(title = title, content = body, category = "Note"))
    }

    fun deleteMemory(id: Long) {
        viewModelScope.launch {
            container.memoryRepository.deleteById(id)
        }
    }

    fun clearAllMemories() {
        viewModelScope.launch {
            container.memoryRepository.clearAll()
        }
    }

    suspend fun importMemoriesJson(jsonText: String): Int {
        val parsed = DataExport.parseMemoriesJson(jsonText)
        return container.memoryRepository.importMerge(parsed)
    }

    suspend fun buildMemoriesExportJson(): String {
        val all = container.memoryRepository.getAll()
        return DataExport.exportMemoriesJson(all)
    }

    suspend fun buildFullBackupJson(): String {
        val allChat = container.chatRepository.getAll()
        val allMem = container.memoryRepository.getAll()
        val allSkills = container.skillRepository.getAll()
        val allReminders = container.reminderRepository.getAll()
        val currentSettings = container.settingsRepository.getSnapshot()
        return DataExport.exportAllJson(allChat, allMem, allSkills, allReminders, currentSettings)
    }

    fun saveSkill(skill: Skill) {
        viewModelScope.launch {
            container.skillRepository.save(skill)
        }
    }

    suspend fun importSkillMarkdown(markdown: String): Result<Skill> {
        val parsed = SkillMarkdownParser.parse(markdown)
        return parsed.onSuccess { skill ->
            container.skillRepository.save(skill)
            container.activityLogRepository.log("AIRA", "import_skill_md", "SUCCESS", skill.name)
        }
    }

    suspend fun exportSkillsMarkdown(): String {
        val all = container.skillRepository.getAll()
        return SkillMarkdownParser.exportAll(all)
    }

    fun toggleSkill(skill: Skill) {
        viewModelScope.launch {
            container.skillRepository.toggleEnabled(skill)
        }
    }

    fun deleteCustomSkill(id: Long) {
        viewModelScope.launch {
            container.skillRepository.deleteCustom(id)
        }
    }

    fun saveReminder(reminder: Reminder) {
        viewModelScope.launch {
            val savedId = container.reminderRepository.save(reminder)
            val scheduledItem = reminder.copy(id = savedId)
            container.reminderScheduler.cancel(savedId)
            if (!scheduledItem.isCompleted) {
                container.reminderScheduler.schedule(scheduledItem)
            }
        }
    }

    fun toggleReminderCompleted(reminder: Reminder) {
        viewModelScope.launch {
            val updated = container.reminderRepository.toggleCompleted(reminder)
            if (updated.isCompleted) {
                container.reminderScheduler.cancel(updated.id)
            } else {
                container.reminderScheduler.schedule(updated)
            }
        }
    }

    fun deleteReminder(id: Long) {
        viewModelScope.launch {
            container.reminderScheduler.cancel(id)
            container.reminderRepository.deleteById(id)
        }
    }

    fun pinFolderUri(treeUri: Uri) {
        viewModelScope.launch {
            val name = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                container.safeFileManager.takePersistablePermission(treeUri)
                container.safeFileManager.resolveTreeDisplayName(treeUri)
            }
            container.safeFolderRepository.upsert(treeUri.toString(), name)
            container.activityLogRepository.log("Safe Files", "pin_folder", "SUCCESS", name)
        }
    }

    fun unpinFolder(folder: SafeFolderItem) {
        viewModelScope.launch {
            container.safeFileManager.releasePersistablePermission(Uri.parse(folder.treeUri))
            container.safeFolderRepository.deleteById(folder.id)
            container.activityLogRepository.log("Safe Files", "unpin_folder", "SUCCESS", folder.displayName)
        }
    }

    fun askAiraAboutFile(fileName: String, content: String) {
        val truncated = SafeFileManager.truncateForAi(content, 4500)
        val prompt = if (settings.value.language == AppLanguage.URDU) {
            "براہ کرم اس فائل \"$fileName\" کا خلاصہ اور اہم نکات بتائیں:\n\n$truncated"
        } else {
            "Please summarize this file \"$fileName\" and list key takeaways:\n\n$truncated"
        }
        _draftText.value = prompt
    }

    fun saveBackgroundTask(task: BackgroundTaskItem) {
        viewModelScope.launch {
            val savedId = container.backgroundTaskRepository.save(task)
            val persisted = task.copy(id = savedId)
            container.backgroundTaskScheduler.scheduleOrCancel(persisted)
            container.activityLogRepository.log(
                "Background Worker",
                "save_schedule",
                "SUCCESS",
                "${persisted.title} (${persisted.intervalMinutes}m)"
            )
        }
    }

    fun toggleBackgroundTask(task: BackgroundTaskItem) {
        viewModelScope.launch {
            val updated = container.backgroundTaskRepository.toggleEnabled(task)
            container.backgroundTaskScheduler.scheduleOrCancel(updated)
        }
    }

    fun runBackgroundTaskNow(taskId: Long) {
        container.backgroundTaskScheduler.runNow(taskId)
    }

    fun deleteBackgroundTask(taskId: Long) {
        viewModelScope.launch {
            container.backgroundTaskScheduler.cancel(taskId)
            container.backgroundTaskRepository.deleteById(taskId)
        }
    }

    fun canScheduleExactAlarms(): Boolean = container.reminderScheduler.canScheduleExactAlarms()
    fun isOnline(): Boolean = container.networkChecker.isOnline()
    fun clearLatestSpokenReply() {
        _latestSpokenReply.value = null
    }
}

class JarvisViewModelFactory(private val container: AppContainer) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(JarvisViewModel::class.java)) {
            return JarvisViewModel(container) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
    }
}
