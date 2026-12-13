package com.example

import com.example.ai.OfflineCommandEngine
import com.example.ai.PromptBuilder
import com.example.automation.TaskScheduleHelper
import com.example.data.model.AppLanguage
import com.example.data.model.BackgroundTaskType
import com.example.data.model.Reminder
import com.example.files.SafeFileManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class Phase2Tests {

    @Test
    fun offlineCommandPrefix_stripsCaseInsensitivePrefixesCleanly() {
        val prefixes = listOf("یاد رکھو", "محفوظ کرو", "نوٹ:", "save note", "remember ")
        assertEquals("buy milk tomorrow", OfflineCommandEngine.stripCommandPrefix("Remember buy milk tomorrow", prefixes))
        assertEquals("call Ali at 5pm", OfflineCommandEngine.stripCommandPrefix("Save Note: call Ali at 5pm", prefixes))
        assertEquals("کل میٹنگ ہے", OfflineCommandEngine.stripCommandPrefix("یاد رکھو: کل میٹنگ ہے", prefixes))
        assertNull(OfflineCommandEngine.stripCommandPrefix("What is the time?", prefixes))
    }

    @Test
    fun safeFileManager_helpersSanitizeCheckReadableAndTruncate() {
        assertTrue(SafeFileManager.isReadableTextFile("notes.md", "text/markdown"))
        assertTrue(SafeFileManager.isReadableTextFile("config.json", "application/json"))
        assertFalse(SafeFileManager.isReadableTextFile("photo.png", "image/png"))

        assertEquals("my_notes.txt", SafeFileManager.sanitizeFileName("my:notes", ".txt"))
        assertEquals("readme.md", SafeFileManager.sanitizeFileName("readme.md", ".txt"))
        assertEquals("512 B", SafeFileManager.formatFileSize(512L))
        assertEquals("2.0 KB", SafeFileManager.formatFileSize(2048L))

        val longText = "a".repeat(120)
        val truncated = SafeFileManager.truncateForAi(longText, maxChars = 50)
        assertTrue(truncated.startsWith("a".repeat(50)))
        assertTrue(truncated.contains("truncated 70 chars"))
    }

    @Test
    fun taskScheduleHelper_clampsIntervalsAndBuildsOfflineBriefing() {
        assertEquals(15L, TaskScheduleHelper.clampPeriodicMinutes(5L))
        assertEquals(60L, TaskScheduleHelper.clampPeriodicMinutes(60L))
        assertEquals("aira_bg_task_42", TaskScheduleHelper.uniqueWorkName(42L))
        assertEquals("Daily", TaskScheduleHelper.formatIntervalLabel(1440L, AppLanguage.ENGLISH))
        assertEquals("روزانہ", TaskScheduleHelper.formatIntervalLabel(1440L, AppLanguage.URDU))
        assertEquals(BackgroundTaskType.AI_TOPIC_CHECK, BackgroundTaskType.fromWireName("ai_topic_check"))

        val briefing = TaskScheduleHelper.buildOfflineBriefing(
            language = AppLanguage.ENGLISH,
            pendingReminders = listOf(
                Reminder(id = 1, title = "Pay bill", triggerAtMillis = 1_760_000_000_000L)
            ),
            batteryPercent = 82,
            isCharging = false
        )
        assertTrue(briefing.contains("1 pending reminders"))
        assertTrue(briefing.contains("Pay bill"))
        assertTrue(briefing.contains("Battery: 82%"))
    }

    @Test
    fun promptBuilder_includesPhase2WorkspaceAndBackgroundTools() {
        val prompt = PromptBuilder.buildSystemPrompt(
            language = AppLanguage.ENGLISH,
            skills = emptyList(),
            memories = emptyList(),
            enableAgentTools = true,
            pinnedFoldersCount = 2
        )
        assertTrue(prompt.contains("list_workspace_files"))
        assertTrue(prompt.contains("2 folder(s) pinned"))
        assertTrue(prompt.contains("read_workspace_file"))
        assertTrue(prompt.contains("schedule_background_task"))
    }
}
