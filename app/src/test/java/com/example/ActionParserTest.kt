package com.example

import com.example.data.model.AppLanguage
import com.example.data.model.SafeActionType
import com.example.skills.ActionParser
import com.example.skills.SafeActionRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ActionParserTest {
    @Test
    fun registry_allowsOnlySafeActions_andRejectsShellOrUnknown() {
        assertTrue(SafeActionRegistry.isAllowed("web_search"))
        assertTrue(SafeActionRegistry.isAllowed("save_note"))
        assertTrue(SafeActionRegistry.isAllowed("create_reminder"))
        assertTrue(SafeActionRegistry.isAllowed("list_reminders"))
        assertTrue(SafeActionRegistry.isAllowed("open_settings"))
        assertTrue(SafeActionRegistry.isAllowed("dial_number"))
        assertTrue(SafeActionRegistry.isAllowed("set_clock_alarm"))
        assertTrue(SafeActionRegistry.isAllowed("share_text"))
        assertFalse(SafeActionRegistry.isAllowed("exec_shell"))
        assertFalse(SafeActionRegistry.isAllowed("eval_js"))
    }

    @Test
    fun parse_extractsAllowedTags_andIgnoresDisallowedTags() {
        val raw = "Here is an answer [ACTION:save_note|Grocery :: Milk and eggs] [ACTION:dial_number|+923001234567] [ACTION:exec_shell|rm -rf /]"
        val result = ActionParser.parse(raw, AppLanguage.ENGLISH)

        assertEquals("Here is an answer", result.cleanText)
        assertEquals(2, result.actions.size)
        assertEquals(SafeActionType.SAVE_NOTE, result.actions[0].type)
        assertEquals("Grocery :: Milk and eggs", result.actions[0].payload)
        assertEquals(SafeActionType.DIAL_NUMBER, result.actions[1].type)
        assertEquals("+923001234567", result.actions[1].payload)
    }

    @Test
    fun inferLocalActionsFromPrompt_detectsUrduReminderAndSettings() {
        val actions = ActionParser.inferLocalActionsFromPrompt("کل صبح کی یاد دہانی اور سیٹنگز", AppLanguage.URDU)
        assertTrue(actions.any { it.type == SafeActionType.CREATE_REMINDER })
        assertTrue(actions.any { it.type == SafeActionType.OPEN_SETTINGS })
    }
}
