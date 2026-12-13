package com.example

import android.speech.SpeechRecognizer
import com.example.ai.AiErrorKind
import com.example.ai.AiNotConfiguredException
import com.example.ai.ErrorMessages
import com.example.ai.HttpApiException
import com.example.ai.McpClient
import com.example.ai.OfflineCommandEngine
import com.example.ai.PromptBuilder
import com.example.ai.WebSearchSnippet
import com.example.data.model.AppLanguage
import com.example.files.SafeFileManager
import com.example.voice.SpeechInputController
import com.example.voice.TtsController
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class Phase3Tests {

    @Test
    fun cleanFreeWebQuery_stripsSearchFillersInUrduAndEnglish() {
        assertEquals("Pakistan weather", OfflineCommandEngine.cleanFreeWebQuery("search for Pakistan weather"))
        assertEquals("Artificial intelligence", OfflineCommandEngine.cleanFreeWebQuery("Google Artificial intelligence"))
        assertEquals("تازہ خبریں", OfflineCommandEngine.cleanFreeWebQuery("تازہ خبریں سرچ کریں"))
        assertEquals("لاہور کا موسم", OfflineCommandEngine.cleanFreeWebQuery("تلاش کریں لاہور کا موسم"))
        assertEquals("پاکستان کا دارالحکومت", OfflineCommandEngine.cleanFreeWebQuery("پاکستان کا دارالحکومت کیا ہے؟"))
    }

    @Test
    fun formatFreeWebReply_buildsVerifiedUrduAndEnglishAnswers() {
        val snippets = listOf(
            WebSearchSnippet(
                title = "Islamabad",
                url = "https://en.wikipedia.org/wiki/Islamabad",
                content = "Islamabad is the capital city of Pakistan."
            )
        )
        val urReply = OfflineCommandEngine.formatFreeWebReply(
            query = "Islamabad",
            answer = "Capital of Pakistan",
            snippets = snippets,
            sourceEngine = "DuckDuckGo/Wikipedia (Free)",
            language = AppLanguage.URDU
        )
        assertTrue(urReply.contains("DuckDuckGo/Wikipedia"))
        assertTrue(urReply.contains("Capital of Pakistan"))
        assertTrue(urReply.contains("https://en.wikipedia.org/wiki/Islamabad"))
        assertTrue(urReply.contains("Gemini یا Groq"))

        val enFallback = OfflineCommandEngine.formatFreeModeFallbackReply("Write a poem", AppLanguage.ENGLISH)
        assertTrue(enFallback.contains("aistudio.google.com"))
    }

    @Test
    fun mcpClient_extractsJsonRpcFromPlainOrSsePayload() {
        assertEquals(
            """{"jsonrpc":"2.0","id":1}""",
            McpClient.extractJsonRpcPayload("""{"jsonrpc":"2.0","id":1}""")
        )
        val sse = """
            event: message
            data: {"jsonrpc":"2.0","id":2,"result":{"tools":[]}}
        """.trimIndent()
        assertEquals("""{"jsonrpc":"2.0","id":2,"result":{"tools":[]}}""", McpClient.extractJsonRpcPayload(sse))
        assertNull(McpClient.extractJsonRpcPayload("   "))
    }

    @Test
    fun errorMessages_mapsAuthRateLimitAndNotConfiguredCleanly() {
        assertEquals(AiErrorKind.PROVIDER_NOT_CONFIGURED, ErrorMessages.classifyThrowable(AiNotConfiguredException("missing")))
        assertEquals(AiErrorKind.RATE_LIMITED, ErrorMessages.classifyThrowable(HttpApiException(429, "quota")))
        assertEquals(AiErrorKind.INVALID_API_KEY, ErrorMessages.classifyThrowable(HttpApiException(401, "bad key")))
    }

    @Test
    fun ttsController_detectsUrduScriptAndCleansTextForSpeech() {
        assertTrue(TtsController.containsUrduScript("وعلیکم السلام AIRA"))
        assertFalse(TtsController.containsUrduScript("Hello AIRA 123"))
        assertEquals(
            listOf("ur-PK", "ur", "ur-IN"),
            TtsController.preferredTtsLocaleTags("آج کا موسم", AppLanguage.ENGLISH)
        )
        assertEquals(
            listOf("en-US", "en"),
            TtsController.preferredTtsLocaleTags("Hello", AppLanguage.ENGLISH)
        )
        assertEquals(
            "السلام علیکم آج کا پلان",
            TtsController.cleanTextForSpeech("• **السلام علیکم** _آج کا پلان_ [ACTION:open_settings|] https://example.com ✓")
        )
    }

    @Test
    fun speechController_buildsUrduLocaleFallbackChainAndClassifiesErrors() {
        assertEquals(
            listOf("ur-PK", "ur", "ur-IN", "en-US"),
            SpeechInputController.buildSpeechLocaleFallbackChain("ur-PK")
        )
        assertEquals(
            listOf("en-US"),
            SpeechInputController.buildSpeechLocaleFallbackChain("en-US")
        )
        assertTrue(SpeechInputController.isLanguageFallbackError(12))
        assertTrue(SpeechInputController.isLanguageFallbackError(13))
        assertTrue(SpeechInputController.shouldAutoFallbackToSystemVoiceDialog(SpeechRecognizer.ERROR_RECOGNIZER_BUSY))
        assertTrue(SpeechInputController.shouldAutoFallbackToSystemVoiceDialog(SpeechRecognizer.ERROR_CLIENT))
        assertTrue(SpeechInputController.isNoSpeechError(SpeechRecognizer.ERROR_NO_MATCH))
        assertTrue(SpeechInputController.isNoSpeechError(SpeechRecognizer.ERROR_SPEECH_TIMEOUT))
        assertTrue(SpeechInputController.isNetworkError(SpeechRecognizer.ERROR_NETWORK))
        assertFalse(SpeechInputController.isNetworkError(SpeechRecognizer.ERROR_NO_MATCH))
    }

    @Test
    fun safeFileManager_formatsSizesWithConsistentEnglishLocale() {
        assertEquals("0 B", SafeFileManager.formatFileSize(0))
        assertEquals("512 B", SafeFileManager.formatFileSize(512))
        assertEquals("1.5 KB", SafeFileManager.formatFileSize(1536))
        assertEquals("2.0 MB", SafeFileManager.formatFileSize(2L * 1024L * 1024L))
    }

    @Test
    fun offlineCommandEngine_detectsRomanUrduAndUrduScript() {
        assertTrue(OfflineCommandEngine.containsUrduScript("کیسے ہو"))
        assertTrue(OfflineCommandEngine.looksLikeRomanUrdu("salam aira kya haal hai"))
        assertFalse(OfflineCommandEngine.looksLikeRomanUrdu("hello how is the weather"))
    }

    @Test
    fun promptBuilder_supportsUrduAndRomanUrduInBothModes() {
        val urPrompt = PromptBuilder.buildSystemPrompt(
            language = AppLanguage.URDU,
            skills = emptyList(),
            memories = emptyList()
        )
        assertTrue(urPrompt.contains("Urdu (Pakistan)"))
        assertTrue(urPrompt.contains("Roman Urdu"))
        assertTrue(urPrompt.contains("Pakistani Urdu"))

        val enPrompt = PromptBuilder.buildSystemPrompt(
            language = AppLanguage.ENGLISH,
            skills = emptyList(),
            memories = emptyList()
        )
        assertTrue(enPrompt.contains("Roman Urdu"))
        assertTrue(enPrompt.contains("Pakistani Urdu"))
    }
}
