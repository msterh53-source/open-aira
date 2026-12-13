package com.example

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.provider.DocumentsContract
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import com.example.files.SafeFileManager
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    @get:Rule
    val composeTestRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun `read string from context`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appName = context.getString(R.string.app_name)
        assertEquals("AIRA", appName)
    }

    @Test
    fun `end to end user journey across chat quick prompt and all screens without crash`() {
        composeTestRule.waitForIdle()

        // 1. Verify Chat screen launches cleanly
        composeTestRule.onNodeWithTag("chat_input_field").assertIsDisplayed()
        composeTestRule.onNodeWithTag("chat_voice_chat_button").assertIsDisplayed()

        // 2. Type and send a lightweight offline Urdu prompt (e.g., "time" / "وقت")
        composeTestRule.onNodeWithTag("chat_input_field").performTextInput("آج کی تاریخ اور وقت")
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("chat_send_button").performClick()
        composeTestRule.waitForIdle()

        // 3. Open Drawer (if compact screen) and visit every main destination
        val allNavTags = listOf(
            "nav_tab_files",
            "nav_tab_dashboard",
            "nav_tab_automations",
            "nav_tab_memory",
            "nav_tab_skills",
            "nav_tab_tasks",
            "nav_tab_settings",
            "nav_tab_privacy",
            "nav_tab_chat"
        )

        for (tag in allNavTags) {
            if (composeTestRule.onAllNodesWithTag("topbar_menu_btn").fetchSemanticsNodes().isNotEmpty()) {
                composeTestRule.onNodeWithTag("topbar_menu_btn").performClick()
                composeTestRule.waitForIdle()
            } else if (composeTestRule.onAllNodesWithTag("topbar_back_btn").fetchSemanticsNodes().isNotEmpty()) {
                composeTestRule.onNodeWithTag("topbar_back_btn").performClick()
                composeTestRule.waitForIdle()
                if (composeTestRule.onAllNodesWithTag("topbar_menu_btn").fetchSemanticsNodes().isNotEmpty()) {
                    composeTestRule.onNodeWithTag("topbar_menu_btn").performClick()
                    composeTestRule.waitForIdle()
                }
            }

            composeTestRule.onNodeWithTag(tag).performClick()
            composeTestRule.waitForIdle()

            if (tag == "nav_tab_files") {
                composeTestRule.onNodeWithTag("files_tab_folders").assertIsDisplayed()
                composeTestRule.onNodeWithTag("files_tab_images").performClick()
                composeTestRule.waitForIdle()
                composeTestRule.onNodeWithTag("files_tab_folders").performClick()
                composeTestRule.waitForIdle()
            }
        }

        // Back on Chat cleanly
        composeTestRule.onNodeWithTag("chat_input_field").assertIsDisplayed()
    }

    @Test
    fun `safe file manager lists children even when document provider omits size and modified columns`() = runBlocking {
        val authority = "com.example.test.minimaldocs"
        Robolectric.buildContentProvider(MinimalColumnsDocumentProvider::class.java).create(authority)

        val context = ApplicationProvider.getApplicationContext<Context>()
        val manager = SafeFileManager(context)
        val treeUri = DocumentsContract.buildTreeDocumentUri(authority, "root_folder")
        val rootDocUri = manager.rootDocumentUri(treeUri)

        val result = manager.listChildren(rootDocUri, treeUri)
        assertTrue("Expected listChildren to succeed without size/modified columns", result.isSuccess)
        val items = result.getOrThrow()
        assertEquals(2, items.size)
        assertEquals("Notes", items[0].name)
        assertTrue(items[0].isDirectory)
        assertEquals("todo.txt", items[1].name)
        assertEquals(0L, items[1].sizeBytes)
        assertEquals(0L, items[1].lastModifiedMillis)
    }

    class MinimalColumnsDocumentProvider : ContentProvider() {
        override fun onCreate(): Boolean = true

        override fun query(
            uri: Uri,
            projection: Array<out String>?,
            selection: String?,
            selectionArgs: Array<out String>?,
            sortOrder: String?
        ): Cursor {
            // Intentionally return ONLY id, display_name, and mime_type (omitting COLUMN_SIZE & COLUMN_LAST_MODIFIED)
            val cursor = MatrixCursor(
                arrayOf(
                    DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                    DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                    DocumentsContract.Document.COLUMN_MIME_TYPE
                )
            )
            cursor.addRow(arrayOf("doc_1", "todo.txt", "text/plain"))
            cursor.addRow(arrayOf("dir_1", "Notes", DocumentsContract.Document.MIME_TYPE_DIR))
            return cursor
        }

        override fun getType(uri: Uri): String? = null
        override fun insert(uri: Uri, values: ContentValues?): Uri? = null
        override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0
        override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?): Int = 0
    }
}
