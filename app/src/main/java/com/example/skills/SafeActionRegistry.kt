package com.example.skills

import com.example.data.model.SafeActionType

object SafeActionRegistry {
    private val allowedTypes: Set<SafeActionType> = setOf(
        SafeActionType.WEB_SEARCH,
        SafeActionType.SAVE_NOTE,
        SafeActionType.CREATE_REMINDER,
        SafeActionType.LIST_REMINDERS,
        SafeActionType.OPEN_SETTINGS,
        SafeActionType.DIAL_NUMBER,
        SafeActionType.SET_CLOCK_ALARM,
        SafeActionType.SHARE_TEXT
    )

    fun isAllowed(wireName: String): Boolean {
        val type = SafeActionType.fromWireName(wireName) ?: return false
        return type in allowedTypes
    }

    fun sanitizePayload(raw: String, maxLen: Int = 240): String {
        val cleaned = raw
            .replace("\u0000", "")
            .replace(Regex("[\\r\\n]+"), " ")
            .trim()
        return if (cleaned.length > maxLen) cleaned.take(maxLen) else cleaned
    }
}
