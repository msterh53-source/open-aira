package com.example.ai

import android.content.Context
import android.util.Base64
import com.example.data.model.AppSettings
import com.example.data.model.ImageGenPreset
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
import java.io.File
import java.util.UUID

class ImageGenService(
    private val context: Context,
    private val apiKeyStore: ApiKeyStore,
    private val httpClient: OkHttpClient
) {
    fun hasUsableConfig(settings: AppSettings): Boolean {
        val specificKey = apiKeyStore.getKey(ApiKeySlot.IMAGE_GEN)
        val fallbackKey = when (settings.imageGenProvider) {
            ImageGenPreset.GEMINI_IMAGEN -> apiKeyStore.getKey(ApiKeySlot.GEMINI)
            ImageGenPreset.OPENAI_IMAGES, ImageGenPreset.CUSTOM_IMAGE -> apiKeyStore.getKey(ApiKeySlot.BACKUP_LLM)
        }
        return !specificKey.isNullOrBlank() ||
            !fallbackKey.isNullOrBlank() ||
            (settings.imageGenProvider == ImageGenPreset.CUSTOM_IMAGE && settings.resolvedImageGenEndpoint().startsWith("http://"))
    }

    suspend fun generateImage(
        prompt: String,
        settings: AppSettings,
        overrideKey: String? = null
    ): Result<String> = withContext(Dispatchers.IO) {
        val cleanPrompt = prompt.trim()
        if (cleanPrompt.isEmpty()) {
            return@withContext Result.failure(IllegalArgumentException("Empty image prompt."))
        }

        val specificKey = overrideKey?.trim()?.ifEmpty { null } ?: apiKeyStore.getKey(ApiKeySlot.IMAGE_GEN)
        val fallbackKey = when (settings.imageGenProvider) {
            ImageGenPreset.GEMINI_IMAGEN -> apiKeyStore.getKey(ApiKeySlot.GEMINI)
            ImageGenPreset.OPENAI_IMAGES -> apiKeyStore.getKey(ApiKeySlot.BACKUP_LLM)
            ImageGenPreset.CUSTOM_IMAGE -> apiKeyStore.getKey(ApiKeySlot.BACKUP_LLM)
        }
        val effectiveKey = specificKey ?: fallbackKey.orEmpty()
        val endpoint = settings.resolvedImageGenEndpoint()

        if (effectiveKey.isBlank() && !endpoint.startsWith("http://")) {
            return@withContext Result.failure(
                AiNotConfiguredException("Image Generation API key is missing. Add it in Settings.")
            )
        }

        val model = settings.imageGenModel.trim().ifBlank { settings.imageGenProvider.defaultModel }
        when (settings.imageGenProvider) {
            ImageGenPreset.GEMINI_IMAGEN -> callGeminiImagen(effectiveKey, model, cleanPrompt)
            ImageGenPreset.OPENAI_IMAGES,
            ImageGenPreset.CUSTOM_IMAGE -> callOpenAiCompatibleImage(effectiveKey, endpoint, model, cleanPrompt)
        }
    }

    suspend fun testImageGenKey(rawKey: String, settings: AppSettings): Result<Unit> =
        withContext(Dispatchers.IO) {
            val clean = rawKey.trim().ifEmpty {
                apiKeyStore.getKey(ApiKeySlot.IMAGE_GEN).orEmpty()
            }
            if (clean.isEmpty() && !settings.resolvedImageGenEndpoint().startsWith("http://")) {
                return@withContext Result.failure(AiNotConfiguredException("Empty Image Gen API key"))
            }
            generateImage(
                prompt = "Minimal glowing blue orb icon on dark background",
                settings = settings,
                overrideKey = clean
            ).map { path ->
                // Clean up test output file
                runCatching { File(path).delete() }
                Unit
            }
        }

    private fun callGeminiImagen(apiKey: String, model: String, prompt: String): Result<String> = runCatching {
        val url = "https://generativelanguage.googleapis.com/v1beta/models/$model:predict?key=$apiKey"
        val body = JSONObject().apply {
            put("instances", JSONArray().put(JSONObject().put("prompt", prompt)))
            put("parameters", JSONObject().put("sampleCount", 1))
        }
        val request = Request.Builder()
            .url(url)
            .post(body.toString().toRequestBody(JSON_MEDIA))
            .build()

        httpClient.newCall(request).execute().use { res ->
            val raw = res.body?.string().orEmpty()
            if (!res.isSuccessful) throw HttpApiException(res.code, raw.take(280))
            val json = JSONObject(raw)
            val pred = json.optJSONArray("predictions")?.optJSONObject(0)
                ?: throw IllegalStateException("No image predictions returned by Imagen")
            val b64 = pred.optString("bytesBase64Encoded")
            if (b64.isBlank()) throw IllegalStateException("Imagen returned empty image bytes")
            saveBase64Image(b64, "png")
        }
    }

    private fun callOpenAiCompatibleImage(
        apiKey: String,
        endpointUrl: String,
        model: String,
        prompt: String
    ): Result<String> = runCatching {
        val body = JSONObject().apply {
            put("model", model)
            put("prompt", prompt)
            put("n", 1)
            put("size", "1024x1024")
            put("response_format", "b64_json")
        }
        val builder = Request.Builder()
            .url(endpointUrl)
            .post(body.toString().toRequestBody(JSON_MEDIA))
        if (apiKey.isNotBlank()) {
            builder.header("Authorization", "Bearer $apiKey")
        }

        httpClient.newCall(builder.build()).execute().use { res ->
            val raw = res.body?.string().orEmpty()
            if (!res.isSuccessful) throw HttpApiException(res.code, raw.take(280))
            val json = JSONObject(raw)
            val first = json.optJSONArray("data")?.optJSONObject(0)
                ?: throw IllegalStateException("No image data returned")
            val b64 = first.optString("b64_json")
            if (b64.isNotBlank()) {
                return@runCatching saveBase64Image(b64, "png")
            }
            val url = first.optString("url")
            if (url.startsWith("http")) {
                return@runCatching downloadImageUrl(url)
            }
            throw IllegalStateException("Provider returned neither b64_json nor image url")
        }
    }

    private fun saveBase64Image(base64: String, ext: String): String {
        val dir = File(context.filesDir, "generated_images").apply { mkdirs() }
        val outFile = File(dir, "aira_img_${UUID.randomUUID()}.$ext")
        val bytes = Base64.decode(base64, Base64.DEFAULT)
        outFile.writeBytes(bytes)
        return outFile.absolutePath
    }

    private fun downloadImageUrl(url: String): String {
        val req = Request.Builder().url(url).get().build()
        httpClient.newCall(req).execute().use { res ->
            if (!res.isSuccessful) throw HttpApiException(res.code, "Failed to download generated image")
            val bytes = res.body?.bytes() ?: throw IllegalStateException("Empty image download")
            val dir = File(context.filesDir, "generated_images").apply { mkdirs() }
            val outFile = File(dir, "aira_img_${UUID.randomUUID()}.png")
            outFile.writeBytes(bytes)
            return outFile.absolutePath
        }
    }

    companion object {
        private val JSON_MEDIA = "application/json; charset=utf-8".toMediaType()
    }
}
