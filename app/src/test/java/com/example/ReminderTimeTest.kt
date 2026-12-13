package com.example

import com.example.reminders.ReminderDelayPreset
import com.example.reminders.ReminderTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReminderTimeTest {
    @Test
    fun computeTriggerMillis_calculatesPresetOffsetsAccurately() {
        val now = 1_700_000_000_000L
        assertEquals(now + 15 * 60_000L, ReminderTime.computeTriggerMillis(now, ReminderDelayPreset.MIN_15))
        assertEquals(now + 60 * 60_000L, ReminderTime.computeTriggerMillis(now, ReminderDelayPreset.HOUR_1))
        assertEquals(now + 180 * 60_000L, ReminderTime.computeTriggerMillis(now, ReminderDelayPreset.HOUR_3))
    }

    @Test
    fun isFuture_checksBufferThreshold() {
        val now = 1_700_000_000_000L
        assertTrue(ReminderTime.isFuture(now + 10_000L, now))
        assertFalse(ReminderTime.isFuture(now + 1_000L, now))
        assertFalse(ReminderTime.isFuture(now - 5_000L, now))
    }
}
