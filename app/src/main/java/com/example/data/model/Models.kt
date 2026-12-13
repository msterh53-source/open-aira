package com.example.data.model

enum class AppLanguage(val code: String, val tag: String) {
    URDU("ur", "ur-PK"),
    ENGLISH("en", "en"),
    HINDI("hi", "hi-IN");

    companion object {
        fun fromCode(code: String?): AppLanguage =
            entries.firstOrNull { it.code == code } ?: URDU
    }
}

enum class ThemeMode(val key: String) {
    SYSTEM("system"),
    DARK("dark"),
    LIGHT("light");

    companion object {
        fun fromKey(key: String?): ThemeMode =
            entries.firstOrNull { it.key == key } ?: SYSTEM
    }
}

enum class BackupProviderPreset(
    val key: String,
    val displayName: String,
    val endpointUrl: String,
    val defaultModel: String
) {
    GROQ(
        key = "groq",
        displayName = "Groq",
        endpointUrl = "https://api.groq.com/openai/v1/chat/completions",
        defaultModel = "llama-3.3-70b-versatile"
    ),
    OPENAI(
        key = "openai",
        displayName = "OpenAI",
        endpointUrl = "https://api.openai.com/v1/chat/completions",
        defaultModel = "gpt-4o-mini"
    ),
    OPENROUTER(
        key = "openrouter",
        displayName = "OpenRouter",
        endpointUrl = "https://openrouter.ai/api/v1/chat/completions",
        defaultModel = "google/gemini-2.0-flash-001"
    ),
    CUSTOM(
        key = "custom",
        displayName = "Custom URL",
        endpointUrl = "https://api.deepseek.com/v1/chat/completions",
        defaultModel = "deepseek-chat"
    );

    companion object {
        fun fromKey(key: String?): BackupProviderPreset =
            entries.firstOrNull { it.key == key } ?: GROQ
    }
}

enum class ActiveBrainPreference(val key: String) {
    AUTO("auto"),
    GEMINI_ONLY("gemini"),
    BACKUP_ONLY("backup");

    companion object {
        fun fromKey(key: String?): ActiveBrainPreference =
            entries.firstOrNull { it.key == key } ?: AUTO
    }
}

enum class ImageGenPreset(
    val key: String,
    val displayName: String,
    val endpointUrl: String,
    val defaultModel: String
) {
    GEMINI_IMAGEN(
        key = "gemini_imagen",
        displayName = "Gemini Imagen",
        endpointUrl = "https://generativelanguage.googleapis.com/v1beta",
        defaultModel = "imagen-3.0-generate-002"
    ),
    OPENAI_IMAGES(
        key = "openai_images",
        displayName = "OpenAI",
        endpointUrl = "https://api.openai.com/v1/images/generations",
        defaultModel = "gpt-image-1"
    ),
    CUSTOM_IMAGE(
        key = "custom_image",
        displayName = "Custom URL",
        endpointUrl = "https://api.together.xyz/v1/images/generations",
        defaultModel = "black-forest-labs/FLUX.1-schnell-Free"
    );

    companion object {
        fun fromKey(key: String?): ImageGenPreset =
            entries.firstOrNull { it.key == key } ?: GEMINI_IMAGEN
    }
}

enum class VoiceProviderPreset(
    val key: String,
    val displayName: String,
    val endpointUrl: String
) {
    ELEVENLABS(
        key = "elevenlabs",
        displayName = "ElevenLabs",
        endpointUrl = "https://api.elevenlabs.io/v1/text-to-speech"
    ),
    OPENAI_COMPATIBLE(
        key = "openai_tts",
        displayName = "OpenAI / Custom URL",
        endpointUrl = "https://api.openai.com/v1/audio/speech"
    ),
    SYSTEM_FREE(
        key = "system_free",
        displayName = "Phone Free TTS",
        endpointUrl = ""
    );

    companion object {
        fun fromKey(key: String?): VoiceProviderPreset =
            entries.firstOrNull { it.key == key } ?: ELEVENLABS
    }
}

data class AppSettings(
    val setupCompleted: Boolean = true,
    val language: AppLanguage = AppLanguage.URDU,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val ttsAutoSpeak: Boolean = false,
    val offlineOnlyMode: Boolean = false,
    val reduceAnimations: Boolean = false,
    val geminiModel: String = "gemini-2.5-flash",
    val backupProvider: BackupProviderPreset = BackupProviderPreset.GROQ,
    val backupModel: String = BackupProviderPreset.GROQ.defaultModel,
    val customEndpointUrl: String = BackupProviderPreset.CUSTOM.endpointUrl,
    val activeBrain: ActiveBrainPreference = ActiveBrainPreference.AUTO,
    val voiceProvider: VoiceProviderPreset = VoiceProviderPreset.ELEVENLABS,
    val voiceEndpointUrl: String = VoiceProviderPreset.OPENAI_COMPATIBLE.endpointUrl,
    val elevenLabsVoiceId: String = "21m00Tcm4TlvDq8ikWAM",
    val imageGenProvider: ImageGenPreset = ImageGenPreset.GEMINI_IMAGEN,
    val imageGenModel: String = ImageGenPreset.GEMINI_IMAGEN.defaultModel,
    val imageGenEndpointUrl: String = ImageGenPreset.CUSTOM_IMAGE.endpointUrl,
    val mcpServerUrl: String = ""
) {
    fun resolvedBackupEndpoint(): String =
        if (backupProvider == BackupProviderPreset.CUSTOM) {
            customEndpointUrl.trim().ifBlank { BackupProviderPreset.CUSTOM.endpointUrl }
        } else {
            backupProvider.endpointUrl
        }

    fun resolvedImageGenEndpoint(): String =
        if (imageGenProvider == ImageGenPreset.CUSTOM_IMAGE) {
            imageGenEndpointUrl.trim().ifBlank { ImageGenPreset.CUSTOM_IMAGE.endpointUrl }
        } else {
            imageGenProvider.endpointUrl
        }

    fun resolvedVoiceEndpoint(): String =
        if (voiceProvider == VoiceProviderPreset.OPENAI_COMPATIBLE) {
            voiceEndpointUrl.trim().ifBlank { VoiceProviderPreset.OPENAI_COMPATIBLE.endpointUrl }
        } else {
            voiceProvider.endpointUrl
        }
}

data class McpToolInfo(
    val name: String,
    val description: String
)

data class ActivityLogItem(
    val id: Long = 0,
    val timestampMillis: Long = System.currentTimeMillis(),
    val agentName: String,
    val actionName: String,
    val status: String,
    val details: String
)

enum class MessageRole(val key: String) {
    USER("user"),
    ASSISTANT("assistant"),
    SYSTEM("system");

    companion object {
        fun fromKey(key: String?): MessageRole =
            entries.firstOrNull { it.key == key } ?: ASSISTANT
    }
}

enum class SafeActionType(val wireName: String) {
    WEB_SEARCH("web_search"),
    OPEN_URL("open_url"),
    YOUTUBE_SEARCH("youtube_search"),
    MAPS_SEARCH("maps_search"),
    SAVE_NOTE("save_note"),
    CREATE_REMINDER("create_reminder"),
    LIST_REMINDERS("list_reminders"),
    OPEN_SETTINGS("open_settings"),
    DIAL_NUMBER("dial_number"),
    SEND_SMS("send_sms"),
    OPEN_WHATSAPP("open_whatsapp"),
    SET_CLOCK_ALARM("set_clock_alarm"),
    SET_TIMER("set_timer"),
    TOGGLE_FLASHLIGHT("toggle_flashlight"),
    OPEN_APP("open_app"),
    OPEN_SYSTEM_PANEL("open_system_panel"),
    SHARE_TEXT("share_text");

    companion object {
        fun fromWireName(name: String?): SafeActionType? =
            entries.firstOrNull { it.wireName.equals(name?.trim(), ignoreCase = true) }
    }
}

data class ParsedAction(
    val type: SafeActionType,
    val label: String,
    val payload: String,
    val triggerAtMillis: Long? = null
)

data class ChatMessage(
    val id: Long = 0,
    val role: MessageRole,
    val text: String,
    val timestampMillis: Long = System.currentTimeMillis(),
    val hasImage: Boolean = false,
    val generatedImagePath: String? = null,
    val isError: Boolean = false,
    val isNotConfiguredError: Boolean = false,
    val errorDetails: String? = null,
    val actionChips: List<ParsedAction> = emptyList()
)

data class MemoryItem(
    val id: Long = 0,
    val title: String,
    val content: String,
    val category: String = "General",
    val updatedAtMillis: Long = System.currentTimeMillis()
)

data class Skill(
    val id: Long = 0,
    val name: String,
    val description: String,
    val instructions: String,
    val actionType: SafeActionType? = null,
    val isEnabled: Boolean = true,
    val isBuiltIn: Boolean = false,
    val updatedAtMillis: Long = System.currentTimeMillis()
)

data class Reminder(
    val id: Long = 0,
    val title: String,
    val notes: String = "",
    val triggerAtMillis: Long,
    val isCompleted: Boolean = false,
    val createdAtMillis: Long = System.currentTimeMillis()
)

data class SafeFolderItem(
    val id: Long = 0,
    val treeUri: String,
    val displayName: String,
    val addedAtMillis: Long = System.currentTimeMillis()
)

data class WorkspaceFileItem(
    val documentUri: String,
    val name: String,
    val mimeType: String,
    val isDirectory: Boolean,
    val sizeBytes: Long,
    val lastModifiedMillis: Long
)

data class GeneratedImageFile(
    val filePath: String,
    val name: String,
    val sizeBytes: Long,
    val lastModifiedMillis: Long
)

enum class BackgroundTaskType(val wireName: String) {
    DAILY_BRIEFING("daily_briefing"),
    REMINDER_DIGEST("reminder_digest"),
    AI_TOPIC_CHECK("ai_topic_check");

    companion object {
        fun fromWireName(raw: String?): BackgroundTaskType =
            entries.firstOrNull { it.wireName.equals(raw?.trim(), ignoreCase = true) } ?: DAILY_BRIEFING
    }
}

data class BackgroundTaskItem(
    val id: Long = 0,
    val title: String,
    val taskType: BackgroundTaskType = BackgroundTaskType.DAILY_BRIEFING,
    val promptOrTopic: String = "",
    val intervalMinutes: Long = 1440L,
    val isEnabled: Boolean = true,
    val requiresNetwork: Boolean = false,
    val lastRunAtMillis: Long? = null,
    val lastRunStatus: String = "NEVER",
    val lastRunSummary: String = "",
    val createdAtMillis: Long = System.currentTimeMillis()
)
