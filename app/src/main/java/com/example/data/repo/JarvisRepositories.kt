package com.example.data.repo

import com.example.data.local.ActivityLogDao
import com.example.data.local.ActivityLogEntity
import com.example.data.local.BackgroundTaskDao
import com.example.data.local.BackgroundTaskEntity
import com.example.data.local.ChatDao
import com.example.data.local.ChatMessageEntity
import com.example.data.local.MemoryDao
import com.example.data.local.MemoryItemEntity
import com.example.data.local.ReminderDao
import com.example.data.local.ReminderEntity
import com.example.data.local.SafeFolderDao
import com.example.data.local.SafeFolderEntity
import com.example.data.local.SkillDao
import com.example.data.local.SkillEntity
import com.example.data.model.ActivityLogItem
import com.example.data.model.BackgroundTaskItem
import com.example.data.model.BackgroundTaskType
import com.example.data.model.ChatMessage
import com.example.data.model.MemoryItem
import com.example.data.model.MessageRole
import com.example.data.model.ParsedAction
import com.example.data.model.Reminder
import com.example.data.model.SafeActionType
import com.example.data.model.SafeFolderItem
import com.example.data.model.Skill
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject

class ChatRepository(private val dao: ChatDao) {
    val messagesFlow: Flow<List<ChatMessage>> = dao.observeMessages().map { list ->
        list.map { it.toDomain() }
    }

    suspend fun getAll(): List<ChatMessage> = dao.getRecentMessages(500).reversed().map { it.toDomain() }

    suspend fun getRecentMessages(limit: Int = 12): List<ChatMessage> =
        dao.getRecentMessages(limit).reversed().map { it.toDomain() }

    suspend fun addMessage(message: ChatMessage): Long =
        dao.insert(message.toEntity())

    suspend fun clearAll() = dao.clearAll()

    private fun ChatMessageEntity.toDomain(): ChatMessage = ChatMessage(
        id = id,
        role = MessageRole.fromKey(role),
        text = text,
        timestampMillis = timestampMillis,
        hasImage = hasImage,
        generatedImagePath = generatedImagePath,
        isError = isError,
        isNotConfiguredError = isNotConfiguredError,
        errorDetails = errorDetails,
        actionChips = decodeActions(actionChipsJson)
    )

    private fun ChatMessage.toEntity(): ChatMessageEntity = ChatMessageEntity(
        id = id,
        role = role.key,
        text = text,
        timestampMillis = timestampMillis,
        hasImage = hasImage,
        generatedImagePath = generatedImagePath,
        isError = isError,
        isNotConfiguredError = isNotConfiguredError,
        errorDetails = errorDetails,
        actionChipsJson = encodeActions(actionChips)
    )

    private fun encodeActions(actions: List<ParsedAction>): String {
        val arr = JSONArray()
        actions.forEach { action ->
            arr.put(
                JSONObject().apply {
                    put("type", action.type.wireName)
                    put("label", action.label)
                    put("payload", action.payload)
                    if (action.triggerAtMillis != null) {
                        put("triggerAtMillis", action.triggerAtMillis)
                    }
                }
            )
        }
        return arr.toString()
    }

    private fun decodeActions(json: String): List<ParsedAction> = runCatching {
        val arr = JSONArray(json)
        buildList {
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                val type = SafeActionType.fromWireName(obj.optString("type")) ?: continue
                add(
                    ParsedAction(
                        type = type,
                        label = obj.optString("label"),
                        payload = obj.optString("payload"),
                        triggerAtMillis = if (obj.has("triggerAtMillis")) obj.optLong("triggerAtMillis") else null
                    )
                )
            }
        }
    }.getOrDefault(emptyList())
}

class MemoryRepository(private val dao: MemoryDao) {
    val memoriesFlow: Flow<List<MemoryItem>> = dao.observeAll().map { list ->
        list.map { it.toDomain() }
    }

    suspend fun getAll(): List<MemoryItem> = dao.getAll().map { it.toDomain() }

    suspend fun save(item: MemoryItem): Long {
        val entity = item.copy(updatedAtMillis = System.currentTimeMillis()).toEntity()
        return if (item.id == 0L) {
            dao.insert(entity)
        } else {
            dao.update(entity)
            item.id
        }
    }

    suspend fun importMerge(items: List<MemoryItem>): Int {
        if (items.isEmpty()) return 0
        val existing = dao.getAll().map { it.title.trim().lowercase() to it.content.trim() }.toSet()
        val toInsert = items.filter {
            val key = it.title.trim().lowercase() to it.content.trim()
            it.title.isNotBlank() && it.content.isNotBlank() && key !in existing
        }.map {
            it.copy(id = 0, updatedAtMillis = System.currentTimeMillis()).toEntity()
        }
        if (toInsert.isNotEmpty()) {
            dao.insertAll(toInsert)
        }
        return toInsert.size
    }

    suspend fun deleteById(id: Long) = dao.deleteById(id)

    suspend fun clearAll() = dao.clearAll()

    private fun MemoryItemEntity.toDomain() = MemoryItem(
        id = id,
        title = title,
        content = content,
        category = category,
        updatedAtMillis = updatedAtMillis
    )

    private fun MemoryItem.toEntity() = MemoryItemEntity(
        id = id,
        title = title,
        content = content,
        category = category,
        updatedAtMillis = updatedAtMillis
    )
}

class SkillRepository(private val dao: SkillDao) {
    val skillsFlow: Flow<List<Skill>> = dao.observeAll().map { list ->
        list.map { it.toDomain() }
    }

    suspend fun ensureBuiltInsSeeded() {
        val existingNames = dao.getAll().map { it.name }.toSet()
        val now = System.currentTimeMillis()
        val defaults = listOf(
            SkillEntity(
                name = "ویب سرچ (Web Search)",
                description = "محفوظ براؤزر سرچ کھولتا ہے (صارف کی تصدیق کے بعد)۔",
                instructions = "Open a browser search query with confirmation.",
                actionType = SafeActionType.WEB_SEARCH.wireName,
                isEnabled = true,
                isBuiltIn = true,
                updatedAtMillis = now
            ),
            SkillEntity(
                name = "یادداشت میں نوٹ محفوظ کریں",
                description = "موضوع اور تفصیل کو لوکل یادداشت میں محفوظ کرتا ہے۔",
                instructions = "Save a structured note into local Memory after explicit confirmation.",
                actionType = SafeActionType.SAVE_NOTE.wireName,
                isEnabled = true,
                isBuiltIn = true,
                updatedAtMillis = now - 1
            ),
            SkillEntity(
                name = "یاد دہانی بنائیں (Create Reminder)",
                description = "مقررہ تاریخ اور وقت کی نئی یاد دہانی سیٹ کرتا ہے۔",
                instructions = "Open the reminder scheduler pre-filled with your topic.",
                actionType = SafeActionType.CREATE_REMINDER.wireName,
                isEnabled = true,
                isBuiltIn = true,
                updatedAtMillis = now - 2
            ),
            SkillEntity(
                name = "سیٹنگز کھولیں (Open Settings)",
                description = "زبان، تھیم اور پرائیویسی سیٹنگز پر لے جاتا ہے۔",
                instructions = "Open the Settings screen after confirmation.",
                actionType = SafeActionType.OPEN_SETTINGS.wireName,
                isEnabled = true,
                isBuiltIn = true,
                updatedAtMillis = now - 3
            ),
            SkillEntity(
                name = "اردو اور انگریزی اسسٹنٹ",
                description = "سادہ، مختصر اور ایماندار جوابات کے لیے بنیادی ہدایت ٹیمپلیٹ۔",
                instructions = "Respond concisely in Urdu (Pakistan) unless the user asks in English. Never fabricate abilities.",
                actionType = null,
                isEnabled = true,
                isBuiltIn = true,
                updatedAtMillis = now - 4
            ),
            SkillEntity(
                name = "HR اور ٹیم اسسٹنٹ (HR & Ops)",
                description = "انٹرویو سوالات، جاب ڈسکرپشن، چھٹی/حاضری نوٹس اور ٹیم میسجز تیار کرتا ہے۔",
                instructions = "Act as an experienced HR Manager: draft job descriptions, interview scorecards, onboarding checklists, and polite team announcements. Offer save_memory or create_reminder for follow-ups.",
                actionType = null,
                isEnabled = true,
                isBuiltIn = true,
                updatedAtMillis = now - 5
            ),
            SkillEntity(
                name = "سیلز اور فالو اپ اسسٹنٹ (Sales CRM)",
                description = "کلائنٹ پِچ، WhatsApp فالو اپ میسج، لیڈ نوٹس اور قیمتوں کے جوابات بناتا ہے۔",
                instructions = "Act as a top Sales Executive: craft persuasive yet honest Urdu/English WhatsApp pitches, handle customer objections, log client lead details using save_memory, schedule follow-up reminders, and include [ACTION:share_text|...] when drafting client messages.",
                actionType = null,
                isEnabled = true,
                isBuiltIn = true,
                updatedAtMillis = now - 6
            )
        )
        val missing = defaults.filter { it.name !in existingNames }
        if (missing.isNotEmpty()) {
            dao.insertAll(missing)
        }
    }

    suspend fun getAll(): List<Skill> = dao.getAll().map { it.toDomain() }

    suspend fun getEnabledSkills(): List<Skill> = dao.getAll().filter { it.isEnabled }.map { it.toDomain() }

    suspend fun save(skill: Skill): Long {
        val entity = skill.copy(updatedAtMillis = System.currentTimeMillis()).toEntity()
        return if (skill.id == 0L) {
            dao.insert(entity)
        } else {
            dao.update(entity)
            skill.id
        }
    }

    suspend fun toggleEnabled(skill: Skill) {
        dao.update(skill.copy(isEnabled = !skill.isEnabled, updatedAtMillis = System.currentTimeMillis()).toEntity())
    }

    suspend fun deleteCustom(id: Long) = dao.deleteCustomById(id)

    private fun SkillEntity.toDomain() = Skill(
        id = id,
        name = name,
        description = description,
        instructions = instructions,
        actionType = SafeActionType.fromWireName(actionType),
        isEnabled = isEnabled,
        isBuiltIn = isBuiltIn,
        updatedAtMillis = updatedAtMillis
    )

    private fun Skill.toEntity() = SkillEntity(
        id = id,
        name = name,
        description = description,
        instructions = instructions,
        actionType = actionType?.wireName,
        isEnabled = isEnabled,
        isBuiltIn = isBuiltIn,
        updatedAtMillis = updatedAtMillis
    )
}

class ReminderRepository(private val dao: ReminderDao) {
    val remindersFlow: Flow<List<Reminder>> = dao.observeAll().map { list ->
        list.map { it.toDomain() }
    }

    suspend fun getAll(): List<Reminder> = dao.getAll().map { it.toDomain() }

    suspend fun getPendingFuture(nowMillis: Long = System.currentTimeMillis()): List<Reminder> =
        dao.getPendingFuture(nowMillis).map { it.toDomain() }

    suspend fun save(reminder: Reminder): Long {
        val entity = reminder.toEntity()
        return if (reminder.id == 0L) {
            dao.insert(entity)
        } else {
            dao.update(entity)
            reminder.id
        }
    }

    suspend fun toggleCompleted(reminder: Reminder): Reminder {
        val updated = reminder.copy(isCompleted = !reminder.isCompleted)
        dao.update(updated.toEntity())
        return updated
    }

    suspend fun deleteById(id: Long) = dao.deleteById(id)

    private fun ReminderEntity.toDomain() = Reminder(
        id = id,
        title = title,
        notes = notes,
        triggerAtMillis = triggerAtMillis,
        isCompleted = isCompleted,
        createdAtMillis = createdAtMillis
    )

    private fun Reminder.toEntity() = ReminderEntity(
        id = id,
        title = title,
        notes = notes,
        triggerAtMillis = triggerAtMillis,
        isCompleted = isCompleted,
        createdAtMillis = createdAtMillis
    )
}

class ActivityLogRepository(private val dao: ActivityLogDao) {
    val logsFlow: Flow<List<ActivityLogItem>> = dao.observeRecent().map { list ->
        list.map {
            ActivityLogItem(
                id = it.id,
                timestampMillis = it.timestampMillis,
                agentName = it.agentName,
                actionName = it.actionName,
                status = it.status,
                details = it.details
            )
        }
    }

    suspend fun log(agentName: String, actionName: String, status: String, details: String) {
        val safeDetails = details
            .replace(Regex("AIza[0-9A-Za-z_\\-]{10,}"), "[REDACTED_KEY]")
            .replace(Regex("(sk-|gsk_|tvly-|Bearer\\s+)[0-9A-Za-z_\\-]{8,}"), "[REDACTED_KEY]")
            .take(300)
        dao.insert(
            ActivityLogEntity(
                timestampMillis = System.currentTimeMillis(),
                agentName = agentName,
                actionName = actionName,
                status = status,
                details = safeDetails
            )
        )
        dao.trimOld()
    }

    suspend fun clearAll() = dao.clearAll()
}

class SafeFolderRepository(private val dao: SafeFolderDao) {
    val foldersFlow: Flow<List<SafeFolderItem>> = dao.observeAll().map { list ->
        list.map { it.toDomain() }
    }

    suspend fun getAll(): List<SafeFolderItem> = dao.getAll().map { it.toDomain() }

    suspend fun upsert(treeUri: String, displayName: String): Long {
        val existing = dao.getByTreeUri(treeUri)
        if (existing != null) return existing.id
        return dao.insert(
            SafeFolderEntity(
                treeUri = treeUri,
                displayName = displayName,
                addedAtMillis = System.currentTimeMillis()
            )
        )
    }

    suspend fun deleteById(id: Long) = dao.deleteById(id)

    private fun SafeFolderEntity.toDomain() = SafeFolderItem(
        id = id,
        treeUri = treeUri,
        displayName = displayName,
        addedAtMillis = addedAtMillis
    )
}

class BackgroundTaskRepository(private val dao: BackgroundTaskDao) {
    val tasksFlow: Flow<List<BackgroundTaskItem>> = dao.observeAll().map { list ->
        list.map { it.toDomain() }
    }

    suspend fun getAll(): List<BackgroundTaskItem> = dao.getAll().map { it.toDomain() }

    suspend fun getById(id: Long): BackgroundTaskItem? = dao.getById(id)?.toDomain()

    suspend fun save(item: BackgroundTaskItem): Long {
        val entity = item.toEntity()
        return if (item.id == 0L) {
            dao.insert(entity)
        } else {
            dao.update(entity)
            item.id
        }
    }

    suspend fun toggleEnabled(item: BackgroundTaskItem): BackgroundTaskItem {
        val updated = item.copy(isEnabled = !item.isEnabled)
        dao.update(updated.toEntity())
        return updated
    }

    suspend fun recordRun(id: Long, status: String, summary: String) {
        val existing = dao.getById(id) ?: return
        dao.update(
            existing.copy(
                lastRunAtMillis = System.currentTimeMillis(),
                lastRunStatus = status,
                lastRunSummary = summary.take(260)
            )
        )
    }

    suspend fun deleteById(id: Long) = dao.deleteById(id)

    private fun BackgroundTaskEntity.toDomain() = BackgroundTaskItem(
        id = id,
        title = title,
        taskType = BackgroundTaskType.fromWireName(taskType),
        promptOrTopic = promptOrTopic,
        intervalMinutes = intervalMinutes,
        isEnabled = isEnabled,
        requiresNetwork = requiresNetwork,
        lastRunAtMillis = lastRunAtMillis,
        lastRunStatus = lastRunStatus,
        lastRunSummary = lastRunSummary,
        createdAtMillis = createdAtMillis
    )

    private fun BackgroundTaskItem.toEntity() = BackgroundTaskEntity(
        id = id,
        title = title,
        taskType = taskType.wireName,
        promptOrTopic = promptOrTopic,
        intervalMinutes = intervalMinutes,
        isEnabled = isEnabled,
        requiresNetwork = requiresNetwork,
        lastRunAtMillis = lastRunAtMillis,
        lastRunStatus = lastRunStatus,
        lastRunSummary = lastRunSummary,
        createdAtMillis = createdAtMillis
    )
}
