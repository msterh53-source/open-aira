# AIRA — Personal AI Assistant & Multi-Agent (Android 8.1+, Kotlin + Compose)

- **Application ID:** `com.personal.jarvis` (preserved across updates)
- **minSdk:** 27 (Android 8.1 Oreo) · **targetSdk / compileSdk:** 36
- **Primary Language:** Urdu (Pakistan) with full RTL layout + English switcher (`values` / `values-ur` + `values-en`)
- **UI Style:** Clean, login-free ChatGPT-style interface + Dashboard & Activity Logs + low-RAM Reduce Animations mode

---

## Implemented Architecture (All 3 Phases)

### 1. Multi-Agent Coordinator, ReAct Tools & Free No-Key Mode
- **Free No-Key Mode (`OfflineCommandEngine`, `WebSearchService`):** Works out-of-the-box without pasting any paid API key:
  - Local time & date, battery & charging check
  - Long-term Memory save/search (`Room v4`)
  - Local Reminders with high-priority notification channel + `"Mark Done"` action
  - Pinned SAF folders & scheduled background task inspection
  - Live free web lookup via **DuckDuckGo Instant Answer + Wikipedia OpenSearch**
  - On-device **Speech Input** (Mic) and **Android TTS** (Voice output)
- **Full AI Brain & Multi-Agent Coordinator (`AgentCoordinator`, `JarvisAgentEngine`):**
  - When a user pastes a Gemini, Groq, OpenAI, OpenRouter, or Custom OpenAI-compatible URL (DeepSeek / GLM / Qwen / Ollama) key in Settings, requests route across specialized roles (Personal, Research, Coding, Web & MCP, Task Manager, Vision & Image, HR & Sales).
  - ReAct tool loop supports `get_device_status`, `web_search`, `save_memory`, `search_memory`, `create_reminder`, `list_reminders`, `send_notification`, `save_skill`, `list_skills`, `list_workspace_files`, `read_workspace_file`, `schedule_background_task`, `generate_image`, and `mcp_call`.

### 2. Safe File Manager (SAF) & Generated Images (`SafeFileManager`, `FilesScreen`)
- Play-compliant **Storage Access Framework (`OpenDocumentTree`)** — no broad storage permissions (`READ_EXTERNAL_STORAGE` / `MANAGE_EXTERNAL_STORAGE` never requested).
- Pin/unpin folders, browse subdirectories, preview text files, send file content to AIRA chat, create/rename/delete text documents, and browse/share/delete AI-generated images.

### 3. Background Automations (`AiraWorker`, `BackgroundTaskScheduler`, `AutomationsScreen`)
- Persistent **Jetpack WorkManager** periodic & on-demand tasks (`DAILY_BRIEFING`, `REMINDER_DIGEST`, `AI_TOPIC_CHECK`).
- Automatically rescheduled on app start and device reboot (`BootReceiver`), logging runs to Room `activity_logs` and delivering notifications.

### 4. API Keys, MCP & Data Privacy (`ApiKeyStore`, `SettingsScreen`, `PrivacyScreen`)
- Keys encrypted locally via **Android Keystore AES-256-GCM** (`ApiKeyStore`).
- Supports Google Gemini, Groq/OpenAI/OpenRouter/Custom URL, Tavily Search (with free DDG/Wiki fallback), ElevenLabs/OpenAI-TTS/System TTS, Gemini Imagen/OpenAI/Custom Image Gen, and remote HTTP/SSE **MCP servers**.
- `SKILL.md` YAML frontmatter import/export (sanitized against tool-tag injection) and full JSON memory/backup export.

---

## Building & Testing

```bash
# Build Debug APK
./gradlew :app:assembleDebug

# Run JVM Unit Tests
./gradlew :app:testDebugUnitTest \
  --tests com.example.PromptBuilderTest \
  --tests com.example.ActionParserTest \
  --tests com.example.ErrorMessagesTest \
  --tests com.example.ReminderTimeTest \
  --tests com.example.DataExportTest \
  --tests com.example.JarvisAgentTest \
  --tests com.example.Phase2Tests \
  --tests com.example.Phase3Tests \
  --tests com.example.ExampleUnitTest
```

- **Debug APK Output:** `app/build/outputs/apk/debug/app-debug.apk`
- **Release Signing Note:** Release builds (`assembleRelease`) read `KEYSTORE_PATH`, `STORE_PASSWORD`, `KEY_ALIAS`, and `KEY_PASSWORD` environment variables configured in the signing pipeline. Without a private release keystore, distribute/test with `app-debug.apk`.
