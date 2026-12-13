package com.example

import com.example.ai.AiErrorKind
import com.example.ai.AiNotConfiguredException
import com.example.ai.ErrorMessages
import com.example.ai.HttpApiException
import com.example.data.model.AppLanguage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.SocketTimeoutException
import java.net.UnknownHostException

class ErrorMessagesTest {
    @Test
    fun classifyHttpStatus_mapsExpectedCodes() {
        assertEquals(AiErrorKind.INVALID_API_KEY, ErrorMessages.classifyHttpStatus(400))
        assertEquals(AiErrorKind.INVALID_API_KEY, ErrorMessages.classifyHttpStatus(401))
        assertEquals(AiErrorKind.INVALID_API_KEY, ErrorMessages.classifyHttpStatus(403))
        assertEquals(AiErrorKind.RATE_LIMITED, ErrorMessages.classifyHttpStatus(429))
        assertEquals(AiErrorKind.TIMEOUT, ErrorMessages.classifyHttpStatus(504))
        assertEquals(AiErrorKind.SERVER_ERROR, ErrorMessages.classifyHttpStatus(503))
    }

    @Test
    fun classifyThrowable_mapsOfflineTimeoutNotConfiguredAndHttpException() {
        assertEquals(AiErrorKind.PROVIDER_NOT_CONFIGURED, ErrorMessages.classifyThrowable(AiNotConfiguredException("missing")))
        assertEquals(AiErrorKind.RATE_LIMITED, ErrorMessages.classifyThrowable(HttpApiException(429, "quota")))
        assertEquals(AiErrorKind.OFFLINE, ErrorMessages.classifyThrowable(UnknownHostException("offline")))
        assertEquals(AiErrorKind.TIMEOUT, ErrorMessages.classifyThrowable(SocketTimeoutException("timeout")))
    }

    @Test
    fun messageFor_returnsLocalizedUrduAndEnglishMessages() {
        val ur = ErrorMessages.messageFor(AiErrorKind.OFFLINE, AppLanguage.URDU)
        val en = ErrorMessages.messageFor(AiErrorKind.OFFLINE, AppLanguage.ENGLISH)
        val missingUr = ErrorMessages.messageFor(AiErrorKind.PROVIDER_NOT_CONFIGURED, AppLanguage.URDU)

        assertTrue(ur.contains("انٹرنیٹ"))
        assertTrue(en.contains("internet", ignoreCase = true))
        assertTrue(missingUr.contains("API Key"))
    }
}
