package com.example.reminders

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

enum class ReminderDelayPreset(val minutes: Long) {
    MIN_15(15L),
    HOUR_1(60L),
    HOUR_3(180L),
    TOMORROW_9AM(-1L)
}

object ReminderTime {
    fun computeTriggerMillis(nowMillis: Long, preset: ReminderDelayPreset): Long {
        if (preset != ReminderDelayPreset.TOMORROW_9AM) {
            return nowMillis + preset.minutes * 60_000L
        }
        val cal = Calendar.getInstance().apply {
            timeInMillis = nowMillis
            add(Calendar.DAY_OF_YEAR, 1)
            set(Calendar.HOUR_OF_DAY, 9)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        return cal.timeInMillis
    }

    fun isFuture(triggerAtMillis: Long, nowMillis: Long = System.currentTimeMillis()): Boolean =
        triggerAtMillis > nowMillis + 5_000L

    fun formatDateTime(millis: Long, locale: Locale = Locale.getDefault()): String {
        val sdf = SimpleDateFormat("dd MMM, hh:mm a", locale)
        return sdf.format(Date(millis))
    }
}
