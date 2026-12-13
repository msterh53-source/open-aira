package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "chat_messages")
data class ChatMessageEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val role: String,
    val text: String,
    val timestampMillis: Long,
    val hasImage: Boolean = false,
    val generatedImagePath: String? = null,
    val isError: Boolean = false,
    val isNotConfiguredError: Boolean = false,
    val errorDetails: String? = null,
    val actionChipsJson: String = "[]"
)

@Entity(tableName = "memory_items")
data class MemoryItemEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val content: String,
    val category: String,
    val updatedAtMillis: Long
)

@Entity(tableName = "skills")
data class SkillEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val description: String,
    val instructions: String,
    val actionType: String? = null,
    val isEnabled: Boolean,
    val isBuiltIn: Boolean,
    val updatedAtMillis: Long
)

@Entity(tableName = "reminders")
data class ReminderEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val notes: String,
    val triggerAtMillis: Long,
    val isCompleted: Boolean,
    val createdAtMillis: Long
)

@Entity(tableName = "activity_logs")
data class ActivityLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val timestampMillis: Long,
    val agentName: String,
    val actionName: String,
    val status: String,
    val details: String
)

@Entity(tableName = "safe_folders")
data class SafeFolderEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val treeUri: String,
    val displayName: String,
    val addedAtMillis: Long
)

@Entity(tableName = "background_tasks")
data class BackgroundTaskEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val taskType: String,
    val promptOrTopic: String,
    val intervalMinutes: Long,
    val isEnabled: Boolean,
    val requiresNetwork: Boolean,
    val lastRunAtMillis: Long? = null,
    val lastRunStatus: String = "NEVER",
    val lastRunSummary: String = "",
    val createdAtMillis: Long
)
