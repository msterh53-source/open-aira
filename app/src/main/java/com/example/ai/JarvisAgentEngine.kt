package com.example.ai

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Bitmap
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.BatteryManager
import com.example.automation.BackgroundTaskScheduler
import com.example.automation.TaskScheduleHelper
import com.example.data.model.AppLanguage
import com.example.data.model.AppSettings
import com.example.data.model.BackgroundTaskItem
import com.example.data.model.BackgroundTaskType
import com.example.data.model.ChatMessage
import com.example.data.model.McpToolInfo
import com.example.data.model.MemoryItem
import com.example.data.model.MessageRole
import com.example.data.model.Reminder
import com.example.data.model.Skill
import com.example.data.repo.ActivityLogRepository
import com.example.data.repo.BackgroundTaskRepository
import com.example.data.repo.MemoryRepository
import com.example.data.repo.ReminderRepository
import com.example.data.repo.SafeFolderRepository
import com.example.data.repo.SkillRepository
import com.example.files.SafeFileManager
import com.example.reminders.Notifications
import com.example.reminders.ReminderScheduler
import com.example.reminders.ReminderTime
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class AgentToolCall(
    val name: String,
    val argsJson: String
)

data class AgentRunResult(
    val replyText: String,
    val generatedImagePath: String? = null,
    val agentRole: AiraAgentRole = AiraAgentRole.PERSONAL
)

class JarvisAgentEngine(
    private val context: Context,
    private val aiRepository: AiRepository,
    private val webSearchService: WebSearchService,
    private val memoryRepository: MemoryRepository,
    private val skillRepository: SkillRepository,
    private val reminderRepository: ReminderRepository,
    private val reminderScheduler: ReminderScheduler,
    private val mcpClient: McpClient,
    private val imageGenService: ImageGenService,
    private val activityLogRepository: ActivityLogRepository,
    private val safeFileManager: SafeFileManager,
    private val safeFolderRepository: SafeFolderRepository,
    private val backgroundTaskRepository: BackgroundTaskRepository,
    private val backgroundTaskScheduler: BackgroundTaskScheduler
) {
    suspend fun run(
        history: List<ChatMessage>,
        image: Bitmap?,
        settings: AppSettings,
        skills: List<Skill>,
        memories: List<MemoryItem>,
        reminders: List<Reminder>,
        mcpTools: List<McpToolInfo> = emptyList(),
        onStepUpdate: (String) -> Unit
    ): Result<AgentRunResult> {
        val latestPrompt = history.lastOrNull { it.role == MessageRole.USER }?.text.orEmpty()
        val agentRole = AgentCoordinator.selectAgent(
            prompt = latestPrompt,
            hasImage = image != null,
            hasMcpTools = mcpTools.isNotEmpty() || settings.mcpServerUrl.isNotBlank()
        )
        val agentTitle = AgentCoordinator.localizedTitle(agentRole, settings.language)
        onStepUpdate(agentTitle)

        val pinnedFoldersCount = runCatching { safeFolderRepository.getAll().size }.getOrDefault(0)
        val systemPrompt = PromptBuilder.buildSystemPrompt(
            language = settings.language,
            skills = skills,
            memories = memories,
            reminders = reminders,
            hasLiveWebSearch = true,
            enableAgentTools = true,
            mcpTools = mcpTools,
            mcpServerConfigured = settings.mcpServerUrl.isNotBlank(),
            agentRole = agentRole,
            imageGenConfigured = imageGenService.hasUsableConfig(settings),
            pinnedFoldersCount = pinnedFoldersCount
        )

        val scratchHistory = history.toMutableList()
        val maxIterations = 4
        var lastGeneratedImagePath: String? = null

        for (step in 0 until maxIterations) {
            val responseResult = if (step == 0 && image != null) {
                aiRepository.chatWithImage(
                    history = scratchHistory,
                    image = image,
                    systemPrompt = systemPrompt,
                    settings = settings
                )
            } else {
                aiRepository.chat(
                    history = scratchHistory,
                    systemPrompt = systemPrompt,
                    settings = settings
                )
            }

            if (responseResult.isFailure) {
                val err = responseResult.exceptionOrNull() ?: IllegalStateException("AI request failed")
                activityLogRepository.log(
                    agentName = agentRole.titleEn,
                    actionName = "ai_chat",
                    status = "ERROR",
                    details = err.message.orEmpty().take(160)
                )
                return Result.failure(err)
            }

            val rawReply = responseResult.getOrThrow()
            val toolCall = parseToolCall(rawReply) ?: run {
                activityLogRepository.log(
                    agentName = agentRole.titleEn,
                    actionName = "chat_reply",
                    status = "SUCCESS",
                    details = rawReply.take(100)
                )
                return Result.success(
                    AgentRunResult(
                        replyText = rawReply,
                        generatedImagePath = lastGeneratedImagePath,
                        agentRole = agentRole
                    )
                )
            }

            onStepUpdate("$agentTitle · ${stepLabel(toolCall.name, settings.language)}")
            val toolOutcome = executeTool(toolCall, settings, agentRole)
            if (toolOutcome.generatedImagePath != null) {
                lastGeneratedImagePath = toolOutcome.generatedImagePath
            }

            scratchHistory += ChatMessage(
                role = MessageRole.ASSISTANT,
                text = rawReply
            )
            scratchHistory += ChatMessage(
                role = MessageRole.USER,
                text = "[TOOL_RESULT name=${toolCall.name}]\n${toolOutcome.observation}\n[/TOOL_RESULT]\nNow reply clearly to the user in their language, reporting verified results only, or call another tool only if strictly necessary."
            )
        }

        // Final wrap-up call if max tool hops reached
        return aiRepository.chat(
            history = scratchHistory,
            systemPrompt = systemPrompt,
            settings = settings
        ).map { finalReply ->
            activityLogRepository.log(
                agentName = agentRole.titleEn,
                actionName = "chat_reply",
                status = "SUCCESS",
                details = finalReply.take(100)
            )
            AgentRunResult(
                replyText = finalReply,
                generatedImagePath = lastGeneratedImagePath,
                agentRole = agentRole
            )
        }
    }

    private data class ToolOutcome(
        val observation: String,
        val generatedImagePath: String? = null
    )

    private suspend fun executeTool(
        call: AgentToolCall,
        settings: AppSettings,
        agentRole: AiraAgentRole
    ): ToolOutcome {
        val args = parseFlatJsonArgs(call.argsJson)
        var generatedPath: String? = null
        var isError = false
        val observation = when (call.name) {
            "get_device_status" -> readDeviceStatus()
            "web_search" -> {
                val query = args["query"].orEmpty().trim()
                if (query.isEmpty()) {
                    isError = true
                    "Error: missing query."
                } else {
                    webSearchService.search(query).fold(
                        onSuccess = { webSearchService.formatForPrompt(it) },
                        onFailure = {
                            isError = true
                            "Web search error: ${it.message.orEmpty()}"
                        }
                    )
                }
            }
            "save_memory" -> {
                val title = args["title"].orEmpty().trim().ifBlank { "Note" }
                val content = args["content"].orEmpty().trim()
                val category = args["category"].orEmpty().trim().ifBlank { "General" }
                if (content.isEmpty()) {
                    isError = true
                    "Error: empty memory content."
                } else {
                    memoryRepository.save(MemoryItem(title = title, content = content, category = category))
                    "Saved memory: [$category] $title = $content"
                }
            }
            "search_memory" -> {
                val query = args["query"].orEmpty().trim().lowercase()
                val all = memoryRepository.getAll()
                val matches = if (query.isEmpty()) all.take(10) else all.filter {
                    it.title.lowercase().contains(query) ||
                        it.content.lowercase().contains(query) ||
                        it.category.lowercase().contains(query)
                }.take(10)
                if (matches.isEmpty()) "No matching local memories found."
                else matches.joinToString("\n") { "- [${it.category}] ${it.title}: ${it.content}" }
            }
            "create_reminder" -> {
                val title = args["title"].orEmpty().trim().ifBlank { "Reminder" }
                val delayMinutes = (args["delay_minutes"]?.toLongOrNull() ?: 15L).coerceIn(1L, 43_200L)
                val notes = args["notes"].orEmpty().trim()
                val triggerAt = System.currentTimeMillis() + delayMinutes * 60_000L
                val id = reminderRepository.save(
                    Reminder(
                        title = title,
                        notes = notes,
                        triggerAtMillis = triggerAt
                    )
                )
                reminderScheduler.schedule(
                    Reminder(
                        id = id,
                        title = title,
                        notes = notes,
                        triggerAtMillis = triggerAt
                    )
                )
                val formatted = ReminderTime.formatDateTime(triggerAt)
                val exact = reminderScheduler.canScheduleExactAlarms()
                "Reminder #$id scheduled for $formatted (exactAlarm=$exact): $title"
            }
            "list_reminders" -> {
                val pending = reminderRepository.getAll().filter { !it.isCompleted }
                if (pending.isEmpty()) "No upcoming reminders."
                else pending.take(12).joinToString("\n") {
                    "- #${it.id}: ${it.title} @ ${ReminderTime.formatDateTime(it.triggerAtMillis)}"
                }
            }
            "send_notification" -> {
                val title = args["title"].orEmpty().trim().ifBlank { "AIRA" }
                val message = args["message"].orEmpty().trim().ifBlank { title }
                val sent = Notifications.showReminderNotification(
                    context = context,
                    reminderId = System.currentTimeMillis() % 10_000L + 100L,
                    title = title,
                    notes = message,
                    attachMarkDoneAction = false
                )
                if (sent) "Notification delivered: $title"
                else {
                    isError = true
                    "Notification permission (POST_NOTIFICATIONS) not granted on this device."
                }
            }
            "save_skill" -> {
                val name = args["name"].orEmpty().trim()
                val description = args["description"].orEmpty().trim()
                val instructions = args["instructions"].orEmpty().trim()
                if (name.isEmpty() || instructions.isEmpty()) {
                    isError = true
                    "Error: save_skill requires both 'name' and 'instructions'."
                } else {
                    val existing = skillRepository.getAll().firstOrNull { it.name.equals(name, ignoreCase = true) && !it.isBuiltIn }
                    val skill = (existing ?: Skill(name = name, description = description.ifBlank { name }, instructions = instructions))
                        .copy(
                            name = name,
                            description = description.ifBlank { existing?.description ?: name },
                            instructions = instructions,
                            isEnabled = true
                        )
                    val id = skillRepository.save(skill)
                    "Saved skill #$id: $name (enabled=true)"
                }
            }
            "list_skills" -> {
                val all = skillRepository.getAll()
                if (all.isEmpty()) "No skills found."
                else all.joinToString("\n") { "- ${it.name} [${if (it.isEnabled) "ON" else "OFF"}]: ${it.description}" }
            }
            "generate_image" -> {
                val prompt = args["prompt"].orEmpty().trim()
                if (prompt.isEmpty()) {
                    isError = true
                    "Error: generate_image requires 'prompt'."
                } else {
                    imageGenService.generateImage(prompt, settings).fold(
                        onSuccess = { path ->
                            generatedPath = path
                            "Verified ✓ — Generated image saved locally and attached for the user."
                        },
                        onFailure = { err ->
                            isError = true
                            "Image generation error: ${err.message.orEmpty()}"
                        }
                    )
                }
            }
            "list_workspace_files" -> {
                val folders = safeFolderRepository.getAll()
                if (folders.isEmpty()) {
                    "No SAF folders pinned yet. Ask the user to open Safe Files and tap Pin Folder first."
                } else {
                    buildString {
                        folders.forEach { folder ->
                            appendLine("Folder: ${folder.displayName}")
                            if (!safeFileManager.hasPersistedAccess(folder.treeUri)) {
                                appendLine("  - (Permission expired; ask user to re-pin)")
                            } else {
                                val treeUri = Uri.parse(folder.treeUri)
                                val rootUri = safeFileManager.rootDocumentUri(treeUri)
                                safeFileManager.listChildren(rootUri, treeUri).fold(
                                    onSuccess = { entries ->
                                        if (entries.isEmpty()) appendLine("  - (empty)")
                                        else entries.take(25).forEach { entry ->
                                            val kind = if (entry.isDirectory) "DIR" else SafeFileManager.formatFileSize(entry.sizeBytes)
                                            appendLine("  - ${entry.name} [$kind]")
                                        }
                                    },
                                    onFailure = { appendLine("  - Error: ${it.message.orEmpty()}") }
                                )
                            }
                        }
                    }.trim()
                }
            }
            "read_workspace_file" -> {
                val targetName = args["name"].orEmpty().trim()
                if (targetName.isEmpty()) {
                    isError = true
                    "Error: read_workspace_file requires 'name'."
                } else {
                    val folders = safeFolderRepository.getAll()
                    if (folders.isEmpty()) {
                        isError = true
                        "No SAF folders pinned yet."
                    } else {
                        var foundText: String? = null
                        var matchedLabel = ""
                        for (folder in folders) {
                            if (!safeFileManager.hasPersistedAccess(folder.treeUri)) continue
                            val treeUri = Uri.parse(folder.treeUri)
                            val rootUri = safeFileManager.rootDocumentUri(treeUri)
                            val entries = safeFileManager.listChildren(rootUri, treeUri).getOrNull().orEmpty()
                            val hit = entries.firstOrNull { !it.isDirectory && it.name.equals(targetName, ignoreCase = true) }
                                ?: entries.firstOrNull { !it.isDirectory && it.name.contains(targetName, ignoreCase = true) }
                            if (hit != null) {
                                if (!SafeFileManager.isReadableTextFile(hit.name, hit.mimeType)) {
                                    isError = true
                                    foundText = "File '${hit.name}' is not a readable text file (${hit.mimeType})."
                                } else {
                                    val text = safeFileManager.readTextDocument(Uri.parse(hit.documentUri)).getOrNull()
                                    if (text != null) {
                                        matchedLabel = "${folder.displayName}/${hit.name}"
                                        foundText = SafeFileManager.truncateForAi(text)
                                    }
                                }
                                break
                            }
                        }
                        if (foundText == null) {
                            isError = true
                            "File '$targetName' not found in pinned folders' root."
                        } else if (isError) {
                            foundText
                        } else {
                            "File: $matchedLabel\n\n$foundText"
                        }
                    }
                }
            }
            "schedule_background_task" -> {
                val title = args["title"].orEmpty().trim().ifBlank { "AIRA Scheduled Check" }
                val type = BackgroundTaskType.fromWireName(args["type"])
                val topic = args["topic"].orEmpty().trim()
                val intervalMins = TaskScheduleHelper.clampPeriodicMinutes(
                    args["interval_minutes"]?.toLongOrNull() ?: 1440L
                )
                val task = BackgroundTaskItem(
                    title = title,
                    taskType = type,
                    promptOrTopic = topic,
                    intervalMinutes = intervalMins,
                    isEnabled = true,
                    requiresNetwork = type == BackgroundTaskType.AI_TOPIC_CHECK
                )
                val newId = backgroundTaskRepository.save(task)
                val savedTask = task.copy(id = newId)
                backgroundTaskScheduler.scheduleOrCancel(savedTask)
                "Verified ✓ — Scheduled WorkManager task #$newId '${savedTask.title}' (${TaskScheduleHelper.formatIntervalLabel(intervalMins, settings.language)})."
            }
            "mcp_call" -> {
                val toolName = args["tool"].orEmpty().trim()
                val serverUrl = settings.mcpServerUrl.trim()
                if (serverUrl.isEmpty()) {
                    isError = true
                    "MCP server URL is not set in Settings."
                } else if (toolName.isEmpty()) {
                    isError = true
                    "Error: missing 'tool' name for mcp_call."
                } else {
                    val toolArgsJson = extractBalancedObjectAfterKey(call.argsJson, "arguments") ?: "{}"
                    mcpClient.callTool(serverUrl, toolName, toolArgsJson).fold(
                        onSuccess = { it },
                        onFailure = {
                            isError = true
                            "MCP call error: ${it.message.orEmpty()}"
                        }
                    )
                }
            }
            else -> {
                isError = true
                "Unknown tool '${call.name}'."
            }
        }
        activityLogRepository.log(
            agentName = agentRole.titleEn,
            actionName = call.name,
            status = if (isError) "ERROR" else "SUCCESS",
            details = observation.take(160)
        )
        return ToolOutcome(observation = observation, generatedImagePath = generatedPath)
    }

    private fun readDeviceStatus(): String {
        val now = Date()
        val dateStr = SimpleDateFormat("EEEE, dd MMM yyyy, hh:mm:ss a", Locale.ENGLISH).format(now)

        val batteryIntent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = batteryIntent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = batteryIntent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val pct = if (level >= 0 && scale > 0) (level * 100) / scale else -1
        val status = batteryIntent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val charging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
            status == BatteryManager.BATTERY_STATUS_FULL

        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        val caps = cm?.activeNetwork?.let { cm.getNetworkCapabilities(it) }
        val networkDesc = when {
            caps == null -> "Offline"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi (Online)"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "Mobile Data (Online)"
            else -> "Connected"
        }

        return "Local Time: $dateStr | Battery: ${if (pct >= 0) "$pct%" else "Unknown"} (charging=$charging) | Network: $networkDesc"
    }

    private fun stepLabel(toolName: String, language: AppLanguage): String = when (language) {
        AppLanguage.URDU -> when (toolName) {
            "get_device_status" -> "فون کی بیٹری اور وقت چیک کر رہا ہوں…"
            "web_search" -> "انٹرنیٹ پر تازہ معلومات تلاش کر رہا ہوں…"
            "save_memory" -> "یادداشت میں محفوظ کر رہا ہوں…"
            "search_memory" -> "آپ کی یادداشت دیکھ رہا ہوں…"
            "create_reminder" -> "الارم یاد دہانی سیٹ کر رہا ہوں…"
            "list_reminders" -> "یاد دہانیوں کی فہرست دیکھ رہا ہوں…"
            "send_notification" -> "نوٹیفکیشن بھیج رہا ہوں…"
            "save_skill" -> "نئی اسکل محفوظ کر رہا ہوں…"
            "list_skills" -> "محفوظ اسکلز دیکھ رہا ہوں…"
            "list_workspace_files" -> "پن فولڈرز کی فائلز دیکھ رہا ہوں…"
            "read_workspace_file" -> "فائل کا متن پڑھ رہا ہوں…"
            "schedule_background_task" -> "پس منظر ٹاسک شیڈول کر رہا ہوں…"
            "generate_image" -> "تصویر تیار کر رہا ہوں…"
            "mcp_call" -> "MCP سرور ٹول چلا رہا ہوں…"
            else -> "ایجنٹ ٹول چلا رہا ہوں…"
        }
        AppLanguage.ENGLISH, AppLanguage.HINDI -> when (toolName) {
            "get_device_status" -> "Checking device battery & time…"
            "web_search" -> "Searching the web…"
            "save_memory" -> "Saving to memory…"
            "search_memory" -> "Checking local memory…"
            "create_reminder" -> "Scheduling reminder alarm…"
            "list_reminders" -> "Reading reminders…"
            "send_notification" -> "Sending notification…"
            "save_skill" -> "Saving new skill…"
            "list_skills" -> "Reading saved skills…"
            "list_workspace_files" -> "Listing pinned workspace files…"
            "read_workspace_file" -> "Reading workspace file…"
            "schedule_background_task" -> "Scheduling background task…"
            "generate_image" -> "Generating image…"
            "mcp_call" -> "Calling remote MCP tool…"
            else -> "Running tool…"
        }
    }

    companion object {
        private val toolCallRegex = Regex("\\[TOOL_CALL\\]([\\s\\S]*?)\\[/TOOL_CALL\\]")
        private val nameFieldRegex = Regex("\"name\"\\s*:\\s*\"([^\"]+)\"")

        fun parseToolCall(rawReply: String): AgentToolCall? {
            val match = toolCallRegex.find(rawReply) ?: return null
            val jsonCandidate = match.groupValues[1].trim()
            if (!jsonCandidate.startsWith("{") || !jsonCandidate.endsWith("}")) return null
            val name = nameFieldRegex.find(jsonCandidate)?.groupValues?.getOrNull(1)?.trim().orEmpty()
            if (name.isEmpty()) return null
            val argsJson = extractBalancedObjectAfterKey(jsonCandidate, "args") ?: "{}"
            return AgentToolCall(name = name, argsJson = argsJson)
        }

        private fun extractBalancedObjectAfterKey(json: String, key: String): String? {
            val keyMatch = Regex("\"$key\"\\s*:\\s*\\{").find(json) ?: return null
            val startIdx = keyMatch.range.last
            var depth = 0
            var inString = false
            var escape = false
            for (i in startIdx until json.length) {
                val ch = json[i]
                if (escape) {
                    escape = false
                    continue
                }
                if (ch == '\\' && inString) {
                    escape = true
                    continue
                }
                if (ch == '"') {
                    inString = !inString
                    continue
                }
                if (!inString) {
                    if (ch == '{') depth++
                    else if (ch == '}') {
                        depth--
                        if (depth == 0) return json.substring(startIdx, i + 1)
                    }
                }
            }
            return null
        }

        fun parseFlatJsonArgs(argsJson: String): Map<String, String> {
            val result = linkedMapOf<String, String>()
            val stringPair = Regex("\"([A-Za-z0-9_]+)\"\\s*:\\s*\"((?:\\\\.|[^\"\\\\])*)\"")
            stringPair.findAll(argsJson).forEach { m ->
                val k = m.groupValues[1]
                val v = m.groupValues[2]
                    .replace("\\\"", "\"")
                    .replace("\\n", "\n")
                    .replace("\\\\", "\\")
                result[k] = v
            }
            val primitivePair = Regex("\"([A-Za-z0-9_]+)\"\\s*:\\s*([-0-9.]+|true|false)")
            primitivePair.findAll(argsJson).forEach { m ->
                val k = m.groupValues[1]
                if (k !in result) result[k] = m.groupValues[2]
            }
            return result
        }
    }
}
