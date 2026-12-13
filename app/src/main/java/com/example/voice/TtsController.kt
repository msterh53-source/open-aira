package com.example.voice

import android.content.Context
import android.media.MediaPlayer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import com.example.data.model.AppLanguage
import com.example.data.model.VoiceProviderPreset
import com.example.privacy.ApiKeySlot
import com.example.privacy.ApiKeyStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.File
import java.util.Locale
import java.util.UUID

class TtsController(
    context: Context,
    private val apiKeyStore: ApiKeyStore? = null,
    private val httpClient: OkHttpClient? = null
) {
    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var tts: TextToSpeech? = null
    private var mediaPlayer: MediaPlayer? = null
    private var activeJob: Job? = null
    private var isReady = false

    private data class PendingSpeak(
        val text: String,
        val language: AppLanguage,
        val elevenLabsVoiceId: String,
        val voiceProvider: VoiceProviderPreset,
        val voiceEndpointUrl: String,
        val onComplete: (() -> Unit)?,
        val onError: (() -> Unit)?
    )

    private var pendingSpeak: PendingSpeak? = null
    private var activeCompletionCallback: (() -> Unit)? = null
    private var activeErrorCallback: (() -> Unit)? = null
    var onUrduTtsMissing: (() -> Unit)? = null

    private val _isSpeaking = MutableStateFlow(false)
    val isSpeaking: StateFlow<Boolean> = _isSpeaking.asStateFlow()

    init {
        tts = TextToSpeech(appContext) { status ->
            scope.launch {
                isReady = status == TextToSpeech.SUCCESS
                val pending = pendingSpeak
                pendingSpeak = null
                if (isReady && pending != null) {
                    speak(
                        text = pending.text,
                        language = pending.language,
                        elevenLabsVoiceId = pending.elevenLabsVoiceId,
                        voiceProvider = pending.voiceProvider,
                        voiceEndpointUrl = pending.voiceEndpointUrl,
                        onComplete = pending.onComplete,
                        onError = pending.onError
                    )
                } else if (!isReady && pending != null) {
                    pending.onError?.invoke()
                }
            }
        }.apply {
            setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) {
                    _isSpeaking.value = true
                }

                override fun onDone(utteranceId: String?) {
                    _isSpeaking.value = false
                    val cb = activeCompletionCallback
                    activeCompletionCallback = null
                    activeErrorCallback = null
                    if (cb != null) {
                        scope.launch { cb() }
                    }
                }

                @Deprecated("Deprecated in Java")
                override fun onError(utteranceId: String?) {
                    _isSpeaking.value = false
                    val errCb = activeErrorCallback
                    activeCompletionCallback = null
                    activeErrorCallback = null
                    if (errCb != null) {
                        scope.launch { errCb() }
                    }
                }
            })
        }
    }

    fun speak(
        text: String,
        language: AppLanguage,
        elevenLabsVoiceId: String = "21m00Tcm4TlvDq8ikWAM",
        voiceProvider: VoiceProviderPreset = VoiceProviderPreset.ELEVENLABS,
        voiceEndpointUrl: String = VoiceProviderPreset.OPENAI_COMPATIBLE.endpointUrl,
        onComplete: (() -> Unit)? = null,
        onError: (() -> Unit)? = null
    ): Boolean {
        val cleanText = cleanTextForSpeech(text)
        if (cleanText.isBlank()) {
            onError?.invoke()
            return false
        }

        activeCompletionCallback = onComplete
        activeErrorCallback = onError

        if (voiceProvider == VoiceProviderPreset.SYSTEM_FREE) {
            return speakWithSystemTts(
                cleanText, language, elevenLabsVoiceId, voiceProvider, voiceEndpointUrl, onComplete, onError
            )
        }

        val voiceKey = apiKeyStore?.getKey(ApiKeySlot.ELEVENLABS).orEmpty()
        val client = httpClient

        if (voiceProvider == VoiceProviderPreset.OPENAI_COMPATIBLE && client != null) {
            val resolvedUrl = voiceEndpointUrl.trim().ifBlank { VoiceProviderPreset.OPENAI_COMPATIBLE.endpointUrl }
            if (voiceKey.isNotBlank() || resolvedUrl.startsWith("http://")) {
                stop(clearPending = true)
                activeCompletionCallback = onComplete
                activeErrorCallback = onError
                _isSpeaking.value = true
                activeJob = scope.launch {
                    val played = playOpenAiCompatibleTts(client, resolvedUrl, voiceKey, cleanText, elevenLabsVoiceId)
                    if (!played) {
                        speakWithSystemTts(
                            cleanText, language, elevenLabsVoiceId, voiceProvider, voiceEndpointUrl, onComplete, onError
                        )
                    }
                }
                return true
            }
        }

        if (voiceProvider == VoiceProviderPreset.ELEVENLABS && voiceKey.isNotBlank() && client != null) {
            stop(clearPending = true)
            activeCompletionCallback = onComplete
            activeErrorCallback = onError
            _isSpeaking.value = true
            activeJob = scope.launch {
                val played = playElevenLabs(client, voiceKey, cleanText, elevenLabsVoiceId)
                if (!played) {
                    speakWithSystemTts(
                        cleanText, language, elevenLabsVoiceId, voiceProvider, voiceEndpointUrl, onComplete, onError
                    )
                }
            }
            return true
        }

        return speakWithSystemTts(
            cleanText, language, elevenLabsVoiceId, voiceProvider, voiceEndpointUrl, onComplete, onError
        )
    }

    private suspend fun playOpenAiCompatibleTts(
        client: OkHttpClient,
        endpointUrl: String,
        apiKey: String,
        text: String,
        voiceName: String
    ): Boolean {
        val tempFile = withContext(Dispatchers.IO) {
            runCatching {
                val selectedVoice = voiceName.trim().takeIf { it.isNotBlank() && !it.startsWith("21m00") } ?: "alloy"
                val payload = JSONObject().apply {
                    put("model", "tts-1")
                    put("input", text.take(1500))
                    put("voice", selectedVoice)
                }
                val builder = Request.Builder()
                    .url(endpointUrl)
                    .post(payload.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
                if (apiKey.isNotBlank()) {
                    builder.header("Authorization", "Bearer $apiKey")
                }
                client.newCall(builder.build()).execute().use { res ->
                    if (!res.isSuccessful) return@runCatching null
                    val bytes = res.body?.bytes() ?: return@runCatching null
                    val file = File(appContext.cacheDir, "aira_tts_${UUID.randomUUID()}.mp3")
                    file.writeBytes(bytes)
                    file
                }
            }.getOrNull()
        } ?: return false

        return playAudioFile(tempFile)
    }

    private suspend fun playElevenLabs(
        client: OkHttpClient,
        apiKey: String,
        text: String,
        voiceId: String
    ): Boolean {
        val tempFile = withContext(Dispatchers.IO) {
            runCatching {
                val cleanVoiceId = voiceId.trim().ifBlank { "21m00Tcm4TlvDq8ikWAM" }
                val payload = JSONObject().apply {
                    put("text", text.take(1500))
                    put("model_id", "eleven_multilingual_v2")
                }
                val req = Request.Builder()
                    .url("https://api.elevenlabs.io/v1/text-to-speech/$cleanVoiceId")
                    .header("xi-api-key", apiKey)
                    .header("Accept", "audio/mpeg")
                    .post(payload.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
                    .build()

                client.newCall(req).execute().use { res ->
                    if (!res.isSuccessful) return@runCatching null
                    val bytes = res.body?.bytes() ?: return@runCatching null
                    val file = File(appContext.cacheDir, "aira_tts_${UUID.randomUUID()}.mp3")
                    file.writeBytes(bytes)
                    file
                }
            }.getOrNull()
        } ?: return false

        return playAudioFile(tempFile)
    }

    private fun playAudioFile(tempFile: File): Boolean {
        return runCatching {
            val mp = MediaPlayer().apply {
                setDataSource(tempFile.absolutePath)
                setOnCompletionListener {
                    _isSpeaking.value = false
                    runCatching { it.release() }
                    mediaPlayer = null
                    tempFile.delete()
                    val cb = activeCompletionCallback
                    activeCompletionCallback = null
                    activeErrorCallback = null
                    if (cb != null) {
                        scope.launch { cb() }
                    }
                }
                setOnErrorListener { player, _, _ ->
                    _isSpeaking.value = false
                    runCatching { player.release() }
                    mediaPlayer = null
                    tempFile.delete()
                    val errCb = activeErrorCallback
                    activeCompletionCallback = null
                    activeErrorCallback = null
                    if (errCb != null) {
                        scope.launch { errCb() }
                    }
                    true
                }
                prepare()
                start()
            }
            mediaPlayer = mp
            true
        }.getOrElse {
            tempFile.delete()
            _isSpeaking.value = false
            activeCompletionCallback = null
            activeErrorCallback = null
            false
        }
    }

    private fun speakWithSystemTts(
        text: String,
        language: AppLanguage,
        elevenLabsVoiceId: String,
        voiceProvider: VoiceProviderPreset,
        voiceEndpointUrl: String,
        onComplete: (() -> Unit)?,
        onError: (() -> Unit)?
    ): Boolean {
        val engine = tts
        if (engine == null) {
            onError?.invoke()
            return false
        }
        if (!isReady) {
            pendingSpeak = PendingSpeak(
                text = text,
                language = language,
                elevenLabsVoiceId = elevenLabsVoiceId,
                voiceProvider = voiceProvider,
                voiceEndpointUrl = voiceEndpointUrl,
                onComplete = onComplete,
                onError = onError
            )
            return true
        }

        val candidates = preferredTtsLocaleTags(text, language)
        var selectedOk = false
        for (tag in candidates) {
            val res = engine.setLanguage(Locale.forLanguageTag(tag))
            if (res != TextToSpeech.LANG_MISSING_DATA && res != TextToSpeech.LANG_NOT_SUPPORTED) {
                selectedOk = true
                break
            }
        }
        if (!selectedOk) {
            if (containsUrduScript(text)) {
                scope.launch { onUrduTtsMissing?.invoke() }
            }
            engine.setLanguage(Locale.ENGLISH)
        }
        _isSpeaking.value = true
        val res = engine.speak(text, TextToSpeech.QUEUE_FLUSH, null, UUID.randomUUID().toString())
        if (res != TextToSpeech.SUCCESS) {
            _isSpeaking.value = false
            activeCompletionCallback = null
            activeErrorCallback = null
            onError?.invoke()
            return false
        }
        return true
    }

    fun stop(clearPending: Boolean = true) {
        if (clearPending) {
            pendingSpeak = null
            activeCompletionCallback = null
            activeErrorCallback = null
        }
        activeJob?.cancel()
        activeJob = null
        runCatching {
            mediaPlayer?.stop()
            mediaPlayer?.release()
        }
        mediaPlayer = null
        runCatching { tts?.stop() }
        _isSpeaking.value = false
    }

    fun shutdown() {
        stop(clearPending = true)
        scope.cancel()
        runCatching { tts?.shutdown() }
        tts = null
    }

    companion object {
        private val urduScriptRegex = Regex("[\\u0600-\\u06FF]")
        private val actionTagRegex = Regex("\\[ACTION:[^\\]]*]")
        private val urlRegex = Regex("https?://\\S+")
        private val markdownNoiseRegex = Regex("[*_`#~]")

        fun containsUrduScript(text: String): Boolean = urduScriptRegex.containsMatchIn(text)

        fun preferredTtsLocaleTags(text: String, appLanguage: AppLanguage): List<String> = when {
            containsUrduScript(text) -> listOf("ur-PK", "ur", "ur-IN")
            appLanguage == AppLanguage.URDU -> listOf("ur-PK", "ur", "ur-IN", "en-US")
            else -> listOf("en-US", "en")
        }

        fun cleanTextForSpeech(raw: String): String =
            raw.replace(actionTagRegex, " ")
                .replace(urlRegex, " ")
                .replace(markdownNoiseRegex, " ")
                .replace("✓", " ")
                .replace("•", " ")
                .replace(Regex("\\s+"), " ")
                .trim()
    }
}
