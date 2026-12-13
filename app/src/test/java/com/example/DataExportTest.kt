package com.example

import com.example.data.model.AppLanguage
import com.example.data.model.AppSettings
import com.example.data.model.ChatMessage
import com.example.data.model.MemoryItem
import com.example.data.model.MessageRole
import com.example.data.model.Reminder
import com.example.data.model.Skill
import com.example.data.model.ThemeMode
import com.example.privacy.DataExport
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DataExportTest {
    @Test
    fun memoriesJson_roundTripsCleanly() {
        val items = listOf(
            MemoryItem(title = "Tea", content = "Kashmiri chai \"special\"\nwithout extra sugar", category = "Food"),
            MemoryItem(title = "Language", content = "اردو (پاکستان)", category = "Preference")
        )

        val json = DataExport.exportMemoriesJson(items)
        val parsed = DataExport.parseMemoriesJson(json)

        assertEquals(2, parsed.size)
        assertEquals("Tea", parsed[0].title)
        assertEquals("Kashmiri chai \"special\"\nwithout extra sugar", parsed[0].content)
        assertEquals("Food", parsed[0].category)
        assertEquals("Language", parsed[1].title)
        assertEquals("اردو (پاکستان)", parsed[1].content)
    }

    @Test
    fun fullBackupJson_containsChatMemoriesSkillsRemindersSettings() {
        val json = DataExport.exportAllJson(
            chatMessages = listOf(ChatMessage(role = MessageRole.USER, text = "سلام")),
            memories = listOf(MemoryItem(title = "M1", content = "C1")),
            skills = listOf(Skill(name = "S1", description = "D1", instructions = "I1")),
            reminders = listOf(Reminder(title = "R1", triggerAtMillis = 123456L)),
            settings = AppSettings(setupCompleted = true, language = AppLanguage.URDU, themeMode = ThemeMode.SYSTEM)
        )

        assertTrue(json.contains("\"chatMessages\""))
        assertTrue(json.contains("\"memories\""))
        assertTrue(json.contains("\"skills\""))
        assertTrue(json.contains("\"reminders\""))
        assertTrue(json.contains("\"settings\""))
    }
}
