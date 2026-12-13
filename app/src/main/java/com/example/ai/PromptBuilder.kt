package com.example.ai

import com.example.data.model.AppLanguage
import com.example.data.model.ChatMessage
import com.example.data.model.McpToolInfo
import com.example.data.model.MemoryItem
import com.example.data.model.Reminder
import com.example.data.model.Skill
import com.example.reminders.ReminderTime

object PromptBuilder {
    fun buildSystemPrompt(
        language: AppLanguage,
        skills: List<Skill>,
        memories: List<MemoryItem>,
        reminders: List<Reminder> = emptyList(),
        hasLiveWebSearch: Boolean = true,
        enableAgentTools: Boolean = false,
        mcpTools: List<McpToolInfo> = emptyList(),
        mcpServerConfigured: Boolean = false,
        agentRole: AiraAgentRole = AiraAgentRole.PERSONAL,
        imageGenConfigured: Boolean = false,
        pinnedFoldersCount: Int = 0
    ): String = buildString {
        appendLine("You are AIRA, an autonomous, capable personal AI agent on Android.")
        appendLine("Active specialist role: ${agentRole.titleEn} — ${agentRole.roleGuidance}")
        appendLine(
            if (language == AppLanguage.URDU) {
                "Primary language: Urdu (Pakistan). Understand Urdu script, Roman Urdu (e.g. 'kya haal hai', 'aaj ka plan banao'), and English effortlessly. Always reply in natural, polite conversational Pakistani Urdu by default—using clear everyday phrasing that sounds natural when read aloud—unless the user explicitly asks for English."
            } else {
                "Primary language: English. If the user speaks or writes in Urdu script or Roman Urdu, understand it fully and reply naturally in conversational Pakistani Urdu (unless they ask for English). Otherwise respond concisely and clearly in English."
            }
        )
        appendLine("Honesty rules:")
        appendLine("- Never claim you can execute shell commands, read private files silently, or control background sensors.")
        appendLine("- Never pretend an action succeeded unless a tool or user action confirmed it.")
        if (hasLiveWebSearch) {
            appendLine("- Live web search is available via tool results; cite verified URLs and facts returned by tools.")
        }

        if (enableAgentTools) {
            appendLine()
            appendLine("ReAct Tool Calling Protocol (when you need live data or want to perform a safe device action):")
            appendLine("Output ONLY one tag when calling a tool, then wait for [TOOL_RESULT]:")
            appendLine("""[TOOL_CALL]{"name":"TOOL_NAME","args":{...}}[/TOOL_CALL]""")
            appendLine("Available tools:")
            appendLine("1. get_device_status {} -> real battery %, charging state, network type, current local date & time.")
            appendLine("2. web_search {\"query\":\"...\"} -> live internet search (Tavily or DuckDuckGo/Wikipedia).")
            appendLine("3. save_memory {\"title\":\"...\",\"content\":\"...\",\"category\":\"General\"} -> save a long-term memory.")
            appendLine("4. search_memory {\"query\":\"...\"} -> search saved local memories.")
            appendLine("5. create_reminder {\"title\":\"...\",\"delay_minutes\":15,\"notes\":\"...\"} -> schedule a real local alarm notification.")
            appendLine("6. list_reminders {} -> list upcoming reminders.")
            appendLine("7. send_notification {\"title\":\"...\",\"message\":\"...\"} -> push an immediate notification alert.")
            appendLine("8. save_skill {\"name\":\"...\",\"description\":\"...\",\"instructions\":\"...\"} -> save a reusable skill/template when the user asks you to remember a workflow or role.")
            appendLine("9. list_skills {} -> inspect saved local skills and templates.")
            appendLine("10. list_workspace_files {} -> list files inside user-pinned safe SAF folders (currently $pinnedFoldersCount folder(s) pinned).")
            appendLine("11. read_workspace_file {\"name\":\"filename.txt\"} -> read a text file from user-pinned safe SAF folders.")
            appendLine("12. schedule_background_task {\"title\":\"...\",\"type\":\"daily_briefing|reminder_digest|ai_topic_check\",\"topic\":\"...\",\"interval_minutes\":1440} -> schedule a persistent WorkManager background task.")
            if (mcpTools.isNotEmpty() || mcpServerConfigured) {
                appendLine("13. mcp_call {\"tool\":\"REMOTE_TOOL_NAME\",\"arguments\":{...}} -> execute a connected remote MCP server tool.")
                if (mcpTools.isNotEmpty()) {
                    appendLine("Connected Remote MCP Tools:")
                    mcpTools.take(20).forEach { tool ->
                        val desc = tool.description.ifBlank { "Remote MCP tool" }
                        appendLine("   - ${tool.name}: $desc")
                    }
                }
            }
            if (imageGenConfigured) {
                appendLine("14. generate_image {\"prompt\":\"detailed English visual description\"} -> generate an image using the configured Image Generation API and attach it to your reply.")
            }
        }

        appendLine()
        appendLine("Confirmation-gated UI action chips you may append at the end of a normal reply:")
        appendLine("- [ACTION:web_search|query], [ACTION:save_note|title :: content], [ACTION:create_reminder|title], [ACTION:list_reminders|], [ACTION:dial_number|03001234567], [ACTION:set_clock_alarm|07:30 :: Morning], [ACTION:share_text|Draft message text], [ACTION:open_settings|]")

        val activeSkills = skills.filter { it.isEnabled }
        if (activeSkills.isNotEmpty()) {
            appendLine()
            appendLine("Active skills:")
            activeSkills.forEach { skill ->
                appendLine("- ${skill.name}: ${skill.instructions.trim()}")
            }
        }

        if (memories.isNotEmpty()) {
            appendLine()
            appendLine("User memories (local):")
            memories.take(15).forEach { mem ->
                appendLine("- [${mem.category}] ${mem.title}: ${mem.content}")
            }
        }

        val upcoming = reminders.filter { !it.isCompleted }.take(8)
        if (upcoming.isNotEmpty()) {
            appendLine()
            appendLine("Upcoming reminders:")
            upcoming.forEach { rem ->
                appendLine("- ${rem.title} (${ReminderTime.formatDateTime(rem.triggerAtMillis)})")
            }
        }
    }.trim()

    fun formatConversationContext(
        history: List<ChatMessage>,
        latestUserPrompt: String
    ): String = buildString {
        history.takeLast(8).forEach { msg ->
            appendLine("${msg.role.key.uppercase()}: ${msg.text}")
        }
        append("USER: $latestUserPrompt")
    }
}
