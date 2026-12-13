package com.example.ai

import com.example.data.model.AppLanguage

enum class AiraAgentRole(
    val id: String,
    val titleEn: String,
    val titleUr: String,
    val roleGuidance: String
) {
    PERSONAL(
        id = "personal",
        titleEn = "Personal Assistant",
        titleUr = "ذاتی اسسٹنٹ",
        roleGuidance = "Handle everyday conversation, memory recall, device status, and quick personal tasks clearly."
    ),
    RESEARCH(
        id = "research",
        titleEn = "Research Agent",
        titleUr = "ریسرچ ایجنٹ",
        roleGuidance = "Use web_search to verify up-to-date facts, news, weather, or prices and cite verified sources."
    ),
    CODING(
        id = "coding",
        titleEn = "Coding Agent",
        titleUr = "کوڈنگ ایجنٹ",
        roleGuidance = "Write clean, well-structured, bug-free code, explain errors accurately, and verify logic step by step."
    ),
    WEB_MCP(
        id = "web_mcp",
        titleEn = "Web & MCP Agent",
        titleUr = "ویب اور MCP ایجنٹ",
        roleGuidance = "Coordinate web_search and remote mcp_call tools safely; verify tool output before reporting success."
    ),
    TASK_MANAGER(
        id = "task_manager",
        titleEn = "Task Manager Agent",
        titleUr = "ٹاسک مینیجر",
        roleGuidance = "Break goals into tasks, schedule reminders with create_reminder, check list_reminders, and send alerts."
    ),
    CREATIVE_VISION(
        id = "creative_vision",
        titleEn = "Vision & Image Agent",
        titleUr = "امیج اور ویژن ایجنٹ",
        roleGuidance = "Analyze attached images accurately or use generate_image when the user requests creating an image."
    ),
    HR_SALES(
        id = "hr_sales",
        titleEn = "HR & Sales Agent",
        titleUr = "HR اور سیلز ایجنٹ",
        roleGuidance = "Draft clear HR scorecards/notices or WhatsApp sales follow-ups, log leads in memory, and offer [ACTION:share_text|...]."
    )
}

object AgentCoordinator {
    fun selectAgent(prompt: String, hasImage: Boolean, hasMcpTools: Boolean): AiraAgentRole {
        val lower = prompt.lowercase()
        if (hasImage || lower.contains("generate image") || lower.contains("create image") ||
            lower.contains("draw ") || prompt.contains("تصویر بنا") || prompt.contains("امیج بنا")
        ) {
            return AiraAgentRole.CREATIVE_VISION
        }
        if (hasMcpTools && (lower.contains("mcp") || lower.contains("crm") || lower.contains("workflow"))) {
            return AiraAgentRole.WEB_MCP
        }
        if (lower.contains("code") || lower.contains("kotlin") || lower.contains("python") ||
            lower.contains("bug") || lower.contains("error") || lower.contains("function") ||
            prompt.contains("کوڈ") || prompt.contains("پروگرامنگ")
        ) {
            return AiraAgentRole.CODING
        }
        if (lower.contains("search") || lower.contains("news") || lower.contains("weather") ||
            lower.contains("price") || lower.contains("rate") || lower.contains("research") ||
            prompt.contains("خبر") || prompt.contains("موسم") || prompt.contains("ریٹ") || prompt.contains("تلاش") || prompt.contains("ریسرچ")
        ) {
            return AiraAgentRole.RESEARCH
        }
        if (lower.contains("remind") || lower.contains("schedule") || lower.contains("alarm") ||
            lower.contains("task") || lower.contains("plan") ||
            prompt.contains("یاد دہانی") || prompt.contains("الارم") || prompt.contains("پلان")
        ) {
            return AiraAgentRole.TASK_MANAGER
        }
        if (lower.contains("sales") || lower.contains("lead") || lower.contains("interview") ||
            lower.contains("hr") || lower.contains("pitch") || lower.contains("whatsapp") ||
            prompt.contains("سیلز") || prompt.contains("ایچ آر") || prompt.contains("کلائنٹ")
        ) {
            return AiraAgentRole.HR_SALES
        }
        return AiraAgentRole.PERSONAL
    }

    fun localizedTitle(role: AiraAgentRole, language: AppLanguage): String =
        if (language == AppLanguage.URDU) role.titleUr else role.titleEn
}
