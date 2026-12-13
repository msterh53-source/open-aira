package com.example.privacy

import com.example.data.model.AppSettings
import com.example.data.model.ChatMessage
import com.example.data.model.MemoryItem
import com.example.data.model.Reminder
import com.example.data.model.Skill

object DataExport {
    private const val EXPORT_VERSION = 1

    fun exportMemoriesJson(memories: List<MemoryItem>): String = buildString {
        appendLine("{")
        appendLine("  \"version\": $EXPORT_VERSION,")
        appendLine("  \"type\": \"jarvis_memories\",")
        appendLine("  \"exportedAtMillis\": ${System.currentTimeMillis()},")
        append("  \"memories\": ")
        append(memoriesToJsonArray(memories, indent = "  "))
        appendLine()
        append("}")
    }

    fun parseMemoriesJson(jsonText: String): List<MemoryItem> {
        val trimmed = jsonText.trim()
        if (trimmed.isEmpty()) return emptyList()

        val arraySlice = if (trimmed.startsWith("[")) {
            trimmed
        } else {
            val keyIdx = trimmed.indexOf("\"memories\"")
            if (keyIdx < 0) return emptyList()
            val openBracket = trimmed.indexOf('[', keyIdx)
            if (openBracket < 0) return emptyList()
            extractBalanced(trimmed, openBracket, '[', ']') ?: return emptyList()
        }

        val objects = splitTopLevelObjects(arraySlice)
        return objects.mapNotNull { obj ->
            val fields = parseFlatJsonObject(obj)
            val title = fields["title"]?.trim().orEmpty()
            val content = fields["content"]?.trim().orEmpty()
            if (title.isEmpty() || content.isEmpty()) return@mapNotNull null
            MemoryItem(
                id = 0L,
                title = title,
                content = content,
                category = fields["category"]?.trim().orEmpty().ifBlank { "General" },
                updatedAtMillis = fields["updatedAtMillis"]?.toLongOrNull() ?: System.currentTimeMillis()
            )
        }
    }

    fun exportAllJson(
        chatMessages: List<ChatMessage>,
        memories: List<MemoryItem>,
        skills: List<Skill>,
        reminders: List<Reminder>,
        settings: AppSettings
    ): String = buildString {
        appendLine("{")
        appendLine("  \"version\": $EXPORT_VERSION,")
        appendLine("  \"type\": \"jarvis_full_backup\",")
        appendLine("  \"exportedAtMillis\": ${System.currentTimeMillis()},")
        appendLine("  \"settings\": {")
        appendLine("    \"language\": \"${escapeJson(settings.language.code)}\",")
        appendLine("    \"themeMode\": \"${escapeJson(settings.themeMode.key)}\",")
        appendLine("    \"ttsAutoSpeak\": ${settings.ttsAutoSpeak}")
        appendLine("  },")
        appendLine("  \"chatMessages\": [")
        chatMessages.forEachIndexed { idx, m ->
            appendLine("    {")
            appendLine("      \"role\": \"${escapeJson(m.role.key)}\",")
            appendLine("      \"text\": \"${escapeJson(m.text)}\",")
            appendLine("      \"timestampMillis\": ${m.timestampMillis},")
            appendLine("      \"hasImage\": ${m.hasImage},")
            appendLine("      \"isError\": ${m.isError}")
            append("    }")
            if (idx < chatMessages.lastIndex) append(",")
            appendLine()
        }
        appendLine("  ],")
        append("  \"memories\": ")
        append(memoriesToJsonArray(memories, indent = "  "))
        appendLine(",")
        appendLine("  \"skills\": [")
        skills.forEachIndexed { idx, s ->
            appendLine("    {")
            appendLine("      \"name\": \"${escapeJson(s.name)}\",")
            appendLine("      \"description\": \"${escapeJson(s.description)}\",")
            appendLine("      \"instructions\": \"${escapeJson(s.instructions)}\",")
            appendLine("      \"actionType\": \"${escapeJson(s.actionType?.wireName.orEmpty())}\",")
            appendLine("      \"isEnabled\": ${s.isEnabled},")
            appendLine("      \"isBuiltIn\": ${s.isBuiltIn}")
            append("    }")
            if (idx < skills.lastIndex) append(",")
            appendLine()
        }
        appendLine("  ],")
        appendLine("  \"reminders\": [")
        reminders.forEachIndexed { idx, r ->
            appendLine("    {")
            appendLine("      \"title\": \"${escapeJson(r.title)}\",")
            appendLine("      \"notes\": \"${escapeJson(r.notes)}\",")
            appendLine("      \"triggerAtMillis\": ${r.triggerAtMillis},")
            appendLine("      \"isCompleted\": ${r.isCompleted}")
            append("    }")
            if (idx < reminders.lastIndex) append(",")
            appendLine()
        }
        appendLine("  ]")
        append("}")
    }

    private fun memoriesToJsonArray(memories: List<MemoryItem>, indent: String): String = buildString {
        appendLine("[")
        memories.forEachIndexed { idx, m ->
            appendLine("$indent  {")
            appendLine("$indent    \"title\": \"${escapeJson(m.title)}\",")
            appendLine("$indent    \"content\": \"${escapeJson(m.content)}\",")
            appendLine("$indent    \"category\": \"${escapeJson(m.category)}\",")
            appendLine("$indent    \"updatedAtMillis\": ${m.updatedAtMillis}")
            append("$indent  }")
            if (idx < memories.lastIndex) append(",")
            appendLine()
        }
        append("$indent]")
    }

    private fun escapeJson(value: String): String = buildString(value.length) {
        for (ch in value) {
            when (ch) {
                '\\' -> append("\\\\")
                '"' -> append("\\\"")
                '\n' -> append("\\n")
                '\r' -> append("\\r")
                '\t' -> append("\\t")
                else -> append(ch)
            }
        }
    }

    private fun unescapeJson(value: String): String = buildString(value.length) {
        var i = 0
        while (i < value.length) {
            val ch = value[i]
            if (ch == '\\' && i + 1 < value.length) {
                when (val next = value[i + 1]) {
                    '\\' -> append('\\')
                    '"' -> append('"')
                    'n' -> append('\n')
                    'r' -> append('\r')
                    't' -> append('\t')
                    else -> append(next)
                }
                i += 2
            } else {
                append(ch)
                i++
            }
        }
    }

    private fun extractBalanced(src: String, start: Int, open: Char, close: Char): String? {
        var depth = 0
        var inString = false
        var escaped = false
        for (i in start until src.length) {
            val c = src[i]
            if (escaped) {
                escaped = false
                continue
            }
            if (c == '\\' && inString) {
                escaped = true
                continue
            }
            if (c == '"') {
                inString = !inString
                continue
            }
            if (!inString) {
                if (c == open) depth++
                else if (c == close) {
                    depth--
                    if (depth == 0) return src.substring(start, i + 1)
                }
            }
        }
        return null
    }

    private fun splitTopLevelObjects(arrayJson: String): List<String> {
        val result = mutableListOf<String>()
        var i = 0
        var inString = false
        var escaped = false
        while (i < arrayJson.length) {
            val c = arrayJson[i]
            if (escaped) {
                escaped = false
                i++
                continue
            }
            if (c == '\\' && inString) {
                escaped = true
                i++
                continue
            }
            if (c == '"') {
                inString = !inString
                i++
                continue
            }
            if (!inString && c == '{') {
                val obj = extractBalanced(arrayJson, i, '{', '}') ?: break
                result.add(obj)
                i += obj.length
                continue
            }
            i++
        }
        return result
    }

    private fun parseFlatJsonObject(objJson: String): Map<String, String> {
        val map = mutableMapOf<String, String>()
        var i = 0
        while (i < objJson.length) {
            val keyStart = objJson.indexOf('"', i)
            if (keyStart < 0) break
            val keyEnd = findClosingQuote(objJson, keyStart + 1)
            if (keyEnd < 0) break
            val key = unescapeJson(objJson.substring(keyStart + 1, keyEnd))

            val colon = objJson.indexOf(':', keyEnd + 1)
            if (colon < 0) break
            var valIdx = colon + 1
            while (valIdx < objJson.length && objJson[valIdx].isWhitespace()) valIdx++
            if (valIdx >= objJson.length) break

            if (objJson[valIdx] == '"') {
                val valEnd = findClosingQuote(objJson, valIdx + 1)
                if (valEnd < 0) break
                map[key] = unescapeJson(objJson.substring(valIdx + 1, valEnd))
                i = valEnd + 1
            } else {
                var valEnd = valIdx
                while (valEnd < objJson.length && objJson[valEnd] != ',' && objJson[valEnd] != '}') {
                    valEnd++
                }
                map[key] = objJson.substring(valIdx, valEnd).trim()
                i = valEnd + 1
            }
        }
        return map
    }

    private fun findClosingQuote(src: String, fromIndex: Int): Int {
        var i = fromIndex
        while (i < src.length) {
            if (src[i] == '\\') {
                i += 2
            } else if (src[i] == '"') {
                return i
            } else {
                i++
            }
        }
        return -1
    }
}
