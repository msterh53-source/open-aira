package com.example.ui.screens

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.AlarmClock
import android.speech.RecognizerIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.EventNote
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.example.R
import com.example.camera.CameraCaptureDialog
import com.example.data.model.AppLanguage
import com.example.data.model.ChatMessage
import com.example.data.model.MessageRole
import com.example.data.model.ParsedAction
import com.example.data.model.SafeActionType
import com.example.data.model.VoiceProviderPreset
import com.example.device.DeviceControlExecutor
import com.example.privacy.ApiKeyStore
import com.example.privacy.AttachedImage
import com.example.privacy.ImageUtils
import com.example.voice.SpeechInputController
import com.example.voice.TtsController
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import java.io.File

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ChatScreen(
    messages: List<ChatMessage>,
    draftText: String,
    attachedImage: AttachedImage?,
    isGenerating: Boolean,
    agentStatus: String?,
    isAiConfigured: Boolean,
    isOnline: Boolean,
    offlineOnlyMode: Boolean,
    reduceAnimations: Boolean,
    language: AppLanguage,
    voiceProvider: VoiceProviderPreset,
    voiceEndpointUrl: String,
    elevenLabsVoiceId: String,
    apiKeyStore: ApiKeyStore,
    httpClient: OkHttpClient,
    latestSpokenReply: Pair<Long, String>?,
    onDraftChange: (String) -> Unit,
    onQuickPrompt: (String) -> Unit,
    onAttachImage: (AttachedImage?) -> Unit,
    onSend: () -> Unit,
    onSendVoiceTurn: () -> Unit,
    onStop: () -> Unit,
    onSaveNoteAction: (String) -> Unit,
    onCreateReminderAction: (String) -> Unit,
    onOpenRemindersTab: () -> Unit,
    onOpenSettingsTab: () -> Unit,
    onClearSpokenEvent: () -> Unit,
    onShowMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()

    val speechController = remember { SpeechInputController(context) }
    val ttsController = remember { TtsController(context, apiKeyStore, httpClient) }
    var isListening by remember { mutableStateOf(false) }
    var isSpeaking by remember { mutableStateOf(false) }
    var isVoiceConversationMode by remember { mutableStateOf(false) }
    var voiceInputLanguage by remember(language) { mutableStateOf(language) }
    var pendingStartAfterMicPerm by remember { mutableStateOf<Boolean?>(null) }
    var notifiedUrduTtsMissing by remember { mutableStateOf(false) }

    var showCameraXPreview by remember { mutableStateOf(false) }
    var pendingCameraUri by remember { mutableStateOf<Uri?>(null) }
    var pendingPreviewImage by remember { mutableStateOf<AttachedImage?>(null) }
    var showMicRationale by remember { mutableStateOf(false) }
    var showCameraRationale by remember { mutableStateOf(false) }
    var pendingConfirmAction by remember { mutableStateOf<ParsedAction?>(null) }

    val micDeniedMsg = stringResource(R.string.perm_denied_mic)
    val camDeniedMsg = stringResource(R.string.perm_denied_cam)
    val speechUnavailableMsg = stringResource(R.string.err_speech_unavailable)
    val speechNetworkMsg = stringResource(R.string.err_speech_network)
    val voiceNoSpeechMsg = stringResource(R.string.chat_voice_no_speech)
    val urduFallbackMsg = stringResource(R.string.chat_urdu_stt_fallback)
    val urduTtsMissingMsg = stringResource(R.string.chat_tts_urdu_missing)
    val imageLoadErrMsg = stringResource(R.string.err_image_load)
    val savedNoteMsg = stringResource(R.string.action_saved_note)
    val copiedMsg = stringResource(R.string.chat_copied)

    var inAppBrowserUrl by remember { mutableStateOf<String?>(null) }

    val executeDeviceAction: (ParsedAction) -> Unit = { action ->
        when (action.type) {
            SafeActionType.SAVE_NOTE -> {
                onSaveNoteAction(action.payload)
                onShowMessage(savedNoteMsg)
            }
            SafeActionType.CREATE_REMINDER -> onCreateReminderAction(action.payload)
            SafeActionType.LIST_REMINDERS -> onOpenRemindersTab()
            SafeActionType.OPEN_SETTINGS -> onOpenSettingsTab()
            else -> {
                scope.launch {
                    val outcome = DeviceControlExecutor.executeConfirmedAction(
                        context = context,
                        action = action
                    )
                    if (outcome.openInAppUrl != null) {
                        inAppBrowserUrl = outcome.openInAppUrl
                    }
                    if (outcome.fallbackToReminderText != null) {
                        onCreateReminderAction(outcome.fallbackToReminderText)
                    }
                    if (outcome.message.isNotBlank()) {
                        onShowMessage(outcome.message)
                    }
                }
            }
        }
    }

    val systemVoiceDialogLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val text = result.data
                ?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
                ?.firstOrNull()
                ?.trim()
            if (!text.isNullOrEmpty()) {
                onDraftChange(text)
                if (isVoiceConversationMode) {
                    onSendVoiceTurn()
                }
            } else if (isVoiceConversationMode) {
                isVoiceConversationMode = false
            }
        } else if (isVoiceConversationMode) {
            isVoiceConversationMode = false
        }
    }

    val launchSystemVoiceDialog: () -> Unit = {
        val prompt = if (voiceInputLanguage == AppLanguage.URDU) "اردو میں بولیں…" else "Speak now…"
        val intent = SpeechInputController.buildRecognizeSpeechIntent(voiceInputLanguage.tag, prompt)
        runCatching {
            systemVoiceDialogLauncher.launch(intent)
        }.onFailure {
            isVoiceConversationMode = false
            onShowMessage(speechUnavailableMsg)
        }
    }

    val startVoiceCapture: (Boolean) -> Unit = { autoSendMode ->
        isVoiceConversationMode = autoSendMode
        ttsController.stop(clearPending = true)
        speechController.startListening(
            language = voiceInputLanguage,
            onPartialText = { recognized -> onDraftChange(recognized) },
            onFinalText = { recognized ->
                onDraftChange(recognized)
                if (isVoiceConversationMode) {
                    onSendVoiceTurn()
                }
            },
            onUrduFallbackToEnglish = { onShowMessage(urduFallbackMsg) },
            onFallbackToSystemDialog = { launchSystemVoiceDialog() },
            onNoMatchOrTimeout = {
                isVoiceConversationMode = false
                onShowMessage(voiceNoSpeechMsg)
            },
            onErrorMessage = { errCode ->
                isVoiceConversationMode = false
                onShowMessage(
                    if (SpeechInputController.isNetworkError(errCode)) speechNetworkMsg else speechUnavailableMsg
                )
            }
        )
    }

    LaunchedEffect(speechController) {
        speechController.isListening.collect { isListening = it }
    }
    LaunchedEffect(ttsController) {
        ttsController.onUrduTtsMissing = {
            if (!notifiedUrduTtsMissing) {
                notifiedUrduTtsMissing = true
                onShowMessage(urduTtsMissingMsg)
            }
        }
        ttsController.isSpeaking.collect { isSpeaking = it }
    }
    LaunchedEffect(latestSpokenReply) {
        val item = latestSpokenReply ?: return@LaunchedEffect
        ttsController.speak(
            text = item.second,
            language = voiceInputLanguage,
            elevenLabsVoiceId = elevenLabsVoiceId,
            voiceProvider = voiceProvider,
            voiceEndpointUrl = voiceEndpointUrl,
            onComplete = {
                if (isVoiceConversationMode && !isGenerating) {
                    startVoiceCapture(true)
                }
            },
            onError = {
                isVoiceConversationMode = false
            }
        )
        onClearSpokenEvent()
    }
    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.size - 1)
        }
    }
    DisposableEffect(Unit) {
        onDispose {
            speechController.destroy()
            ttsController.shutdown()
        }
    }

    val requestOrStartVoice: (Boolean) -> Unit = { autoSendMode ->
        if ((autoSendMode && isVoiceConversationMode) || (!autoSendMode && isListening)) {
            isVoiceConversationMode = false
            speechController.stopListening()
            ttsController.stop(clearPending = true)
        } else {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.RECORD_AUDIO
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                pendingStartAfterMicPerm = autoSendMode
                showMicRationale = true
            } else {
                startVoiceCapture(autoSendMode)
            }
        }
    }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        val autoMode = pendingStartAfterMicPerm ?: false
        pendingStartAfterMicPerm = null
        if (granted) startVoiceCapture(autoMode) else onShowMessage(micDeniedMsg)
    }

    val systemCameraLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.TakePicture()
    ) { success ->
        val uri = pendingCameraUri
        if (success && uri != null) {
            scope.launch {
                val img = ImageUtils.loadAndDownscale(context, uri)
                if (img != null) {
                    pendingPreviewImage = img
                } else {
                    onShowMessage(imageLoadErrMsg)
                }
            }
        }
    }

    val launchSystemCameraFallback: () -> Unit = {
        showCameraXPreview = false
        val uri = ImageUtils.createCameraOutputUri(context)
        pendingCameraUri = uri
        systemCameraLauncher.launch(uri)
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) showCameraXPreview = true else onShowMessage(camDeniedMsg)
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val img = ImageUtils.loadAndDownscale(context, uri)
                if (img != null) {
                    pendingPreviewImage = img
                } else {
                    onShowMessage(imageLoadErrMsg)
                }
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .imePadding()
            .padding(horizontal = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Slim offline strip when offline or Offline-Only mode is enabled
        AnimatedVisibility(visible = !isOnline || offlineOnlyMode) {
            Surface(
                color = MaterialTheme.colorScheme.tertiaryContainer,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .widthIn(max = 720.dp)
                    .fillMaxWidth()
                    .padding(top = 4.dp, bottom = 4.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.WifiOff,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.tertiary,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = stringResource(R.string.chat_offline_banner),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onTertiaryContainer
                    )
                }
            }
        }

        // Chat Feed or Minimal ChatGPT-style Welcome
        Box(
            modifier = Modifier
                .weight(1f)
                .widthIn(max = 720.dp)
                .fillMaxWidth()
        ) {
            if (messages.isEmpty()) {
                val prompt1 = stringResource(R.string.chat_quick_prompt_1)
                val prompt2 = stringResource(R.string.chat_quick_prompt_2)
                val prompt3 = stringResource(R.string.chat_quick_prompt_3)
                val prompt4 = stringResource(R.string.chat_quick_prompt_4)

                Column(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .widthIn(max = 460.dp)
                        .padding(horizontal = 16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    JarvisPulseOrb(
                        isActive = isListening || isGenerating,
                        reduceAnimations = reduceAnimations,
                        primary = MaterialTheme.colorScheme.primary,
                        secondary = MaterialTheme.colorScheme.tertiary,
                        container = MaterialTheme.colorScheme.primaryContainer
                    )

                    Text(
                        text = stringResource(R.string.chat_empty_title),
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.SemiBold,
                        textAlign = TextAlign.Center
                    )

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        SuggestionChip(
                            onClick = { onQuickPrompt(prompt1) },
                            label = { Text(prompt1) }
                        )
                        SuggestionChip(
                            onClick = { onQuickPrompt(prompt2) },
                            label = { Text(prompt2) }
                        )
                        SuggestionChip(
                            onClick = { onQuickPrompt(prompt3) },
                            label = { Text(prompt3) }
                        )
                        SuggestionChip(
                            onClick = { onQuickPrompt(prompt4) },
                            label = { Text(prompt4) }
                        )
                    }

                    if (!isAiConfigured) {
                        FilledTonalButton(
                            onClick = onOpenSettingsTab,
                            shape = CircleShape,
                            modifier = Modifier.testTag("chat_add_api_key_pill")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Key,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Text("  " + stringResource(R.string.chat_add_key_cta))
                        }
                    }
                }
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    items(messages, key = { it.id }) { msg ->
                        ChatMessageRow(
                            message = msg,
                            isSpeaking = isSpeaking,
                            onSpeak = {
                                if (isSpeaking) ttsController.stop()
                                else ttsController.speak(
                                    text = msg.text,
                                    language = language,
                                    elevenLabsVoiceId = elevenLabsVoiceId,
                                    voiceProvider = voiceProvider,
                                    voiceEndpointUrl = voiceEndpointUrl
                                )
                            },
                            onCopy = {
                                clipboard.setText(AnnotatedString(msg.text))
                                onShowMessage(copiedMsg)
                            },
                            onOpenSettings = onOpenSettingsTab,
                            onActionClick = { action -> pendingConfirmAction = action }
                        )
                    }
                    if (isGenerating) {
                        item {
                            Row(
                                modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp
                                )
                                Text(
                                    text = agentStatus?.takeIf { it.isNotBlank() }
                                        ?: stringResource(R.string.chat_thinking),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }

        // Active Voice Listening / Voice Chat Bar with 1-tap Urdu <-> English Switch
        AnimatedVisibility(visible = isListening || isVoiceConversationMode) {
            Surface(
                color = MaterialTheme.colorScheme.primaryContainer,
                shape = CircleShape,
                modifier = Modifier
                    .widthIn(max = 720.dp)
                    .padding(bottom = 8.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = if (isSpeaking) Icons.AutoMirrored.Rounded.VolumeUp else Icons.Rounded.GraphicEq,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = when {
                            isSpeaking -> stringResource(R.string.chat_voice_speaking)
                            isVoiceConversationMode -> stringResource(
                                R.string.chat_voice_chat_on,
                                if (voiceInputLanguage == AppLanguage.URDU) stringResource(R.string.chat_voice_lang_ur)
                                else stringResource(R.string.chat_voice_lang_en)
                            )
                            else -> stringResource(R.string.chat_mic_on)
                        },
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    Surface(
                        onClick = {
                            val nextLang = if (voiceInputLanguage == AppLanguage.URDU) AppLanguage.ENGLISH else AppLanguage.URDU
                            voiceInputLanguage = nextLang
                            if (isListening) {
                                speechController.stopListening()
                                startVoiceCapture(isVoiceConversationMode)
                            }
                        },
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surface
                    ) {
                        Text(
                            text = if (voiceInputLanguage == AppLanguage.URDU) {
                                stringResource(R.string.chat_voice_lang_ur)
                            } else {
                                stringResource(R.string.chat_voice_lang_en)
                            },
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                    TextButton(
                        onClick = {
                            isVoiceConversationMode = false
                            speechController.stopListening()
                            ttsController.stop(clearPending = true)
                        },
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                    ) {
                        Text(stringResource(R.string.chat_voice_stop))
                    }
                }
            }
        }

        // Attached Image Preview Chip
        AnimatedVisibility(visible = attachedImage != null) {
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .widthIn(max = 720.dp)
                    .fillMaxWidth()
                    .padding(bottom = 8.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    attachedImage?.let { img ->
                        Image(
                            bitmap = img.previewBitmap.asImageBitmap(),
                            contentDescription = stringResource(R.string.chat_image_attached),
                            modifier = Modifier
                                .size(42.dp)
                                .clip(RoundedCornerShape(10.dp)),
                            contentScale = ContentScale.Crop
                        )
                    }
                    Text(
                        text = stringResource(R.string.chat_image_attached),
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = { onAttachImage(null) }) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = stringResource(R.string.chat_remove_image)
                        )
                    }
                }
            }
        }

        // ChatGPT/Gemini Style Clean Floating Composer Pill
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            shape = RoundedCornerShape(26.dp),
            tonalElevation = 2.dp,
            modifier = Modifier
                .widthIn(max = 720.dp)
                .fillMaxWidth()
                .padding(bottom = 10.dp)
        ) {
            Column(
                modifier = Modifier.padding(start = 16.dp, end = 10.dp, top = 12.dp, bottom = 8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 2.dp, vertical = 2.dp)
                ) {
                    if (draftText.isEmpty()) {
                        Text(
                            text = stringResource(R.string.chat_input_hint),
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    BasicTextField(
                        value = draftText,
                        onValueChange = onDraftChange,
                        textStyle = MaterialTheme.typography.bodyLarge.copy(
                            color = MaterialTheme.colorScheme.onSurface
                        ),
                        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                        maxLines = 5,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("chat_input_field")
                    )
                }

                Spacer(modifier = Modifier.height(6.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        IconButton(
                            onClick = {
                                photoPickerLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("chat_gallery_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PhotoLibrary,
                                contentDescription = stringResource(R.string.chat_gallery),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        IconButton(
                            onClick = {
                                val granted = ContextCompat.checkSelfPermission(
                                    context,
                                    Manifest.permission.CAMERA
                                ) == PackageManager.PERMISSION_GRANTED
                                if (granted) showCameraXPreview = true else showCameraRationale = true
                            },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("chat_camera_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CameraAlt,
                                contentDescription = stringResource(R.string.chat_camera),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        IconButton(
                            onClick = { requestOrStartVoice(false) },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("chat_mic_button")
                        ) {
                            Icon(
                                imageVector = if (isListening && !isVoiceConversationMode) Icons.Rounded.GraphicEq else Icons.Rounded.Mic,
                                contentDescription = stringResource(R.string.chat_mic),
                                tint = if (isListening && !isVoiceConversationMode) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (isSpeaking) {
                            IconButton(
                                onClick = {
                                    isVoiceConversationMode = false
                                    ttsController.stop(clearPending = true)
                                },
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("chat_stop_tts_button")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.VolumeOff,
                                    contentDescription = stringResource(R.string.chat_stop_speaking),
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                        }

                        if (isGenerating) {
                            FilledIconButton(
                                onClick = {
                                    isVoiceConversationMode = false
                                    onStop()
                                },
                                colors = IconButtonDefaults.filledIconButtonColors(
                                    containerColor = MaterialTheme.colorScheme.errorContainer,
                                    contentColor = MaterialTheme.colorScheme.onErrorContainer
                                ),
                                modifier = Modifier
                                    .size(44.dp)
                                    .testTag("chat_stop_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Stop,
                                    contentDescription = stringResource(R.string.chat_stop)
                                )
                            }
                        } else if (draftText.isNotBlank() || attachedImage != null) {
                            FilledIconButton(
                                onClick = onSend,
                                modifier = Modifier
                                    .size(44.dp)
                                    .testTag("chat_send_button")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.Send,
                                    contentDescription = stringResource(R.string.chat_send)
                                )
                            }
                        } else {
                            FilledIconButton(
                                onClick = { requestOrStartVoice(true) },
                                colors = IconButtonDefaults.filledIconButtonColors(
                                    containerColor = if (isVoiceConversationMode) MaterialTheme.colorScheme.errorContainer
                                    else MaterialTheme.colorScheme.primary,
                                    contentColor = if (isVoiceConversationMode) MaterialTheme.colorScheme.onErrorContainer
                                    else MaterialTheme.colorScheme.onPrimary
                                ),
                                modifier = Modifier
                                    .size(44.dp)
                                    .testTag("chat_voice_chat_button")
                            ) {
                                Icon(
                                    imageVector = if (isVoiceConversationMode) Icons.Rounded.Stop else Icons.Rounded.GraphicEq,
                                    contentDescription = stringResource(R.string.chat_voice_chat)
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    // In-App CameraX Preview Dialog
    if (showCameraXPreview) {
        CameraCaptureDialog(
            onPhotoCaptured = { captured ->
                showCameraXPreview = false
                pendingPreviewImage = captured
            },
            onFallbackToSystemCamera = launchSystemCameraFallback,
            onDismiss = { showCameraXPreview = false },
            onError = { err ->
                showCameraXPreview = false
                onShowMessage(err)
            }
        )
    }

    if (showMicRationale) {
        AlertDialog(
            onDismissRequest = { showMicRationale = false },
            title = { Text(stringResource(R.string.perm_mic_title)) },
            text = { Text(stringResource(R.string.perm_mic_body)) },
            confirmButton = {
                Button(onClick = {
                    showMicRationale = false
                    micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                }) {
                    Text(stringResource(R.string.perm_allow))
                }
            },
            dismissButton = {
                TextButton(onClick = { showMicRationale = false }) {
                    Text(stringResource(R.string.perm_cancel))
                }
            }
        )
    }

    if (showCameraRationale) {
        AlertDialog(
            onDismissRequest = { showCameraRationale = false },
            title = { Text(stringResource(R.string.perm_cam_title)) },
            text = { Text(stringResource(R.string.perm_cam_body)) },
            confirmButton = {
                Button(onClick = {
                    showCameraRationale = false
                    cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                }) {
                    Text(stringResource(R.string.perm_allow))
                }
            },
            dismissButton = {
                TextButton(onClick = { showCameraRationale = false }) {
                    Text(stringResource(R.string.perm_cancel))
                }
            }
        )
    }

    pendingPreviewImage?.let { previewImg ->
        AlertDialog(
            onDismissRequest = { pendingPreviewImage = null },
            title = { Text(stringResource(R.string.chat_photo_preview_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Image(
                        bitmap = previewImg.previewBitmap.asImageBitmap(),
                        contentDescription = stringResource(R.string.chat_photo_preview_title),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(190.dp)
                            .clip(MaterialTheme.shapes.medium),
                        contentScale = ContentScale.Crop
                    )
                    Text(
                        text = stringResource(R.string.chat_photo_preview_desc),
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    onAttachImage(previewImg)
                    pendingPreviewImage = null
                }) {
                    Text(stringResource(R.string.chat_photo_attach_btn))
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingPreviewImage = null }) {
                    Text(stringResource(R.string.chat_photo_discard_btn))
                }
            }
        )
    }

    pendingConfirmAction?.let { action ->
        val desc = when (action.type) {
            SafeActionType.WEB_SEARCH -> stringResource(R.string.action_confirm_web)
            SafeActionType.OPEN_URL -> stringResource(R.string.action_confirm_open_url)
            SafeActionType.YOUTUBE_SEARCH -> stringResource(R.string.action_confirm_youtube)
            SafeActionType.MAPS_SEARCH -> stringResource(R.string.action_confirm_maps)
            SafeActionType.SAVE_NOTE -> stringResource(R.string.action_confirm_save_note)
            SafeActionType.CREATE_REMINDER -> stringResource(R.string.action_confirm_reminder)
            SafeActionType.LIST_REMINDERS -> stringResource(R.string.action_list_reminders)
            SafeActionType.OPEN_SETTINGS -> stringResource(R.string.action_confirm_settings)
            SafeActionType.DIAL_NUMBER -> stringResource(R.string.action_confirm_dial)
            SafeActionType.SEND_SMS -> stringResource(R.string.action_confirm_sms)
            SafeActionType.OPEN_WHATSAPP -> stringResource(R.string.action_confirm_whatsapp)
            SafeActionType.SET_CLOCK_ALARM -> stringResource(R.string.action_confirm_clock_alarm)
            SafeActionType.SET_TIMER -> stringResource(R.string.action_confirm_timer)
            SafeActionType.TOGGLE_FLASHLIGHT -> stringResource(R.string.action_confirm_flashlight)
            SafeActionType.OPEN_APP -> stringResource(R.string.action_confirm_open_app)
            SafeActionType.OPEN_SYSTEM_PANEL -> stringResource(R.string.action_confirm_system_panel)
            SafeActionType.SHARE_TEXT -> stringResource(R.string.action_confirm_share)
        }
        AlertDialog(
            onDismissRequest = { pendingConfirmAction = null },
            title = { Text(stringResource(R.string.action_confirm_title) + " · " + action.label) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(desc)
                    if (action.payload.isNotBlank()) {
                        Text(
                            text = "\"${action.payload}\"",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    val act = pendingConfirmAction
                    pendingConfirmAction = null
                    if (act != null) {
                        executeDeviceAction(act)
                    }
                }) {
                    Text(stringResource(R.string.action_confirm_btn))
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingConfirmAction = null }) {
                    Text(stringResource(R.string.perm_cancel))
                }
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ChatMessageRow(
    message: ChatMessage,
    isSpeaking: Boolean,
    onSpeak: () -> Unit,
    onCopy: () -> Unit,
    onOpenSettings: () -> Unit,
    onActionClick: (ParsedAction) -> Unit
) {
    val isUser = message.role == MessageRole.USER
    var showDetails by remember { mutableStateOf(false) }

    if (isUser) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End
        ) {
            Surface(
                color = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier.widthIn(max = 320.dp)
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (message.hasImage) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Image,
                                contentDescription = null,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = stringResource(R.string.chat_image_attached),
                                style = MaterialTheme.typography.labelSmall
                            )
                        }
                    }
                    Text(
                        text = message.text,
                        style = MaterialTheme.typography.bodyLarge
                    )
                }
            }
        }
    } else {
        // Clean ChatGPT/Gemini-style editorial Assistant message
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.Top
        ) {
            Box(
                modifier = Modifier
                    .padding(top = 2.dp)
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(
                        if (message.isError) MaterialTheme.colorScheme.errorContainer
                        else MaterialTheme.colorScheme.primaryContainer
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.AutoAwesome,
                    contentDescription = null,
                    tint = if (message.isError) MaterialTheme.colorScheme.error
                    else MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(16.dp)
                )
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (message.isError) {
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer,
                        contentColor = MaterialTheme.colorScheme.onErrorContainer,
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = message.text,
                                style = MaterialTheme.typography.bodyMedium
                            )
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (message.isNotConfiguredError) {
                                    OutlinedButton(onClick = onOpenSettings) {
                                        Icon(
                                            imageVector = Icons.Rounded.Key,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Text("  " + stringResource(R.string.chat_open_keys_settings))
                                    }
                                }
                                if (!message.errorDetails.isNullOrBlank()) {
                                    TextButton(onClick = { showDetails = !showDetails }) {
                                        Text(
                                            stringResource(
                                                if (showDetails) R.string.chat_hide_details
                                                else R.string.chat_technical_details
                                            )
                                        )
                                    }
                                }
                            }
                            AnimatedVisibility(visible = showDetails) {
                                Text(
                                    text = message.errorDetails.orEmpty(),
                                    style = MaterialTheme.typography.labelSmall
                                )
                            }
                        }
                    }
                } else {
                    val generatedBitmap = remember(message.generatedImagePath) {
                        message.generatedImagePath?.let { path ->
                            runCatching { BitmapFactory.decodeFile(path) }.getOrNull()
                        }
                    }
                    if (generatedBitmap != null && message.generatedImagePath != null) {
                        val context = LocalContext.current
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Image(
                                    bitmap = generatedBitmap.asImageBitmap(),
                                    contentDescription = stringResource(R.string.chat_generated_image_desc),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(220.dp)
                                        .clip(RoundedCornerShape(14.dp)),
                                    contentScale = ContentScale.Crop
                                )
                                TextButton(
                                    onClick = {
                                        runCatching {
                                            val file = File(message.generatedImagePath)
                                            val uri = FileProvider.getUriForFile(
                                                context,
                                                "${context.packageName}.fileprovider",
                                                file
                                            )
                                            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                                type = "image/png"
                                                putExtra(Intent.EXTRA_STREAM, uri)
                                                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                            }
                                            context.startActivity(Intent.createChooser(shareIntent, "AIRA"))
                                        }
                                    }
                                ) {
                                    Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Text("  " + stringResource(R.string.chat_share_image))
                                }
                            }
                        }
                    }

                    Text(
                        text = message.text,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onBackground
                    )

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        IconButton(
                            onClick = onSpeak,
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(
                                imageVector = if (isSpeaking) Icons.AutoMirrored.Rounded.VolumeOff
                                else Icons.AutoMirrored.Rounded.VolumeUp,
                                contentDescription = stringResource(R.string.chat_speak_aloud),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        IconButton(
                            onClick = onCopy,
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ContentCopy,
                                contentDescription = stringResource(R.string.chat_copy),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(17.dp)
                            )
                        }
                    }
                }

                if (message.actionChips.isNotEmpty()) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        message.actionChips.forEach { action ->
                            val icon = when (action.type) {
                                SafeActionType.WEB_SEARCH, SafeActionType.YOUTUBE_SEARCH, SafeActionType.MAPS_SEARCH, SafeActionType.OPEN_URL -> Icons.Rounded.Search
                                SafeActionType.SAVE_NOTE -> Icons.Rounded.BookmarkAdd
                                SafeActionType.CREATE_REMINDER -> Icons.Rounded.NotificationsActive
                                SafeActionType.LIST_REMINDERS -> Icons.AutoMirrored.Rounded.EventNote
                                SafeActionType.OPEN_SETTINGS -> Icons.Rounded.Settings
                                SafeActionType.DIAL_NUMBER -> Icons.Rounded.Call
                                SafeActionType.SEND_SMS, SafeActionType.OPEN_WHATSAPP, SafeActionType.SHARE_TEXT -> Icons.Rounded.Share
                                SafeActionType.SET_CLOCK_ALARM, SafeActionType.SET_TIMER -> Icons.Rounded.Alarm
                                SafeActionType.TOGGLE_FLASHLIGHT, SafeActionType.OPEN_APP, SafeActionType.OPEN_SYSTEM_PANEL -> Icons.Rounded.Settings
                            }
                            AssistChip(
                                onClick = { onActionClick(action) },
                                label = { Text(action.label) },
                                leadingIcon = {
                                    Icon(
                                        imageVector = icon,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun JarvisPulseOrb(
    isActive: Boolean,
    reduceAnimations: Boolean,
    primary: Color,
    secondary: Color,
    container: Color
) {
    val pulse: Float
    val sweepAngle: Float
    if (reduceAnimations) {
        pulse = if (isActive) 1.02f else 0.96f
        sweepAngle = 25f
    } else {
        val transition = rememberInfiniteTransition(label = "aira_orb")
        val animatedPulse by transition.animateFloat(
            initialValue = 0.88f,
            targetValue = 1.06f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = if (isActive) 900 else 2200, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "orb_pulse"
        )
        val animatedSweep by transition.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = if (isActive) 2400 else 7500),
                repeatMode = RepeatMode.Restart
            ),
            label = "orb_sweep"
        )
        pulse = animatedPulse
        sweepAngle = animatedSweep
    }

    Box(
        modifier = Modifier.size(84.dp),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val radius = (size.minDimension / 2f) * 0.78f * pulse
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(primary.copy(alpha = 0.32f), container.copy(alpha = 0.08f))
                ),
                radius = radius
            )
            drawArc(
                color = primary.copy(alpha = 0.55f),
                startAngle = sweepAngle,
                sweepAngle = 110f,
                useCenter = false,
                style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round)
            )
            drawArc(
                color = secondary.copy(alpha = 0.45f),
                startAngle = sweepAngle + 180f,
                sweepAngle = 90f,
                useCenter = false,
                style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round)
            )
        }
        Box(
            modifier = Modifier
                .size(56.dp)
                .clip(CircleShape)
                .background(
                    Brush.radialGradient(
                        listOf(primary.copy(alpha = 0.28f), container)
                    )
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.AutoAwesome,
                contentDescription = null,
                tint = primary,
                modifier = Modifier.size(28.dp)
            )
        }
    }
}
