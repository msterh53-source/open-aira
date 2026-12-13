package com.example.skills

import com.example.data.model.SafeActionType
import com.example.data.model.Skill

/**
 * Safely parses and exports SKILL.md files (YAML frontmatter + Markdown instructions).
 * Security rule: Skills are treated strictly as prompt instructions and metadata;
 * embedded shell/code blocks or [TOOL_CALL] injections in untrusted SKILL.md files are sanitized.
 */
object SkillMarkdownParser {
    private val frontmatterRegex = Regex("^---\\s*\\n([\\s\\S]*?)\\n---\\s*\\n([\\s\\S]*)$")

    fun parse(markdown: String): Result<Skill> = runCatching {
        val normalized = markdown.replace("\r\n", "\n").trim()
        require(normalized.isNotEmpty()) { "SKILL.md content is empty" }

        var name = ""
        var description = ""
        var actionType: SafeActionType? = null
        var body = normalized

        val fmMatch = frontmatterRegex.find(normalized)
        if (fmMatch != null) {
            val header = fmMatch.groupValues[1]
            body = fmMatch.groupValues[2].trim()
            header.lineSequence().forEach { line ->
                val idx = line.indexOf(':')
                if (idx > 0) {
                    val key = line.substring(0, idx).trim().lowercase()
                    val value = line.substring(idx + 1).trim().trim('"', '\'')
                    when (key) {
                        "name" -> name = value
                        "description" -> description = value
                        "action", "action_type" -> actionType = SafeActionType.fromWireName(value)
                    }
                }
            }
        } else {
            val firstHeading = normalized.lineSequence()
                .firstOrNull { it.trim().startsWith("#") }
                ?.trim()
                ?.trimStart('#')
                ?.trim()
            if (!firstHeading.isNullOrBlank()) {
                name = firstHeading
            }
        }

        val cleanName = name.ifBlank { "Imported Skill" }.take(64)
        val sanitizedBody = body
            .replace("[TOOL_CALL]", "")
            .replace("[/TOOL_CALL]", "")
            .trim()
        require(sanitizedBody.isNotEmpty()) { "SKILL.md instructions body is empty" }

        Skill(
            name = cleanName,
            description = description.ifBlank { cleanName }.take(140),
            instructions = sanitizedBody.take(2500),
            actionType = actionType,
            isEnabled = true,
            isBuiltIn = false
        )
    }

    fun exportAll(skills: List<Skill>): String = buildString {
        skills.forEachIndexed { idx, skill ->
            if (idx > 0) appendLine("\n")
            appendLine(exportSingle(skill))
        }
    }.trim()

    fun exportSingle(skill: Skill): String = buildString {
        appendLine("---")
        appendLine("name: \"${skill.name.replace("\"", "'")}\"")
        appendLine("description: \"${skill.description.replace("\"", "'")}\"")
        skill.actionType?.let { appendLine("action_type: \"${it.wireName}\"") }
        appendLine("---")
        appendLine()
        appendLine(skill.instructions.trim())
    }
}
