package com.example.automation

import com.example.data.model.AppLanguage
import com.example.data.model.BackgroundTaskType
import com.example.data.model.Reminder
import com.example.reminders.ReminderTime

object TaskScheduleHelper {
    const val MIN_PERIODIC_MINUTES = 15L

    fun uniqueWorkName(taskId: Long): String = "aira_bg_task_$taskId"

    fun clampPeriodicMinutes(minutes: Long): Long = minutes.coerceAtLeast(MIN_PERIODIC_MINUTES)

    fun formatIntervalLabel(minutes: Long, language: AppLanguage): String {
        if (minutes <= 0L) {
            return if (language == AppLanguage.URDU) "صرف ایک بار" else "One-time"
        }
        val clamped = clampPeriodicMinutes(minutes)
        return when {
            clamped < 60L -> if (language == AppLanguage.URDU) "ہر $clamped منٹ" else "Every $clamped min"
            clamped == 60L -> if (language == AppLanguage.URDU) "ہر 1 گھنٹے" else "Every 1 hour"
            clamped % 60L == 0L -> {
                val hrs = clamped / 60L
                if (hrs == 24L) {
                    if (language == AppLanguage.URDU) "روزانہ" else "Daily"
                } else {
                    if (language == AppLanguage.URDU) "ہر $hrs گھنٹے" else "Every $hrs hours"
                }
            }
            else -> if (language == AppLanguage.URDU) "ہر $clamped منٹ" else "Every $clamped min"
        }
    }

    fun taskTypeLabel(type: BackgroundTaskType, language: AppLanguage): String = when (type) {
        BackgroundTaskType.DAILY_BRIEFING ->
            if (language == AppLanguage.URDU) "اسٹیٹس اور یاد دہانی بریفنگ" else "Status & Reminder Briefing"
        BackgroundTaskType.REMINDER_DIGEST ->
            if (language == AppLanguage.URDU) "آنے والی یاد دہانیوں کا خلاصہ" else "Upcoming Reminders Digest"
        BackgroundTaskType.AI_TOPIC_CHECK ->
            if (language == AppLanguage.URDU) "AI / ویب ٹاپک اپڈیٹ" else "AI / Web Topic Check"
    }

    fun buildOfflineBriefing(
        language: AppLanguage,
        pendingReminders: List<Reminder>,
        batteryPercent: Int,
        isCharging: Boolean
    ): String {
        val batteryLine = if (batteryPercent >= 0) {
            if (language == AppLanguage.URDU) {
                "بیٹری: $batteryPercent%" + if (isCharging) " (چارج ہو رہا ہے)" else ""
            } else {
                "Battery: $batteryPercent%" + if (isCharging) " (Charging)" else ""
            }
        } else ""

        if (pendingReminders.isEmpty()) {
            return if (language == AppLanguage.URDU) {
                listOf("کوئی باقی یاد دہانی نہیں ہے۔", batteryLine)
                    .filter { it.isNotBlank() }
                    .joinToString(" | ")
            } else {
                listOf("No pending reminders.", batteryLine)
                    .filter { it.isNotBlank() }
                    .joinToString(" | ")
            }
        }

        val topTitles = pendingReminders.take(3).joinToString("، ") {
            "${it.title} (${ReminderTime.formatDateTime(it.triggerAtMillis)})"
        }
        return if (language == AppLanguage.URDU) {
            listOf("${pendingReminders.size} باقی یاد دہانیاں: $topTitles", batteryLine)
                .filter { it.isNotBlank() }
                .joinToString("\n")
        } else {
            listOf("${pendingReminders.size} pending reminders: $topTitles", batteryLine)
                .filter { it.isNotBlank() }
                .joinToString("\n")
        }
    }
}
