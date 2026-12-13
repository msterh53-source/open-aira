package com.example.data.repo

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.model.ActiveBrainPreference
import com.example.data.model.AppLanguage
import com.example.data.model.AppSettings
import com.example.data.model.BackupProviderPreset
import com.example.data.model.ImageGenPreset
import com.example.data.model.ThemeMode
import com.example.data.model.VoiceProviderPreset
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.jarvisDataStore by preferencesDataStore(name = "jarvis_settings")

class SettingsRepository(private val context: Context) {
    private object Keys {
        val SETUP_COMPLETED = booleanPreferencesKey("setup_completed")
        val LANGUAGE = stringPreferencesKey("language")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val TTS_AUTO_SPEAK = booleanPreferencesKey("tts_auto_speak")
        val OFFLINE_ONLY_MODE = booleanPreferencesKey("offline_only_mode")
        val REDUCE_ANIMATIONS = booleanPreferencesKey("reduce_animations")
        val GEMINI_MODEL = stringPreferencesKey("gemini_model")
        val BACKUP_PROVIDER = stringPreferencesKey("backup_provider")
        val BACKUP_MODEL = stringPreferencesKey("backup_model")
        val CUSTOM_ENDPOINT_URL = stringPreferencesKey("custom_endpoint_url")
        val ACTIVE_BRAIN = stringPreferencesKey("active_brain")
        val VOICE_PROVIDER = stringPreferencesKey("voice_provider")
        val VOICE_ENDPOINT_URL = stringPreferencesKey("voice_endpoint_url")
        val ELEVEN_VOICE_ID = stringPreferencesKey("eleven_voice_id")
        val IMAGE_GEN_PROVIDER = stringPreferencesKey("image_gen_provider")
        val IMAGE_GEN_MODEL = stringPreferencesKey("image_gen_model")
        val IMAGE_GEN_ENDPOINT_URL = stringPreferencesKey("image_gen_endpoint_url")
        val MCP_SERVER_URL = stringPreferencesKey("mcp_server_url")
    }

    val settingsFlow: Flow<AppSettings> = context.jarvisDataStore.data.map { prefs ->
        val backupPreset = BackupProviderPreset.fromKey(prefs[Keys.BACKUP_PROVIDER])
        val imagePreset = ImageGenPreset.fromKey(prefs[Keys.IMAGE_GEN_PROVIDER])
        val voicePreset = VoiceProviderPreset.fromKey(prefs[Keys.VOICE_PROVIDER])
        AppSettings(
            setupCompleted = prefs[Keys.SETUP_COMPLETED] ?: true,
            language = AppLanguage.fromCode(prefs[Keys.LANGUAGE]),
            themeMode = ThemeMode.fromKey(prefs[Keys.THEME_MODE]),
            ttsAutoSpeak = prefs[Keys.TTS_AUTO_SPEAK] ?: false,
            offlineOnlyMode = prefs[Keys.OFFLINE_ONLY_MODE] ?: false,
            reduceAnimations = prefs[Keys.REDUCE_ANIMATIONS] ?: false,
            geminiModel = prefs[Keys.GEMINI_MODEL]?.ifBlank { "gemini-2.5-flash" } ?: "gemini-2.5-flash",
            backupProvider = backupPreset,
            backupModel = prefs[Keys.BACKUP_MODEL]?.ifBlank { backupPreset.defaultModel } ?: backupPreset.defaultModel,
            customEndpointUrl = prefs[Keys.CUSTOM_ENDPOINT_URL]?.ifBlank { BackupProviderPreset.CUSTOM.endpointUrl }
                ?: BackupProviderPreset.CUSTOM.endpointUrl,
            activeBrain = ActiveBrainPreference.fromKey(prefs[Keys.ACTIVE_BRAIN]),
            voiceProvider = voicePreset,
            voiceEndpointUrl = prefs[Keys.VOICE_ENDPOINT_URL]?.ifBlank { VoiceProviderPreset.OPENAI_COMPATIBLE.endpointUrl }
                ?: VoiceProviderPreset.OPENAI_COMPATIBLE.endpointUrl,
            elevenLabsVoiceId = prefs[Keys.ELEVEN_VOICE_ID]?.ifBlank { "21m00Tcm4TlvDq8ikWAM" }
                ?: "21m00Tcm4TlvDq8ikWAM",
            imageGenProvider = imagePreset,
            imageGenModel = prefs[Keys.IMAGE_GEN_MODEL]?.ifBlank { imagePreset.defaultModel } ?: imagePreset.defaultModel,
            imageGenEndpointUrl = prefs[Keys.IMAGE_GEN_ENDPOINT_URL]?.ifBlank { ImageGenPreset.CUSTOM_IMAGE.endpointUrl }
                ?: ImageGenPreset.CUSTOM_IMAGE.endpointUrl,
            mcpServerUrl = prefs[Keys.MCP_SERVER_URL].orEmpty()
        )
    }

    suspend fun getSnapshot(): AppSettings = settingsFlow.first()

    suspend fun setSetupCompleted(completed: Boolean) {
        context.jarvisDataStore.edit { it[Keys.SETUP_COMPLETED] = completed }
    }

    suspend fun setLanguage(language: AppLanguage) {
        context.jarvisDataStore.edit { it[Keys.LANGUAGE] = language.code }
    }

    suspend fun setThemeMode(themeMode: ThemeMode) {
        context.jarvisDataStore.edit { it[Keys.THEME_MODE] = themeMode.key }
    }

    suspend fun setTtsAutoSpeak(enabled: Boolean) {
        context.jarvisDataStore.edit { it[Keys.TTS_AUTO_SPEAK] = enabled }
    }

    suspend fun setOfflineOnlyMode(enabled: Boolean) {
        context.jarvisDataStore.edit { it[Keys.OFFLINE_ONLY_MODE] = enabled }
    }

    suspend fun setReduceAnimations(enabled: Boolean) {
        context.jarvisDataStore.edit { it[Keys.REDUCE_ANIMATIONS] = enabled }
    }

    suspend fun setGeminiModel(model: String) {
        val clean = model.trim().ifBlank { "gemini-2.5-flash" }
        context.jarvisDataStore.edit { it[Keys.GEMINI_MODEL] = clean }
    }

    suspend fun setBackupProvider(preset: BackupProviderPreset) {
        context.jarvisDataStore.edit {
            it[Keys.BACKUP_PROVIDER] = preset.key
            it[Keys.BACKUP_MODEL] = preset.defaultModel
        }
    }

    suspend fun setBackupModel(model: String) {
        context.jarvisDataStore.edit { it[Keys.BACKUP_MODEL] = model.trim() }
    }

    suspend fun setCustomEndpointUrl(url: String) {
        context.jarvisDataStore.edit { it[Keys.CUSTOM_ENDPOINT_URL] = url.trim() }
    }

    suspend fun setActiveBrain(brain: ActiveBrainPreference) {
        context.jarvisDataStore.edit { it[Keys.ACTIVE_BRAIN] = brain.key }
    }

    suspend fun setVoiceProvider(preset: VoiceProviderPreset) {
        context.jarvisDataStore.edit { it[Keys.VOICE_PROVIDER] = preset.key }
    }

    suspend fun setVoiceEndpointUrl(url: String) {
        context.jarvisDataStore.edit { it[Keys.VOICE_ENDPOINT_URL] = url.trim() }
    }

    suspend fun setElevenLabsVoiceId(voiceId: String) {
        val clean = voiceId.trim().ifBlank { "21m00Tcm4TlvDq8ikWAM" }
        context.jarvisDataStore.edit { it[Keys.ELEVEN_VOICE_ID] = clean }
    }

    suspend fun setImageGenProvider(preset: ImageGenPreset) {
        context.jarvisDataStore.edit {
            it[Keys.IMAGE_GEN_PROVIDER] = preset.key
            it[Keys.IMAGE_GEN_MODEL] = preset.defaultModel
        }
    }

    suspend fun setImageGenModel(model: String) {
        context.jarvisDataStore.edit { it[Keys.IMAGE_GEN_MODEL] = model.trim() }
    }

    suspend fun setImageGenEndpointUrl(url: String) {
        context.jarvisDataStore.edit { it[Keys.IMAGE_GEN_ENDPOINT_URL] = url.trim() }
    }

    suspend fun setMcpServerUrl(url: String) {
        context.jarvisDataStore.edit { it[Keys.MCP_SERVER_URL] = url.trim() }
    }
}
