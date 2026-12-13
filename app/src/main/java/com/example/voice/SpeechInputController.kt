package com.example.voice

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import com.example.data.model.AppLanguage
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class SpeechInputController(private val context: Context) {
    private var recognizer: SpeechRecognizer? = null
    private var fallbackChain: List<String> = emptyList()
    private var chainIndex = 0
    private var notifiedEnglishFallback = false

    private val _isListening = MutableStateFlow(false)
    val isListening: StateFlow<Boolean> = _isListening.asStateFlow()

    fun isAvailable(): Boolean = SpeechRecognizer.isRecognitionAvailable(context)

    fun startListening(
        language: AppLanguage,
        onPartialText: (String) -> Unit,
        onFinalText: (String) -> Unit,
        onUrduFallbackToEnglish: () -> Unit,
        onFallbackToSystemDialog: () -> Unit,
        onNoMatchOrTimeout: () -> Unit = {},
        onErrorMessage: (Int) -> Unit
    ) {
        fallbackChain = buildSpeechLocaleFallbackChain(language.tag)
        chainIndex = 0
        notifiedEnglishFallback = false
        startAtCurrentChainIndex(
            onPartialText = onPartialText,
            onFinalText = onFinalText,
            onUrduFallbackToEnglish = onUrduFallbackToEnglish,
            onFallbackToSystemDialog = onFallbackToSystemDialog,
            onNoMatchOrTimeout = onNoMatchOrTimeout,
            onErrorMessage = onErrorMessage
        )
    }

    private fun startAtCurrentChainIndex(
        onPartialText: (String) -> Unit,
        onFinalText: (String) -> Unit,
        onUrduFallbackToEnglish: () -> Unit,
        onFallbackToSystemDialog: () -> Unit,
        onNoMatchOrTimeout: () -> Unit,
        onErrorMessage: (Int) -> Unit
    ) {
        if (!isAvailable()) {
            _isListening.value = false
            onFallbackToSystemDialog()
            return
        }

        val currentTag = fallbackChain.getOrElse(chainIndex) { "en-US" }
        stopListening()

        val instance = runCatching { SpeechRecognizer.createSpeechRecognizer(context) }.getOrNull()
        if (instance == null) {
            onFallbackToSystemDialog()
            return
        }
        recognizer = instance

        instance.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {
                _isListening.value = true
            }

            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(rmsdB: Float) {}
            override fun onBufferReceived(buffer: ByteArray?) {}

            override fun onEndOfSpeech() {
                _isListening.value = false
            }

            override fun onError(error: Int) {
                _isListening.value = false
                if (isLanguageFallbackError(error) && chainIndex + 1 < fallbackChain.size) {
                    chainIndex++
                    val nextTag = fallbackChain[chainIndex]
                    if (nextTag.startsWith("en") && !notifiedEnglishFallback) {
                        notifiedEnglishFallback = true
                        onUrduFallbackToEnglish()
                    }
                    startAtCurrentChainIndex(
                        onPartialText = onPartialText,
                        onFinalText = onFinalText,
                        onUrduFallbackToEnglish = onUrduFallbackToEnglish,
                        onFallbackToSystemDialog = onFallbackToSystemDialog,
                        onNoMatchOrTimeout = onNoMatchOrTimeout,
                        onErrorMessage = onErrorMessage
                    )
                    return
                }
                if (shouldAutoFallbackToSystemVoiceDialog(error)) {
                    onFallbackToSystemDialog()
                    return
                }
                if (isNoSpeechError(error)) {
                    onNoMatchOrTimeout()
                    return
                }
                onErrorMessage(error)
            }

            override fun onResults(results: Bundle?) {
                _isListening.value = false
                val text = results
                    ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    ?.firstOrNull()
                    ?.trim()
                if (!text.isNullOrEmpty()) {
                    onFinalText(text)
                } else {
                    onNoMatchOrTimeout()
                }
            }

            override fun onPartialResults(partialResults: Bundle?) {
                val text = partialResults
                    ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    ?.firstOrNull()
                    ?.trim()
                if (!text.isNullOrEmpty()) {
                    onPartialText(text)
                }
            }

            override fun onEvent(eventType: Int, params: Bundle?) {}
        })

        val intent = buildRecognizeSpeechIntent(languageTag = currentTag, promptText = null)
        _isListening.value = true
        runCatching {
            instance.startListening(intent)
        }.onFailure {
            _isListening.value = false
            onFallbackToSystemDialog()
        }
    }

    fun stopListening() {
        _isListening.value = false
        runCatching {
            recognizer?.stopListening()
            recognizer?.destroy()
        }
        recognizer = null
    }

    fun destroy() {
        stopListening()
    }

    companion object {
        private const val CODE_LANG_NOT_SUPPORTED = 12
        private const val CODE_LANG_UNAVAILABLE = 13

        fun buildSpeechLocaleFallbackChain(primaryTag: String): List<String> {
            val clean = primaryTag.trim()
            return if (clean.startsWith("ur", ignoreCase = true)) {
                listOf("ur-PK", "ur", "ur-IN", "en-US")
            } else {
                listOf(clean.ifBlank { "en-US" })
            }
        }

        fun isLanguageFallbackError(errorCode: Int): Boolean {
            return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                errorCode == SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED ||
                    errorCode == SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE
            } else {
                errorCode == CODE_LANG_NOT_SUPPORTED || errorCode == CODE_LANG_UNAVAILABLE
            }
        }

        fun shouldAutoFallbackToSystemVoiceDialog(errorCode: Int): Boolean =
            errorCode == SpeechRecognizer.ERROR_CLIENT ||
                errorCode == SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS ||
                errorCode == SpeechRecognizer.ERROR_RECOGNIZER_BUSY ||
                errorCode == SpeechRecognizer.ERROR_AUDIO

        fun isNoSpeechError(errorCode: Int): Boolean =
            errorCode == SpeechRecognizer.ERROR_NO_MATCH ||
                errorCode == SpeechRecognizer.ERROR_SPEECH_TIMEOUT

        fun isNetworkError(errorCode: Int): Boolean =
            errorCode == SpeechRecognizer.ERROR_NETWORK ||
                errorCode == SpeechRecognizer.ERROR_NETWORK_TIMEOUT ||
                errorCode == SpeechRecognizer.ERROR_SERVER

        fun buildRecognizeSpeechIntent(languageTag: String, promptText: String?): Intent =
            Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, languageTag)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, languageTag)
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 1500L)
                if (!promptText.isNullOrBlank()) {
                    putExtra(RecognizerIntent.EXTRA_PROMPT, promptText)
                }
            }
    }
}
