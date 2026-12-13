package com.example.ai

import android.graphics.Bitmap
import android.util.Base64
import com.example.data.model.ActiveBrainPreference
import com.example.data.model.AppSettings
import com.example.data.model.BackupProviderPreset
import com.example.data.model.ChatMessage
import com.example.data.model.MessageRole
import com.example.privacy.ApiKeySlot
import com.example.privacy.ApiKeyStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream

interface AiProvider {
    val isConfigured: Boolean
    val supportsVision: Boolean
    fun isConfiguredFor(settings: AppSettings): Boolean = isConfigured

    suspend fun chat(
        history: List<ChatMessage>,
        systemPrompt: String = "",
        settings: AppSettings = AppSettings()
    ): Result<String>

    suspend fun chatWithImage(
        history: List<ChatMessage>,
        image: Bitmap,
        systemPrompt: String = "",
        settings: AppSettings = AppSettings()
    ): Result<String>
}

class UserKeyAiProvider(
    private val apiKeyStore: ApiKeyStore,
    private val httpClient: OkHttpClient
) : AiProvider {

    override val isConfigured: Boolean
        get() = apiKeyStore.hasAnyAiKey()

    override val supportsVision: Boolean
        get() = apiKeyStore.hasKey(ApiKeySlot.GEMINI) || apiKeyStore.hasKey(ApiKeySlot.BACKUP_LLM)

    override fun isConfiguredFor(settings: AppSettings): Boolean {
        val customEndpointReady = settings.backupProvider == BackupProviderPreset.CUSTOM &&
            settings.customEndpointUrl.isNotBlank()
        return apiKeyStore.hasAnyAiKey() ||
            (settings.activeBrain == ActiveBrainPreference.BACKUP_ONLY && customEndpointReady)
    }

    override suspend fun chat(
        history: List<ChatMessage>,
        systemPrompt: String,
        settings: AppSettings
    ): Result<String> = executeRequest(history, image = null, systemPrompt = systemPrompt, settings = settings)

    override suspend fun chatWithImage(
        history: List<ChatMessage>,
        image: Bitmap,
        systemPrompt: String,
        settings: AppSettings
    ): Result<String> = executeRequest(history, image = image, systemPrompt = systemPrompt, settings = settings)

    private suspend fun executeRequest(
        history: List<ChatMessage>,
        image: Bitmap?,
        systemPrompt: String,
        settings: AppSettings
    ): Result<String> = withContext(Dispatchers.IO) {
        val geminiKey = apiKeyStore.getKey(ApiKeySlot.GEMINI)
        val backupKey = apiKeyStore.getKey(ApiKeySlot.BACKUP_LLM)
        val customLocalAllowed = settings.backupProvider == BackupProviderPreset.CUSTOM &&
            settings.resolvedBackupEndpoint().startsWith("http")

        if (geminiKey.isNullOrBlank() && backupKey.isNullOrBlank() &&
            !(settings.activeBrain == ActiveBrainPreference.BACKUP_ONLY && customLocalAllowed)
        ) {
            return@withContext Result.failure(
                AiNotConfiguredException("No Gemini or Backup AI API key saved in Settings.")
            )
        }

        val tryGeminiFirst = when (settings.activeBrain) {
            ActiveBrainPreference.GEMINI_ONLY -> true
            ActiveBrainPreference.BACKUP_ONLY -> false
            ActiveBrainPreference.AUTO -> !geminiKey.isNullOrBlank()
        }

        if (tryGeminiFirst) {
            if (geminiKey.isNullOrBlank()) {
                return@withContext Result.failure(AiNotConfiguredException("Gemini API key is empty."))
            }
            val geminiResult = callGemini(
                apiKey = geminiKey,
                model = settings.geminiModel,
                history = history,
                image = image,
                systemPrompt = systemPrompt
            )
            if (geminiResult.isSuccess) return@withContext geminiResult

            val err = geminiResult.exceptionOrNull()
            val canFailover = settings.activeBrain == ActiveBrainPreference.AUTO &&
                !backupKey.isNullOrBlank() &&
                err != null &&
                ErrorMessages.classifyThrowable(err) in setOf(
                    AiErrorKind.RATE_LIMITED,
                    AiErrorKind.SERVER_ERROR,
                    AiErrorKind.INVALID_API_KEY
                )
            if (canFailover && backupKey != null) {
                val backupRes = callOpenAiCompatible(
                    apiKey = backupKey,
                    endpointUrl = settings.resolvedBackupEndpoint(),
                    model = settings.backupModel,
                    history = history,
                    image = image,
                    systemPrompt = systemPrompt
                )
                if (backupRes.isSuccess) return@withContext backupRes
            }
            return@withContext geminiResult
        } else {
            val effectiveKey = backupKey.orEmpty()
            if (effectiveKey.isBlank() && !customLocalAllowed) {
                return@withContext Result.failure(AiNotConfiguredException("Backup AI key is empty."))
            }
            return@withContext callOpenAiCompatible(
                apiKey = effectiveKey,
                endpointUrl = settings.resolvedBackupEndpoint(),
                model = settings.backupModel,
                history = history,
                image = image,
                systemPrompt = systemPrompt
            )
        }
    }

    suspend fun testGeminiKey(rawKey: String, model: String): Result<Unit> = withContext(Dispatchers.IO) {
        val cleanKey = rawKey.trim()
        if (cleanKey.isEmpty()) return@withContext Result.failure(AiNotConfiguredException("Empty key"))
        callGemini(
            apiKey = cleanKey,
            model = model.ifBlank { "gemini-2.5-flash" },
            history = listOf(ChatMessage(role = MessageRole.USER, text = "Reply with OK.")),
            image = null,
            systemPrompt = ""
        ).map { }
    }

    suspend fun testBackupKey(rawKey: String, endpointUrl: String, model: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            val cleanKey = rawKey.trim()
            if (cleanKey.isEmpty() && !endpointUrl.startsWith("http://")) {
                return@withContext Result.failure(AiNotConfiguredException("Empty key"))
            }
            callOpenAiCompatible(
                apiKey = cleanKey,
                endpointUrl = endpointUrl,
                model = model,
                history = listOf(ChatMessage(role = MessageRole.USER, text = "Reply with OK.")),
                image = null,
                systemPrompt = ""
            ).map { }
        }

    suspend fun testElevenLabsKey(rawKey: String): Result<Unit> = withContext(Dispatchers.IO) {
        val cleanKey = rawKey.trim()
        if (cleanKey.isEmpty()) return@withContext Result.failure(AiNotConfiguredException("Empty key"))
        runCatching {
            val request = Request.Builder()
                .url("https://api.elevenlabs.io/v1/user")
                .header("xi-api-key", cleanKey)
                .get()
                .build()
            httpClient.newCall(request).execute().use { response ->
                val body = response.body?.string().orEmpty()
                if (!response.isSuccessful) throw HttpApiException(response.code, body)
            }
        }
    }

    suspend fun testOpenAiVoiceEndpoint(rawKey: String, endpointUrl: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            val cleanKey = rawKey.trim()
            val cleanUrl = endpointUrl.trim()
            if (cleanUrl.isEmpty()) {
                return@withContext Result.failure(IllegalArgumentException("Voice endpoint URL is empty"))
            }
            if (cleanKey.isEmpty() && !cleanUrl.startsWith("http://")) {
                return@withContext Result.failure(AiNotConfiguredException("Empty Voice API key"))
            }
            runCatching {
                val payload = JSONObject().apply {
                    put("model", "tts-1")
                    put("input", "AIRA voice test")
                    put("voice", "alloy")
                }
                val builder = Request.Builder()
                    .url(cleanUrl)
                    .post(payload.toString().toRequestBody(JSON_MEDIA))
                if (cleanKey.isNotEmpty()) {
                    builder.header("Authorization", "Bearer $cleanKey")
                }
                httpClient.newCall(builder.build()).execute().use { response ->
                    if (!response.isSuccessful) {
                        throw HttpApiException(response.code, response.body?.string().orEmpty())
                    }
                }
            }
        }

    private fun callGemini(
        apiKey: String,
        model: String,
        history: List<ChatMessage>,
        image: Bitmap?,
        systemPrompt: String
    ): Result<String> = runCatching {
        val cleanModel = model.trim().ifBlank { "gemini-2.5-flash" }
        val usableHistory = history.filter { !it.isError && it.text.isNotBlank() }.takeLast(14)
        val contents = JSONArray()

        usableHistory.forEachIndexed { idx, msg ->
            val role = if (msg.role == MessageRole.ASSISTANT) "model" else "user"
            val parts = JSONArray().apply {
                put(JSONObject().put("text", msg.text))
                if (image != null && idx == usableHistory.lastIndex && role == "user") {
                    val base64Jpeg = encodeBitmapJpegBase64(image)
                    put(
                        JSONObject().put(
                            "inline_data",
                            JSONObject()
                                .put("mime_type", "image/jpeg")
                                .put("data", base64Jpeg)
                        )
                    )
                }
            }
            contents.put(JSONObject().put("role", role).put("parts", parts))
        }

        if (contents.length() == 0) {
            val parts = JSONArray().put(JSONObject().put("text", "Describe this image."))
            if (image != null) {
                parts.put(
                    JSONObject().put(
                        "inline_data",
                        JSONObject()
                            .put("mime_type", "image/jpeg")
                            .put("data", encodeBitmapJpegBase64(image))
                    )
                )
            }
            contents.put(JSONObject().put("role", "user").put("parts", parts))
        }

        val root = JSONObject().apply {
            if (systemPrompt.isNotBlank()) {
                put(
                    "system_instruction",
                    JSONObject().put(
                        "parts",
                        JSONArray().put(JSONObject().put("text", systemPrompt))
                    )
                )
            }
            put("contents", contents)
        }

        val url = "https://generativelanguage.googleapis.com/v1beta/models/$cleanModel:generateContent?key=$apiKey"
        val request = Request.Builder()
            .url(url)
            .post(root.toString().toRequestBody(JSON_MEDIA))
            .build()

        httpClient.newCall(request).execute().use { response ->
            val bodyStr = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                throw HttpApiException(response.code, extractGeminiError(bodyStr))
            }
            val json = JSONObject(bodyStr)
            val candidates = json.optJSONArray("candidates")
                ?: throw IllegalStateException("Empty candidates in Gemini response")
            val first = candidates.optJSONObject(0)
                ?: throw IllegalStateException("No candidate returned by Gemini")
            val parts = first.optJSONObject("content")?.optJSONArray("parts")
                ?: throw IllegalStateException("Missing content parts in Gemini response")
            val reply = buildString {
                for (i in 0 until parts.length()) {
                    val t = parts.optJSONObject(i)?.optString("text").orEmpty()
                    if (t.isNotEmpty()) append(t)
                }
            }.trim()
            if (reply.isEmpty()) throw IllegalStateException("Gemini returned an empty text reply")
            reply
        }
    }

    private fun callOpenAiCompatible(
        apiKey: String,
        endpointUrl: String,
        model: String,
        history: List<ChatMessage>,
        image: Bitmap?,
        systemPrompt: String
    ): Result<String> = runCatching {
        val usableHistory = history.filter { !it.isError && it.text.isNotBlank() }.takeLast(14)
        val messages = JSONArray()
        if (systemPrompt.isNotBlank()) {
            messages.put(JSONObject().put("role", "system").put("content", systemPrompt))
        }

        usableHistory.forEachIndexed { idx, msg ->
            val role = if (msg.role == MessageRole.ASSISTANT) "assistant" else "user"
            if (image != null && idx == usableHistory.lastIndex && role == "user") {
                val base64 = encodeBitmapJpegBase64(image)
                val contentArr = JSONArray().apply {
                    put(JSONObject().put("type", "text").put("text", msg.text))
                    put(
                        JSONObject()
                            .put("type", "image_url")
                            .put("image_url", JSONObject().put("url", "data:image/jpeg;base64,$base64"))
                    )
                }
                messages.put(JSONObject().put("role", role).put("content", contentArr))
            } else {
                messages.put(JSONObject().put("role", role).put("content", msg.text))
            }
        }

        val root = JSONObject().apply {
            put("model", model.trim())
            put("messages", messages)
        }

        val builder = Request.Builder()
            .url(endpointUrl)
            .post(root.toString().toRequestBody(JSON_MEDIA))
        if (apiKey.isNotBlank()) {
            builder.header("Authorization", "Bearer $apiKey")
        }

        httpClient.newCall(builder.build()).execute().use { response ->
            val bodyStr = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                throw HttpApiException(response.code, extractOpenAiError(bodyStr))
            }
            val json = JSONObject(bodyStr)
            val choices = json.optJSONArray("choices")
                ?: throw IllegalStateException("No choices returned")
            val content = choices.optJSONObject(0)
                ?.optJSONObject("message")
                ?.optString("content")
                ?.trim()
                .orEmpty()
            if (content.isEmpty()) throw IllegalStateException("Empty reply from provider")
            content
        }
    }

    private fun encodeBitmapJpegBase64(bitmap: Bitmap): String {
        val out = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.JPEG, 82, out)
        return Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
    }

    private fun extractGeminiError(body: String): String = runCatching {
        JSONObject(body).optJSONObject("error")?.optString("message").orEmpty().ifBlank { body }
    }.getOrDefault(body)

    private fun extractOpenAiError(body: String): String = runCatching {
        JSONObject(body).optJSONObject("error")?.optString("message").orEmpty().ifBlank { body }
    }.getOrDefault(body)

    companion object {
        private val JSON_MEDIA = "application/json; charset=utf-8".toMediaType()
    }
}

class AiRepository(private val provider: AiProvider) {
    val isConfigured: Boolean get() = provider.isConfigured
    val supportsVision: Boolean get() = provider.supportsVision
    fun isConfiguredFor(settings: AppSettings): Boolean = provider.isConfiguredFor(settings)

    suspend fun chat(
        history: List<ChatMessage>,
        systemPrompt: String = "",
        settings: AppSettings = AppSettings()
    ): Result<String> = provider.chat(history, systemPrompt, settings)

    suspend fun chatWithImage(
        history: List<ChatMessage>,
        image: Bitmap,
        systemPrompt: String = "",
        settings: AppSettings = AppSettings()
    ): Result<String> = provider.chatWithImage(history, image, systemPrompt, settings)
}
