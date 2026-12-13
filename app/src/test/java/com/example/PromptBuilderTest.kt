package com.example

import com.example.ai.AiraAgentRole
import com.example.ai.PromptBuilder
import com.example.data.model.AppLanguage
import com.example.data.model.MemoryItem
import com.example.data.model.Skill
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PromptBuilderTest {
    @Test
    fun buildSystemPrompt_includesOnlyEnabledSkillsAndMemories() {
        val skills = listOf(
            Skill(id = 1, name = "Note Helper", description = "d", instructions = "Always structure notes", isEnabled = true),
            Skill(id = 2, name = "Disabled Skill", description = "d", instructions = "Should not appear", isEnabled = false)
        )
        val memories = listOf(
            MemoryItem(id = 1, title = "City", content = "Lahore", category = "Profile")
        )

        val prompt = PromptBuilder.buildSystemPrompt(
            language = AppLanguage.URDU,
            skills = skills,
            memories = memories,
            enableAgentTools = true,
            agentRole = AiraAgentRole.CODING,
            imageGenConfigured = true
        )

        assertTrue(prompt.contains("You are AIRA"))
        assertTrue(prompt.contains("Coding Agent"))
        assertTrue(prompt.contains("generate_image"))
        assertTrue(prompt.contains("Urdu (Pakistan)"))
        assertTrue(prompt.contains("Note Helper"))
        assertFalse(prompt.contains("Disabled Skill"))
        assertTrue(prompt.contains("Lahore"))
        assertTrue(prompt.contains("Never claim you can execute shell commands"))
    }
}
