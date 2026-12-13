package com.example.ai

import com.example.data.model.AppLanguage
import java.net.SocketTimeoutException
import java.net.UnknownHostException

enum class AiErrorKind {
    OFFLINE,
    PROVIDER_NOT_CONFIGURED,
    INVALID_API_KEY,
    RATE_LIMITED,
    TIMEOUT,
    SERVER_ERROR,
    GENERIC
}

class AiNotConfiguredException(message: String) : IllegalStateException(message)

class HttpApiException(val statusCode: Int, val rawBody: String) :
    RuntimeException("HTTP $statusCode: ${rawBody.take(240)}")

object ErrorMessages {
    fun messageFor(kind: AiErrorKind, language: AppLanguage): String = when (language) {
        AppLanguage.URDU -> when (kind) {
            AiErrorKind.OFFLINE -> "انٹرنیٹ کنکشن دستیاب نہیں ہے۔ براہ کرم اپنا نیٹ ورک چیک کریں۔"
            AiErrorKind.PROVIDER_NOT_CONFIGURED -> "ابھی کوئی AI API Key شامل نہیں ہے۔ سیٹنگز میں جا کر اپنی Gemini یا Groq کلید پیسٹ کریں۔"
            AiErrorKind.INVALID_API_KEY -> "آپ کی API Key غلط یا منسوخ ہے۔ براہ کرم سیٹنگز میں جا کر درست کلید پیسٹ کریں۔"
            AiErrorKind.RATE_LIMITED -> "اس API Key کی حد (کوٹہ 429) پوری ہو گئی ہے۔ سیٹنگز میں نئی کلید پیسٹ کریں یا بیک اپ کلید استعمال کریں۔"
            AiErrorKind.TIMEOUT -> "سرور سے جواب آنے میں زیادہ وقت لگ گیا (ٹائم آؤٹ)۔ دوبارہ کوشش کریں۔"
            AiErrorKind.SERVER_ERROR -> "AI سرور اس وقت عارضی طور پر دستیاب نہیں۔ تھوڑی دیر بعد کوشش کریں۔"
            AiErrorKind.GENERIC -> "معذرت، درخواست مکمل نہیں ہو سکی۔ براہ کرم دوبارہ کوشش کریں۔"
        }
        AppLanguage.ENGLISH, AppLanguage.HINDI -> when (kind) {
            AiErrorKind.OFFLINE -> "No internet connection detected. Please check your network."
            AiErrorKind.PROVIDER_NOT_CONFIGURED -> "No AI API key is added yet. Open Settings to paste your Gemini or Groq API key."
            AiErrorKind.INVALID_API_KEY -> "Your API key appears invalid or revoked. Please update it in Settings."
            AiErrorKind.RATE_LIMITED -> "API quota or rate limit exceeded (429). Paste a new key or backup key in Settings."
            AiErrorKind.TIMEOUT -> "The request timed out. Please try again."
            AiErrorKind.SERVER_ERROR -> "The AI service is temporarily unavailable. Please try again later."
            AiErrorKind.GENERIC -> "Sorry, the request could not be completed. Please try again."
        }
    }

    fun classifyHttpStatus(statusCode: Int): AiErrorKind = when (statusCode) {
        400, 401, 403 -> AiErrorKind.INVALID_API_KEY
        429 -> AiErrorKind.RATE_LIMITED
        408, 504 -> AiErrorKind.TIMEOUT
        in 500..599 -> AiErrorKind.SERVER_ERROR
        else -> AiErrorKind.GENERIC
    }

    fun classifyThrowable(error: Throwable): AiErrorKind = when (error) {
        is AiNotConfiguredException -> AiErrorKind.PROVIDER_NOT_CONFIGURED
        is HttpApiException -> classifyHttpStatus(error.statusCode)
        is UnknownHostException -> AiErrorKind.OFFLINE
        is SocketTimeoutException -> AiErrorKind.TIMEOUT
        else -> {
            val msg = error.message.orEmpty().lowercase()
            when {
                "429" in msg || "quota" in msg || "rate" in msg -> AiErrorKind.RATE_LIMITED
                "401" in msg || "403" in msg || "api key" in msg || "credential" in msg -> AiErrorKind.INVALID_API_KEY
                "timeout" in msg || "504" in msg -> AiErrorKind.TIMEOUT
                "500" in msg || "503" in msg || "unavailable" in msg -> AiErrorKind.SERVER_ERROR
                else -> AiErrorKind.GENERIC
            }
        }
    }
}
