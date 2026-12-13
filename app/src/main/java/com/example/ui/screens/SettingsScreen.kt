package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.R
import com.example.data.model.ActiveBrainPreference
import com.example.data.model.AppLanguage
import com.example.data.model.AppSettings
import com.example.data.model.BackupProviderPreset
import com.example.data.model.ImageGenPreset
import com.example.data.model.McpToolInfo
import com.example.data.model.ThemeMode
import com.example.data.model.VoiceProviderPreset
import com.example.privacy.ApiKeySlot
import com.example.privacy.DataTransfer
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    settings: AppSettings,
    isAiConfigured: Boolean,
    keyPreviews: Map<ApiKeySlot, String?>,
    mcpTools: List<McpToolInfo>,
    onSaveApiKey: (ApiKeySlot, String) -> Unit,
    onDeleteApiKey: (ApiKeySlot) -> Unit,
    onTestApiKey: suspend (ApiKeySlot, String) -> Result<Unit>,
    onSetGeminiModel: (String) -> Unit,
    onSetBackupProvider: (BackupProviderPreset) -> Unit,
    onSetBackupModel: (String) -> Unit,
    onSetCustomEndpointUrl: (String) -> Unit,
    onSetActiveBrain: (ActiveBrainPreference) -> Unit,
    onSetVoiceProvider: (VoiceProviderPreset) -> Unit,
    onSetVoiceEndpointUrl: (String) -> Unit,
    onSetElevenLabsVoiceId: (String) -> Unit,
    onSetImageGenProvider: (ImageGenPreset) -> Unit,
    onSetImageGenModel: (String) -> Unit,
    onSetImageGenEndpointUrl: (String) -> Unit,
    onSetOfflineOnlyMode: (Boolean) -> Unit,
    onSetReduceAnimations: (Boolean) -> Unit,
    onSetMcpServerUrl: (String) -> Unit,
    onTestMcpConnection: suspend (String, String) -> Result<List<McpToolInfo>>,
    onSetLanguage: (AppLanguage) -> Unit,
    onSetThemeMode: (ThemeMode) -> Unit,
    onSetTtsAutoSpeak: (Boolean) -> Unit,
    onDeleteAllApiKeys: () -> Unit,
    onClearChat: () -> Unit,
    onBuildFullBackupJson: suspend () -> String,
    onOpenPrivacy: () -> Unit,
    onShowMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val backupOkMsg = stringResource(R.string.settings_export_all_ok)
    val transferErrMsg = stringResource(R.string.memory_transfer_err)
    val chatClearedMsg = stringResource(R.string.settings_clear_chat_done)
    val keyDeletedMsg = stringResource(R.string.settings_key_deleted)
    val allKeysDeletedMsg = stringResource(R.string.settings_all_keys_deleted)

    val backupLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val json = onBuildFullBackupJson()
                val res = DataTransfer.writeTextToUri(context, uri, json)
                onShowMessage(if (res.isSuccess) backupOkMsg else transferErrMsg)
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 680.dp)
                .fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // API Keys Section (Clean, Paste-Ready, Update Anytime)
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainer
                ),
                shape = MaterialTheme.shapes.large
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Key,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = stringResource(R.string.settings_api_keys_title),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        Surface(
                            color = if (isAiConfigured) MaterialTheme.colorScheme.primaryContainer
                            else MaterialTheme.colorScheme.surfaceContainerHigh,
                            shape = MaterialTheme.shapes.small
                        ) {
                            Text(
                                text = stringResource(
                                    if (isAiConfigured) R.string.provider_status_connected
                                    else R.string.provider_status_not_configured
                                ),
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isAiConfigured) MaterialTheme.colorScheme.onPrimaryContainer
                                else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }

                    Text(
                        text = stringResource(R.string.settings_api_keys_subtitle),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    // Brain Priority Selector
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = stringResource(R.string.settings_brain_priority),
                            style = MaterialTheme.typography.labelLarge
                        )
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(
                                selected = settings.activeBrain == ActiveBrainPreference.AUTO,
                                onClick = { onSetActiveBrain(ActiveBrainPreference.AUTO) },
                                label = { Text(stringResource(R.string.settings_brain_auto)) }
                            )
                            FilterChip(
                                selected = settings.activeBrain == ActiveBrainPreference.GEMINI_ONLY,
                                onClick = { onSetActiveBrain(ActiveBrainPreference.GEMINI_ONLY) },
                                label = { Text("Gemini") }
                            )
                            FilterChip(
                                selected = settings.activeBrain == ActiveBrainPreference.BACKUP_ONLY,
                                onClick = { onSetActiveBrain(ActiveBrainPreference.BACKUP_ONLY) },
                                label = { Text(settings.backupProvider.displayName) }
                            )
                        }
                    }

                    HorizontalDivider()

                    // 1. Google Gemini API Key
                    ApiKeySlotEditor(
                        slot = ApiKeySlot.GEMINI,
                        icon = Icons.Rounded.AutoAwesome,
                        title = stringResource(R.string.key_gemini_title),
                        helperText = stringResource(R.string.key_gemini_help),
                        placeholder = "AIza...",
                        savedPreview = keyPreviews[ApiKeySlot.GEMINI],
                        defaultExpanded = keyPreviews[ApiKeySlot.GEMINI].isNullOrBlank(),
                        modelLabel = stringResource(R.string.settings_model_name),
                        modelValue = settings.geminiModel,
                        onModelChange = onSetGeminiModel,
                        onSave = { raw -> onSaveApiKey(ApiKeySlot.GEMINI, raw) },
                        onDelete = {
                            onDeleteApiKey(ApiKeySlot.GEMINI)
                            onShowMessage(keyDeletedMsg)
                        },
                        onTest = { raw -> onTestApiKey(ApiKeySlot.GEMINI, raw) },
                        testTagPrefix = "key_gemini"
                    )

                    // 2. Backup AI Key (Groq / OpenAI / OpenRouter)
                    ApiKeySlotEditor(
                        slot = ApiKeySlot.BACKUP_LLM,
                        icon = Icons.Rounded.Key,
                        title = stringResource(R.string.key_backup_title),
                        helperText = stringResource(R.string.key_backup_help),
                        placeholder = "gsk_... / sk-...",
                        savedPreview = keyPreviews[ApiKeySlot.BACKUP_LLM],
                        defaultExpanded = false,
                        modelLabel = stringResource(R.string.settings_model_name),
                        modelValue = settings.backupModel,
                        onModelChange = onSetBackupModel,
                        extraContent = {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    BackupProviderPreset.entries.forEach { preset ->
                                        FilterChip(
                                            selected = settings.backupProvider == preset,
                                            onClick = { onSetBackupProvider(preset) },
                                            label = { Text(preset.displayName) }
                                        )
                                    }
                                }
                                if (settings.backupProvider == BackupProviderPreset.CUSTOM) {
                                    var urlDraft by remember(settings.customEndpointUrl) {
                                        mutableStateOf(settings.customEndpointUrl)
                                    }
                                    OutlinedTextField(
                                        value = urlDraft,
                                        onValueChange = {
                                            urlDraft = it
                                            onSetCustomEndpointUrl(it)
                                        },
                                        label = { Text(stringResource(R.string.settings_custom_endpoint_url)) },
                                        placeholder = { Text("https://api.deepseek.com/v1/chat/completions") },
                                        supportingText = {
                                            Text(stringResource(R.string.settings_custom_endpoint_hint))
                                        },
                                        singleLine = true,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("key_backup_custom_url")
                                    )
                                }
                            }
                        },
                        allowEmptyKeyTest = settings.backupProvider == BackupProviderPreset.CUSTOM &&
                            settings.resolvedBackupEndpoint().startsWith("http://"),
                        onSave = { raw -> onSaveApiKey(ApiKeySlot.BACKUP_LLM, raw) },
                        onDelete = {
                            onDeleteApiKey(ApiKeySlot.BACKUP_LLM)
                            onShowMessage(keyDeletedMsg)
                        },
                        onTest = { raw -> onTestApiKey(ApiKeySlot.BACKUP_LLM, raw) },
                        testTagPrefix = "key_backup"
                    )

                    // 3. Tavily Live Web Search API Key
                    ApiKeySlotEditor(
                        slot = ApiKeySlot.TAVILY_SEARCH,
                        icon = Icons.Rounded.Search,
                        title = stringResource(R.string.key_tavily_title),
                        helperText = stringResource(R.string.key_tavily_help),
                        placeholder = "tvly-...",
                        savedPreview = keyPreviews[ApiKeySlot.TAVILY_SEARCH],
                        defaultExpanded = false,
                        onSave = { raw -> onSaveApiKey(ApiKeySlot.TAVILY_SEARCH, raw) },
                        onDelete = {
                            onDeleteApiKey(ApiKeySlot.TAVILY_SEARCH)
                            onShowMessage(keyDeletedMsg)
                        },
                        onTest = { raw -> onTestApiKey(ApiKeySlot.TAVILY_SEARCH, raw) },
                        testTagPrefix = "key_tavily"
                    )

                    // 4. Voice / TTS API Key & Provider
                    ApiKeySlotEditor(
                        slot = ApiKeySlot.ELEVENLABS,
                        icon = Icons.Rounded.GraphicEq,
                        title = stringResource(R.string.key_eleven_title),
                        helperText = stringResource(R.string.key_eleven_help),
                        placeholder = "sk_... / sk-...",
                        savedPreview = keyPreviews[ApiKeySlot.ELEVENLABS],
                        defaultExpanded = false,
                        modelLabel = stringResource(R.string.settings_eleven_voice_id),
                        modelValue = settings.elevenLabsVoiceId,
                        onModelChange = onSetElevenLabsVoiceId,
                        extraContent = {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    VoiceProviderPreset.entries.forEach { preset ->
                                        FilterChip(
                                            selected = settings.voiceProvider == preset,
                                            onClick = { onSetVoiceProvider(preset) },
                                            label = { Text(preset.displayName) }
                                        )
                                    }
                                }
                                if (settings.voiceProvider == VoiceProviderPreset.OPENAI_COMPATIBLE) {
                                    var voiceUrlDraft by remember(settings.voiceEndpointUrl) {
                                        mutableStateOf(settings.voiceEndpointUrl)
                                    }
                                    OutlinedTextField(
                                        value = voiceUrlDraft,
                                        onValueChange = {
                                            voiceUrlDraft = it
                                            onSetVoiceEndpointUrl(it)
                                        },
                                        label = { Text(stringResource(R.string.settings_voice_endpoint_url)) },
                                        placeholder = { Text("https://api.openai.com/v1/audio/speech") },
                                        singleLine = true,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("key_voice_custom_url")
                                    )
                                }
                            }
                        },
                        allowEmptyKeyTest = settings.voiceProvider == VoiceProviderPreset.SYSTEM_FREE ||
                            (settings.voiceProvider == VoiceProviderPreset.OPENAI_COMPATIBLE &&
                                settings.resolvedVoiceEndpoint().startsWith("http://")),
                        onSave = { raw -> onSaveApiKey(ApiKeySlot.ELEVENLABS, raw) },
                        onDelete = {
                            onDeleteApiKey(ApiKeySlot.ELEVENLABS)
                            onShowMessage(keyDeletedMsg)
                        },
                        onTest = { raw -> onTestApiKey(ApiKeySlot.ELEVENLABS, raw) },
                        testTagPrefix = "key_eleven"
                    )

                    // 5. Image Generation API Key & Provider
                    ApiKeySlotEditor(
                        slot = ApiKeySlot.IMAGE_GEN,
                        icon = Icons.Rounded.Image,
                        title = stringResource(R.string.key_image_gen_title),
                        helperText = stringResource(R.string.key_image_gen_help),
                        placeholder = "AIza... / sk-...",
                        savedPreview = keyPreviews[ApiKeySlot.IMAGE_GEN],
                        defaultExpanded = false,
                        modelLabel = stringResource(R.string.settings_model_name),
                        modelValue = settings.imageGenModel,
                        onModelChange = onSetImageGenModel,
                        extraContent = {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    ImageGenPreset.entries.forEach { preset ->
                                        FilterChip(
                                            selected = settings.imageGenProvider == preset,
                                            onClick = { onSetImageGenProvider(preset) },
                                            label = { Text(preset.displayName) }
                                        )
                                    }
                                }
                                if (settings.imageGenProvider == ImageGenPreset.CUSTOM_IMAGE) {
                                    var imgUrlDraft by remember(settings.imageGenEndpointUrl) {
                                        mutableStateOf(settings.imageGenEndpointUrl)
                                    }
                                    OutlinedTextField(
                                        value = imgUrlDraft,
                                        onValueChange = {
                                            imgUrlDraft = it
                                            onSetImageGenEndpointUrl(it)
                                        },
                                        label = { Text(stringResource(R.string.settings_image_endpoint_url)) },
                                        placeholder = { Text("https://api.together.xyz/v1/images/generations") },
                                        singleLine = true,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("key_image_custom_url")
                                    )
                                }
                            }
                        },
                        allowEmptyKeyTest = settings.imageGenProvider == ImageGenPreset.CUSTOM_IMAGE &&
                            settings.resolvedImageGenEndpoint().startsWith("http://"),
                        onSave = { raw -> onSaveApiKey(ApiKeySlot.IMAGE_GEN, raw) },
                        onDelete = {
                            onDeleteApiKey(ApiKeySlot.IMAGE_GEN)
                            onShowMessage(keyDeletedMsg)
                        },
                        onTest = { raw -> onTestApiKey(ApiKeySlot.IMAGE_GEN, raw) },
                        testTagPrefix = "key_image_gen"
                    )

                    Text(
                        text = stringResource(R.string.settings_key_warning),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    val hasAnyKey = keyPreviews.values.any { !it.isNullOrBlank() }
                    if (hasAnyKey) {
                        OutlinedButton(
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                            onClick = {
                                onDeleteAllApiKeys()
                                onShowMessage(allKeysDeletedMsg)
                            },
                            modifier = Modifier.testTag("settings_delete_key_btn")
                        ) {
                            Text(stringResource(R.string.settings_delete_key))
                        }
                    }
                }
            }

            // Remote MCP Server Card
            McpServerCard(
                serverUrl = settings.mcpServerUrl,
                tokenPreview = keyPreviews[ApiKeySlot.MCP_TOKEN],
                discoveredTools = mcpTools,
                onUrlChange = onSetMcpServerUrl,
                onDeleteToken = {
                    onDeleteApiKey(ApiKeySlot.MCP_TOKEN)
                    onShowMessage(keyDeletedMsg)
                },
                onTestConnect = onTestMcpConnection
            )

            // Offline Mode & Low-RAM Performance Card
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                shape = MaterialTheme.shapes.large
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Rounded.Speed, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Text(
                            text = stringResource(R.string.settings_performance_title),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = stringResource(R.string.settings_offline_only_toggle),
                            style = MaterialTheme.typography.bodyLarge,
                            modifier = Modifier.weight(1f)
                        )
                        Switch(
                            checked = settings.offlineOnlyMode,
                            onCheckedChange = onSetOfflineOnlyMode,
                            modifier = Modifier.testTag("settings_offline_only_switch")
                        )
                    }
                    Text(
                        text = stringResource(R.string.settings_offline_only_note),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    HorizontalDivider()
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = stringResource(R.string.settings_reduce_anim_toggle),
                            style = MaterialTheme.typography.bodyLarge,
                            modifier = Modifier.weight(1f)
                        )
                        Switch(
                            checked = settings.reduceAnimations,
                            onCheckedChange = onSetReduceAnimations,
                            modifier = Modifier.testTag("settings_reduce_anim_switch")
                        )
                    }
                }
            }

            // Voice & TTS Card
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                shape = MaterialTheme.shapes.large
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = stringResource(R.string.settings_tts_toggle),
                            style = MaterialTheme.typography.titleMedium,
                            modifier = Modifier.weight(1f)
                        )
                        Switch(
                            checked = settings.ttsAutoSpeak,
                            onCheckedChange = onSetTtsAutoSpeak,
                            modifier = Modifier.testTag("settings_tts_switch")
                        )
                    }
                    Text(
                        text = stringResource(R.string.settings_voice_free_note),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Language
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                shape = MaterialTheme.shapes.large
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Rounded.Language, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Text(stringResource(R.string.settings_language), style = MaterialTheme.typography.titleMedium)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        FilterChip(
                            selected = settings.language == AppLanguage.URDU,
                            onClick = { onSetLanguage(AppLanguage.URDU) },
                            label = { Text(stringResource(R.string.setup_lang_urdu)) },
                            modifier = Modifier.testTag("settings_lang_urdu")
                        )
                        FilterChip(
                            selected = settings.language == AppLanguage.ENGLISH,
                            onClick = { onSetLanguage(AppLanguage.ENGLISH) },
                            label = { Text(stringResource(R.string.setup_lang_english)) },
                            modifier = Modifier.testTag("settings_lang_english")
                        )
                    }
                }
            }

            // Theme
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                shape = MaterialTheme.shapes.large
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Rounded.Palette, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Text(stringResource(R.string.settings_theme), style = MaterialTheme.typography.titleMedium)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = settings.themeMode == ThemeMode.SYSTEM,
                            onClick = { onSetThemeMode(ThemeMode.SYSTEM) },
                            label = { Text(stringResource(R.string.settings_theme_system)) }
                        )
                        FilterChip(
                            selected = settings.themeMode == ThemeMode.DARK,
                            onClick = { onSetThemeMode(ThemeMode.DARK) },
                            label = { Text(stringResource(R.string.settings_theme_dark)) }
                        )
                        FilterChip(
                            selected = settings.themeMode == ThemeMode.LIGHT,
                            onClick = { onSetThemeMode(ThemeMode.LIGHT) },
                            label = { Text(stringResource(R.string.settings_theme_light)) }
                        )
                    }
                }
            }

            // Device Data (Chat + Memory)
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                shape = MaterialTheme.shapes.large
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(stringResource(R.string.settings_data_section), style = MaterialTheme.typography.titleMedium)
                    OutlinedButton(
                        onClick = { backupLauncher.launch("aira_all_data.json") },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("settings_export_all_btn")
                    ) {
                        Icon(Icons.Rounded.FileUpload, contentDescription = null)
                        Text(" " + stringResource(R.string.settings_export_all))
                    }
                    OutlinedButton(
                        onClick = {
                            onClearChat()
                            onShowMessage(chatClearedMsg)
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("settings_clear_chat_btn")
                    ) {
                        Icon(Icons.Rounded.DeleteOutline, contentDescription = null)
                        Text(" " + stringResource(R.string.settings_clear_chat))
                    }
                    Text(
                        text = stringResource(R.string.settings_clear_chat_desc),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // App Info & Privacy
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                shape = MaterialTheme.shapes.large
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(stringResource(R.string.settings_app_info), style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = stringResource(
                            R.string.settings_version_format,
                            BuildConfig.VERSION_NAME,
                            BuildConfig.APPLICATION_ID
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedButton(
                        onClick = onOpenPrivacy,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("settings_privacy_btn")
                    ) {
                        Icon(Icons.Rounded.Shield, contentDescription = null)
                        Text(" " + stringResource(R.string.settings_privacy_btn))
                    }
                }
            }
        }
    }
}

@Composable
private fun ApiKeySlotEditor(
    slot: ApiKeySlot,
    icon: ImageVector,
    title: String,
    helperText: String,
    placeholder: String,
    savedPreview: String?,
    defaultExpanded: Boolean,
    modelLabel: String? = null,
    modelValue: String = "",
    onModelChange: ((String) -> Unit)? = null,
    extraContent: (@Composable () -> Unit)? = null,
    allowEmptyKeyTest: Boolean = false,
    onSave: (String) -> Unit,
    onDelete: () -> Unit,
    onTest: suspend (String) -> Result<Unit>,
    testTagPrefix: String
) {
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()

    var expanded by remember { mutableStateOf(defaultExpanded) }
    var inputText by remember(slot) { mutableStateOf("") }
    var showKeyText by remember { mutableStateOf(false) }
    var isTesting by remember { mutableStateOf(false) }
    var testStatus by remember { mutableStateOf<Pair<Boolean, String>?>(null) }

    val testOkMsg = stringResource(R.string.settings_key_test_ok)
    val savedMsg = stringResource(R.string.settings_key_saved_toast)

    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.7f),
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = if (savedPreview != null) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                    Column {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = savedPreview ?: stringResource(R.string.settings_key_empty_short),
                            style = MaterialTheme.typography.labelSmall,
                            color = if (savedPreview != null) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                IconButton(onClick = { expanded = !expanded }) {
                    Icon(
                        imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                        contentDescription = title
                    )
                }
            }

            AnimatedVisibility(visible = expanded) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = helperText,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    extraContent?.invoke()

                    if (modelLabel != null && onModelChange != null) {
                        var modelDraft by remember(modelValue) { mutableStateOf(modelValue) }
                        OutlinedTextField(
                            value = modelDraft,
                            onValueChange = {
                                modelDraft = it
                                onModelChange(it)
                            },
                            label = { Text(modelLabel) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    OutlinedTextField(
                        value = inputText,
                        onValueChange = {
                            inputText = it
                            testStatus = null
                        },
                        placeholder = { Text(savedPreview ?: placeholder) },
                        singleLine = true,
                        visualTransformation = if (showKeyText) VisualTransformation.None
                        else PasswordVisualTransformation(),
                        trailingIcon = {
                            Row {
                                IconButton(
                                    onClick = {
                                        val clip = clipboard.getText()?.text?.trim().orEmpty()
                                        if (clip.isNotEmpty()) {
                                            inputText = clip
                                            testStatus = null
                                        }
                                    },
                                    modifier = Modifier.testTag("${testTagPrefix}_paste")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.ContentPaste,
                                        contentDescription = stringResource(R.string.settings_paste)
                                    )
                                }
                                IconButton(onClick = { showKeyText = !showKeyText }) {
                                    Icon(
                                        imageVector = if (showKeyText) Icons.Rounded.VisibilityOff
                                        else Icons.Rounded.Visibility,
                                        contentDescription = stringResource(R.string.settings_toggle_visibility)
                                    )
                                }
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("${testTagPrefix}_input")
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Button(
                            enabled = !isTesting && (allowEmptyKeyTest || inputText.isNotBlank() || savedPreview != null),
                            onClick = {
                                val raw = inputText.trim()
                                if (raw.isNotEmpty()) {
                                    onSave(raw)
                                    inputText = ""
                                }
                                scope.launch {
                                    isTesting = true
                                    testStatus = null
                                    val res = onTest(raw)
                                    isTesting = false
                                    testStatus = if (res.isSuccess) {
                                        true to testOkMsg
                                    } else {
                                        false to (res.exceptionOrNull()?.message ?: savedMsg)
                                    }
                                }
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("${testTagPrefix}_save_test")
                        ) {
                            if (isTesting) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp
                                )
                            } else {
                                Text(stringResource(R.string.settings_save_and_test))
                            }
                        }

                        if (savedPreview != null) {
                            TextButton(
                                onClick = {
                                    onDelete()
                                    inputText = ""
                                    testStatus = null
                                },
                                modifier = Modifier.testTag("${testTagPrefix}_delete")
                            ) {
                                Text(
                                    text = stringResource(R.string.memory_delete),
                                    color = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                    }

                    testStatus?.let { (ok, msg) ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            if (ok) {
                                Icon(
                                    imageVector = Icons.Rounded.CheckCircle,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                            Text(
                                text = msg,
                                style = MaterialTheme.typography.bodySmall,
                                color = if (ok) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun McpServerCard(
    serverUrl: String,
    tokenPreview: String?,
    discoveredTools: List<McpToolInfo>,
    onUrlChange: (String) -> Unit,
    onDeleteToken: () -> Unit,
    onTestConnect: suspend (String, String) -> Result<List<McpToolInfo>>
) {
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    var urlDraft by remember(serverUrl) { mutableStateOf(serverUrl) }
    var tokenDraft by remember { mutableStateOf("") }
    var showToken by remember { mutableStateOf(false) }
    var isTesting by remember { mutableStateOf(false) }
    var statusMsg by remember { mutableStateOf<Pair<Boolean, String>?>(null) }

    val noToolsMsg = stringResource(R.string.settings_mcp_no_tools)
    val toolsFoundFmt = stringResource(R.string.settings_mcp_tools_found)

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        shape = MaterialTheme.shapes.large
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Rounded.Hub, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Text(
                    text = stringResource(R.string.settings_mcp_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
            }
            Text(
                text = stringResource(R.string.settings_mcp_help),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            OutlinedTextField(
                value = urlDraft,
                onValueChange = {
                    urlDraft = it
                    onUrlChange(it)
                    statusMsg = null
                },
                label = { Text(stringResource(R.string.settings_mcp_url_label)) },
                placeholder = { Text("http://192.168.1.10:3000/mcp") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("settings_mcp_url_input")
            )

            OutlinedTextField(
                value = tokenDraft,
                onValueChange = { tokenDraft = it },
                label = { Text(stringResource(R.string.settings_mcp_token_label)) },
                placeholder = { Text(tokenPreview ?: "Bearer token (optional)") },
                singleLine = true,
                visualTransformation = if (showToken) VisualTransformation.None else PasswordVisualTransformation(),
                trailingIcon = {
                    Row {
                        IconButton(onClick = {
                            val clip = clipboard.getText()?.text?.trim().orEmpty()
                            if (clip.isNotEmpty()) tokenDraft = clip
                        }) {
                            Icon(Icons.Rounded.ContentPaste, contentDescription = stringResource(R.string.settings_paste))
                        }
                        IconButton(onClick = { showToken = !showToken }) {
                            Icon(
                                imageVector = if (showToken) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                contentDescription = stringResource(R.string.settings_toggle_visibility)
                            )
                        }
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("settings_mcp_token_input")
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Button(
                    enabled = !isTesting && urlDraft.isNotBlank(),
                    onClick = {
                        scope.launch {
                            isTesting = true
                            statusMsg = null
                            val res = onTestConnect(urlDraft.trim(), tokenDraft.trim())
                            isTesting = false
                            tokenDraft = ""
                            statusMsg = res.fold(
                                onSuccess = { list ->
                                    true to if (list.isEmpty()) noToolsMsg else String.format(toolsFoundFmt, list.size)
                                },
                                onFailure = { err -> false to (err.message ?: "MCP error") }
                            )
                        }
                    },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("settings_mcp_test_btn")
                ) {
                    if (isTesting) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                    } else {
                        Text(stringResource(R.string.settings_mcp_test_btn))
                    }
                }
                if (tokenPreview != null) {
                    TextButton(onClick = onDeleteToken) {
                        Text(
                            text = stringResource(R.string.memory_delete),
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }

            statusMsg?.let { (ok, msg) ->
                Text(
                    text = msg,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (ok) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
                )
            }

            if (discoveredTools.isNotEmpty()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    discoveredTools.take(12).forEach { tool ->
                        AssistChip(
                            onClick = {},
                            label = { Text(tool.name) }
                        )
                    }
                }
            }
        }
    }
}
