package com.example.skills

import com.example.data.model.AppLanguage
import com.example.data.model.ParsedAction
import com.example.data.model.SafeActionType

data class ActionParseResult(
    val cleanText: String,
    val actions: List<ParsedAction>
)

object ActionParser {
    private val tagRegex = Regex("\\[ACTION:([a-zA-Z0-9_]+)\\|([^\\]]*)]")

    fun parse(rawText: String, language: AppLanguage = AppLanguage.URDU): ActionParseResult {
        val actions = mutableListOf<ParsedAction>()
        val cleanText = tagRegex.replace(rawText) { match ->
            val actionName = match.groupValues[1]
            val rawPayload = match.groupValues[2]
            if (SafeActionRegistry.isAllowed(actionName)) {
                val type = SafeActionType.fromWireName(actionName)
                if (type != null) {
                    val payload = SafeActionRegistry.sanitizePayload(rawPayload)
                    actions += ParsedAction(
                        type = type,
                        label = defaultLabel(type, language),
                        payload = payload
                    )
                }
            }
            ""
        }.trim()

        return ActionParseResult(cleanText = cleanText, actions = actions.distinctBy { it.type to it.payload })
    }

    fun inferLocalActionsFromPrompt(prompt: String, language: AppLanguage): List<ParsedAction> {
        val trimmed = SafeActionRegistry.sanitizePayload(prompt)
        if (trimmed.isBlank()) return emptyList()
        val lower = trimmed.lowercase()
        val list = mutableListOf<ParsedAction>()

        if (lower.contains("remind") || lower.contains("alarm") ||
            trimmed.contains("یاد دہانی") || trimmed.contains("یاد دل") || trimmed.contains("الارم")
        ) {
            list += ParsedAction(
                type = SafeActionType.CREATE_REMINDER,
                label = defaultLabel(SafeActionType.CREATE_REMINDER, language),
                payload = trimmed
            )
        }
        if (lower.contains("list reminder") || lower.contains("my reminders") ||
            trimmed.contains("یاد دہانیاں دکھ") || trimmed.contains("یاد دہانی فہرست")
        ) {
            list += ParsedAction(
                type = SafeActionType.LIST_REMINDERS,
                label = defaultLabel(SafeActionType.LIST_REMINDERS, language),
                payload = ""
            )
        }
        if (lower.contains("save note") || lower.contains("remember ") || lower.contains("note:") ||
            trimmed.contains("نوٹ") || trimmed.contains("یاد رکھ") || trimmed.contains("محفوظ")
        ) {
            list += ParsedAction(
                type = SafeActionType.SAVE_NOTE,
                label = defaultLabel(SafeActionType.SAVE_NOTE, language),
                payload = trimmed
            )
        }
        if (lower.contains("search") || lower.contains("google") || lower.contains("look up") ||
            trimmed.contains("تلاش") || trimmed.contains("سرچ")
        ) {
            list += ParsedAction(
                type = SafeActionType.WEB_SEARCH,
                label = defaultLabel(SafeActionType.WEB_SEARCH, language),
                payload = trimmed
            )
        }
        if (lower.contains("settings") || trimmed.contains("سیٹنگز")) {
            list += ParsedAction(
                type = SafeActionType.OPEN_SETTINGS,
                label = defaultLabel(SafeActionType.OPEN_SETTINGS, language),
                payload = ""
            )
        }
        return list.distinctBy { it.type }
    }

    fun defaultLabel(type: SafeActionType, language: AppLanguage): String = when (language) {
        AppLanguage.URDU -> when (type) {
            SafeActionType.WEB_SEARCH -> "ویب سرچ"
            SafeActionType.OPEN_URL -> "براؤزر میں کھولیں"
            SafeActionType.YOUTUBE_SEARCH -> "یوٹیوب سرچ"
            SafeActionType.MAPS_SEARCH -> "نقشہ (Maps) تلاش"
            SafeActionType.SAVE_NOTE -> "یادداشت میں محفوظ کریں"
            SafeActionType.CREATE_REMINDER -> "یاد دہانی بنائیں"
            SafeActionType.LIST_REMINDERS -> "یاد دہانیاں دیکھیں"
            SafeActionType.OPEN_SETTINGS -> "سیٹنگز کھولیں"
            SafeActionType.DIAL_NUMBER -> "فون ڈائلر کھولیں"
            SafeActionType.SEND_SMS -> "SMS بھیجیں"
            SafeActionType.OPEN_WHATSAPP -> "واٹس ایپ کھولیں"
            SafeActionType.SET_CLOCK_ALARM -> "فون الارم سیٹ کریں"
            SafeActionType.SET_TIMER -> "ٹائمر شروع کریں"
            SafeActionType.TOGGLE_FLASHLIGHT -> "فلیش لائٹ جلائیں/بجھائیں"
            SafeActionType.OPEN_APP -> "ایپ کھولیں"
            SafeActionType.OPEN_SYSTEM_PANEL -> "سسٹم پینل کھولیں"
            SafeActionType.SHARE_TEXT -> "میسج / شیئر بھیجیں"
        }
        AppLanguage.ENGLISH, AppLanguage.HINDI -> when (type) {
            SafeActionType.WEB_SEARCH -> "Search Web"
            SafeActionType.OPEN_URL -> "Open Website"
            SafeActionType.YOUTUBE_SEARCH -> "YouTube Search"
            SafeActionType.MAPS_SEARCH -> "Maps Search"
            SafeActionType.SAVE_NOTE -> "Save Note"
            SafeActionType.CREATE_REMINDER -> "Create Reminder"
            SafeActionType.LIST_REMINDERS -> "Show Reminders"
            SafeActionType.OPEN_SETTINGS -> "Open Settings"
            SafeActionType.DIAL_NUMBER -> "Open Dialer"
            SafeActionType.SEND_SMS -> "Send SMS"
            SafeActionType.OPEN_WHATSAPP -> "Open WhatsApp"
            SafeActionType.SET_CLOCK_ALARM -> "Set Phone Alarm"
            SafeActionType.SET_TIMER -> "Start Timer"
            SafeActionType.TOGGLE_FLASHLIGHT -> "Toggle Flashlight"
            SafeActionType.OPEN_APP -> "Open App"
            SafeActionType.OPEN_SYSTEM_PANEL -> "System Control Panel"
            SafeActionType.SHARE_TEXT -> "Send / Share Text"
        }
    }
}
