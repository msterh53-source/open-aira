package com.example.ai

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import com.example.data.model.AppLanguage
import com.example.data.model.MemoryItem
import com.example.data.model.ParsedAction
import com.example.data.model.Reminder
import com.example.data.model.SafeActionType
import com.example.data.repo.ActivityLogRepository
import com.example.data.repo.BackgroundTaskRepository
import com.example.data.repo.MemoryRepository
import com.example.data.repo.ReminderRepository
import com.example.data.repo.SafeFolderRepository
import com.example.data.repo.SkillRepository
import com.example.reminders.ReminderScheduler
import com.example.reminders.ReminderTime
import com.example.skills.ActionParser
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class OfflineCommandResult(
    val handled: Boolean,
    val reply: String,
    val actionChips: List<ParsedAction> = emptyList()
)

class OfflineCommandEngine(
    private val context: Context,
    private val memoryRepository: MemoryRepository,
    private val skillRepository: SkillRepository,
    private val reminderRepository: ReminderRepository,
    private val reminderScheduler: ReminderScheduler,
    private val activityLogRepository: ActivityLogRepository,
    private val safeFolderRepository: SafeFolderRepository? = null,
    private val backgroundTaskRepository: BackgroundTaskRepository? = null
) {
    suspend fun tryHandle(
        prompt: String,
        language: AppLanguage,
        isNetworkOffline: Boolean
    ): OfflineCommandResult {
        tryLocalCommandOnly(prompt, language)?.let { return it }

        val clean = prompt.trim()
        val reason = if (isNetworkOffline) {
            if (language == AppLanguage.URDU) "انٹرنیٹ بند ہے" else "device is offline"
        } else {
            if (language == AppLanguage.URDU) "آف لائن موڈ آن ہے" else "Offline-Only Mode is enabled"
        }
        activityLogRepository.log("Personal Assistant", "offline_fallback", "OFFLINE", clean.take(80))
        val fallbackReply = if (language == AppLanguage.URDU) {
            "اس وقت $reason، اس لیے آن لائن AI جواب یا ویب سرچ دستیاب نہیں۔\n\nآپ ابھی بغیر انٹرنیٹ یہ کام کروا سکتے ہیں:\n• وقت اور تاریخ پوچھیں (مثلاً: \"وقت کیا ہوا ہے؟\")\n• بیٹری چیک کریں (\"بیٹری کتنی ہے؟\")\n• یادداشت محفوظ/تلاش کریں (\"یاد رکھو کل میٹنگ ہے\")\n• یاد دہانی لگائیں (\"10 منٹ کی یاد دہانی\")\n• پن فولڈرز یا آٹومیشن دیکھیں"
        } else {
            "Online AI is unavailable because $reason.\n\nOffline commands you can use right now:\n• Ask time & date\n• Check battery status\n• Save or search Memory (\"remember ...\")\n• Set quick reminders (\"remind me in 10 min\")\n• Check pinned folders or background automations"
        }
        return OfflineCommandResult(
            handled = true,
            reply = fallbackReply,
            actionChips = ActionParser.inferLocalActionsFromPrompt(clean, language)
        )
    }

    suspend fun tryLocalCommandOnly(
        prompt: String,
        language: AppLanguage
    ): OfflineCommandResult? {
        val clean = prompt.trim()
        val lower = clean.lowercase()
        val replyInUrdu = language == AppLanguage.URDU ||
            containsUrduScript(clean) ||
            looksLikeRomanUrdu(lower)
        if (clean.isEmpty()) {
            return OfflineCommandResult(
                handled = true,
                reply = if (replyInUrdu) {
                    "AIRA تیار ہے۔ آپ اردو یا انگلش میں بول کر یا لکھ کر بات کر سکتے ہیں — وقت، بیٹری، آج کا پلان، یادداشت یا یاد دہانی پوچھیں۔"
                } else {
                    "AIRA local mode is ready. Ask for time, battery, daily plan, memory, or a reminder."
                }
            )
        }

        // 0. Daily Plan / Today's Schedule (must run before generic Time/Date check)
        if (lower.contains("plan") || lower.contains("aaj ka din") || lower.contains("schedule my day") ||
            clean.contains("پلان") || clean.contains("منصوبہ") || clean.contains("آج کا کام")
        ) {
            val nowFormatted = SimpleDateFormat("EEEE, dd MMM yyyy — hh:mm a", Locale.ENGLISH).format(Date())
            val pending = reminderRepository.getAll().filter { !it.isCompleted }.take(5)
            val memories = memoryRepository.getAll().take(3)
            activityLogRepository.log("Personal Assistant", "offline_daily_plan", "SUCCESS", "${pending.size} reminders")
            val msg = buildString {
                if (replyInUrdu) {
                    appendLine("آج کا پلان ($nowFormatted):")
                    appendLine()
                    if (pending.isNotEmpty()) {
                        appendLine("آپ کی آنے والی یاد دہانیاں:")
                        pending.forEach { appendLine("• ${it.title} (${ReminderTime.formatDateTime(it.triggerAtMillis)})") }
                        appendLine()
                    } else {
                        appendLine("• ابھی کوئی زیرِ التوا یاد دہانی نہیں ہے۔")
                    }
                    if (memories.isNotEmpty()) {
                        appendLine("اہم محفوظ نوٹس:")
                        memories.forEach { appendLine("• ${it.title}: ${it.content.take(70)}") }
                        appendLine()
                    }
                    append("تجویز: صبح اہم ترین کام مکمل کریں، دوپہر کو فالو اپ میسجز دیکھیں، اور شام میں کل کے کاموں کی یاد دہانی سیٹ کر لیں۔")
                } else {
                    appendLine("Today's Plan ($nowFormatted):")
                    appendLine()
                    if (pending.isNotEmpty()) {
                        appendLine("Upcoming reminders:")
                        pending.forEach { appendLine("• ${it.title} (${ReminderTime.formatDateTime(it.triggerAtMillis)})") }
                        appendLine()
                    } else {
                        appendLine("• No pending reminders scheduled yet.")
                    }
                    if (memories.isNotEmpty()) {
                        appendLine("Pinned notes:")
                        memories.forEach { appendLine("• ${it.title}: ${it.content.take(70)}") }
                        appendLine()
                    }
                    append("Suggested flow: Tackle your top priority first, clear messages midday, and set tomorrow's reminder in the evening.")
                }
            }.trim()
            return OfflineCommandResult(
                handled = true,
                reply = msg,
                actionChips = listOf(
                    ParsedAction(
                        SafeActionType.CREATE_REMINDER,
                        ActionParser.defaultLabel(SafeActionType.CREATE_REMINDER, if (replyInUrdu) AppLanguage.URDU else language),
                        ""
                    )
                )
            )
        }

        // 1. Time / Date
        if (lower.contains("time") || lower.contains("date") || lower.contains("today") ||
            lower.contains("waqt") || lower.contains("tareekh") || lower.contains("aaj ki") ||
            clean.contains("وقت") || clean.contains("ٹائم") || clean.contains("تاریخ") || clean.contains("آج کا دن")
        ) {
            val now = Date()
            val formatted = SimpleDateFormat("EEEE, dd MMM yyyy — hh:mm a", Locale.ENGLISH).format(now)
            activityLogRepository.log("Personal Assistant", "offline_time_date", "SUCCESS", formatted)
            val msg = if (replyInUrdu) {
                "موجودہ مقامی وقت اور تاریخ:\n$formatted"
            } else {
                "Current local date & time:\n$formatted"
            }
            return OfflineCommandResult(handled = true, reply = msg)
        }

        // 2. Battery / Device Status
        if (lower.contains("battery") || lower.contains("charge") || lower.contains("status") ||
            lower.contains("phone status") ||
            clean.contains("بیٹری") || clean.contains("چارج") || clean.contains("فون اسٹیٹس")
        ) {
            val status = readLocalBatteryText(if (replyInUrdu) AppLanguage.URDU else language)
            activityLogRepository.log("Personal Assistant", "offline_device_status", "SUCCESS", status)
            return OfflineCommandResult(handled = true, reply = status)
        }

        // 3. Save Note / Memory locally
        val savePrefixes = listOf(
            "یاد رکھو", "محفوظ کرو", "نوٹ رکھو", "نوٹ:",
            "yaad rakho", "mehfooz karo", "note karo",
            "save note", "remember "
        )
        val body = stripCommandPrefix(clean, savePrefixes)
        if (!body.isNullOrEmpty()) {
            val id = memoryRepository.save(
                MemoryItem(
                    title = body.take(36),
                    content = body,
                    category = "Offline Note"
                )
            )
            activityLogRepository.log("Personal Assistant", "offline_save_memory", "SUCCESS", "Memory #$id saved")
            val msg = if (replyInUrdu) {
                "تصدیق شدہ ✓ — یہ بات لوکل یادداشت (#$id) میں محفوظ کر دی گئی ہے:\n\"$body\""
            } else {
                "Verified ✓ — Saved to local Memory (#$id):\n\"$body\""
            }
            return OfflineCommandResult(handled = true, reply = msg)
        }

        // 4. List or Search Memory
        if (lower.contains("memory") || lower.contains("notes") || lower.contains("yaaddasht") ||
            clean.contains("یادداشت") || clean.contains("نوٹس")
        ) {
            val all = memoryRepository.getAll()
            val queryTokens = clean.split(" ").filter { it.length >= 3 }
            val matches = all.filter { m ->
                queryTokens.any { tok ->
                    m.title.contains(tok, ignoreCase = true) || m.content.contains(tok, ignoreCase = true)
                }
            }.ifEmpty { all }.take(6)

            activityLogRepository.log("Personal Assistant", "offline_search_memory", "SUCCESS", "Found ${matches.size} items")
            val msg = if (matches.isEmpty()) {
                if (replyInUrdu) "ابھی کوئی لوکل یادداشت محفوظ نہیں ہے۔"
                else "No local memories saved yet."
            } else {
                val header = if (replyInUrdu) "لوکل یادداشت سے نتائج:" else "Local Memory results:"
                "$header\n" + matches.joinToString("\n") { "• ${it.title}: ${it.content}" }
            }
            return OfflineCommandResult(handled = true, reply = msg)
        }

        // 5. Create quick reminder offline (e.g. "5 منٹ کی یاد دہانی" or "remind me in 10 min")
        if (lower.contains("remind") || lower.contains("yaad dila") || lower.contains("yaad dehani") ||
            lower.contains("alarm laga") || clean.contains("یاد دہانی") || clean.contains("یاد دل")
        ) {
            val minsMatch = Regex("(\\d{1,3})").find(clean)
            val mins = minsMatch?.groupValues?.get(1)?.toLongOrNull()?.coerceIn(1L, 1440L)
            if (mins != null) {
                val triggerAt = System.currentTimeMillis() + mins * 60_000L
                val id = reminderRepository.save(
                    Reminder(
                        title = clean.take(60),
                        notes = if (replyInUrdu) "آف لائن کمانڈ" else "Offline command",
                        triggerAtMillis = triggerAt
                    )
                )
                reminderScheduler.schedule(
                    Reminder(id = id, title = clean.take(60), notes = "", triggerAtMillis = triggerAt)
                )
                val formatted = ReminderTime.formatDateTime(triggerAt)
                activityLogRepository.log("Task Manager", "offline_create_reminder", "SUCCESS", "Reminder #$id @ $formatted")
                val msg = if (replyInUrdu) {
                    "تصدیق شدہ ✓ — $mins منٹ بعد ($formatted) کے لیے یاد دہانی (#$id) سیٹ کر دی گئی ہے۔"
                } else {
                    "Verified ✓ — Reminder (#$id) scheduled in $mins min ($formatted)."
                }
                val actionLang = if (replyInUrdu) AppLanguage.URDU else language
                return OfflineCommandResult(
                    handled = true,
                    reply = msg,
                    actionChips = listOf(
                        ParsedAction(
                            SafeActionType.LIST_REMINDERS,
                            ActionParser.defaultLabel(SafeActionType.LIST_REMINDERS, actionLang),
                            ""
                        )
                    )
                )
            } else {
                val pending = reminderRepository.getAll().filter { !it.isCompleted }.take(6)
                activityLogRepository.log("Task Manager", "offline_list_reminders", "SUCCESS", "Listed ${pending.size}")
                val msg = if (pending.isEmpty()) {
                    if (replyInUrdu) "کوئی آنے والی یاد دہانی نہیں ہے۔ نیچے بٹن سے نئی یاد دہانی بنائیں۔"
                    else "No upcoming reminders. Tap below to create one."
                } else {
                    val hdr = if (replyInUrdu) "آنے والی یاد دہانیاں:" else "Upcoming reminders:"
                    "$hdr\n" + pending.joinToString("\n") { "• ${it.title} (${ReminderTime.formatDateTime(it.triggerAtMillis)})" }
                }
                val actionLang = if (replyInUrdu) AppLanguage.URDU else language
                return OfflineCommandResult(
                    handled = true,
                    reply = msg,
                    actionChips = listOf(
                        ParsedAction(
                            SafeActionType.CREATE_REMINDER,
                            ActionParser.defaultLabel(SafeActionType.CREATE_REMINDER, actionLang),
                            clean
                        )
                    )
                )
            }
        }

        // 6. List Skills offline
        if (lower.contains("skill") || clean.contains("اسکل")) {
            val skills = skillRepository.getAll()
            activityLogRepository.log("Personal Assistant", "offline_list_skills", "SUCCESS", "${skills.size} skills")
            val msg = if (skills.isEmpty()) {
                if (replyInUrdu) "کوئی اسکل محفوظ نہیں۔" else "No skills saved."
            } else {
                val hdr = if (replyInUrdu) "محفوظ اسکلز:" else "Saved skills:"
                "$hdr\n" + skills.joinToString("\n") { "• ${it.name} (${if (it.isEnabled) "ON" else "OFF"})" }
            }
            return OfflineCommandResult(handled = true, reply = msg)
        }

        // 7. Pinned Folders / Safe Files status
        if (safeFolderRepository != null &&
            (lower.contains("file") || lower.contains("folder") ||
                clean.contains("فائل") || clean.contains("فولڈر"))
        ) {
            val folders = safeFolderRepository.getAll()
            activityLogRepository.log("Safe Files", "offline_list_folders", "SUCCESS", "${folders.size} pinned")
            val msg = if (folders.isEmpty()) {
                if (replyInUrdu) {
                    "ابھی کوئی فولڈر پن نہیں ہے۔ بائیں مینو سے \"محفوظ فائلز\" کھول کر فولڈر منتخب کریں۔"
                } else {
                    "No folders are pinned yet. Open Safe Files from the menu to pick a folder."
                }
            } else {
                val hdr = if (replyInUrdu) "پن کیے گئے محفوظ فولڈرز:" else "Pinned safe folders:"
                "$hdr\n" + folders.joinToString("\n") { "• ${it.displayName}" }
            }
            return OfflineCommandResult(handled = true, reply = msg)
        }

        // 8. Background Automations status
        if (backgroundTaskRepository != null &&
            (lower.contains("automation") || lower.contains("schedule") || lower.contains("worker") ||
                clean.contains("آٹومیشن") || clean.contains("شیڈول") || clean.contains("پس منظر"))
        ) {
            val tasks = backgroundTaskRepository.getAll()
            activityLogRepository.log("Background Worker", "offline_list_tasks", "SUCCESS", "${tasks.size} tasks")
            val msg = if (tasks.isEmpty()) {
                if (replyInUrdu) {
                    "ابھی کوئی پس منظر آٹومیشن شیڈول نہیں ہے۔ مینو میں \"آٹومیشن\" کھول کر نیا ٹاسک شامل کریں۔"
                } else {
                    "No background automations scheduled yet. Open Automations from the menu to create one."
                }
            } else {
                val hdr = if (replyInUrdu) "شیڈول کردہ پس منظر ٹاسکس:" else "Scheduled background tasks:"
                "$hdr\n" + tasks.joinToString("\n") {
                    "• ${it.title} (${if (it.isEnabled) "ON" else "OFF"} · ${it.intervalMinutes}m)"
                }
            }
            return OfflineCommandResult(handled = true, reply = msg)
        }

        // 9. Conversational Urdu / Roman Urdu small talk & voice chat prompt
        val smallTalkMatch = listOf(
            "kya haal", "kaise ho", "kesy ho", "theek ho", "tum kaun", "aap kaun", "who are you",
            "urdu mein baat", "urdu me baat", "urdu bol", "baat karo",
            "کیسے ہو", "کیسی ہو", "کیسے ہیں", "کیا حال", "ٹھیک ہو", "تم کون", "آپ کون",
            "اردو میں بات", "بات کرو", "کی حال"
        ).any { lower.contains(it) || clean.contains(it) }
        if (smallTalkMatch) {
            val msg = if (replyInUrdu) {
                "میں بالکل ٹھیک ہوں، شکریہ! میں AIRA ہوں — آپ کی ذاتی اسسٹنٹ۔ جی ہاں، آپ مجھ سے اردو میں بول کر یا لکھ کر بات کر سکتے ہیں۔ نیچے وائس چیٹ بٹن دبائیں، اردو بولیں، اور میں آواز میں جواب دوں گی۔ مکمل AI گفتگو کے لیے سیٹنگز میں مفت Gemini یا Groq API Key بھی لگا سکتے ہیں۔"
            } else {
                "I'm doing great, thanks for asking! I'm AIRA, your personal assistant. You can talk to me in English or Urdu—tap the Voice Chat button in the composer for hands-free two-way voice conversation."
            }
            return OfflineCommandResult(handled = true, reply = msg)
        }

        // 10. Greetings / capability help
        val greetingSet = setOf(
            "hi", "hello", "hey", "salam", "assalam", "assalamu alaikum", "aoa", "help",
            "سلام", "السلام علیکم", "ہیلو", "مدد", "آداب"
        )
        if (greetingSet.any { lower == it || clean == it || lower.startsWith("$it ") || clean.startsWith("$it ") }) {
            val msg = if (replyInUrdu) {
                "وعلیکم السلام! میں AIRA ہوں۔ آپ مجھ سے اردو میں بول کر یا لکھ کر یہ کام لے سکتے ہیں:\n• آج کا پلان، وقت، تاریخ اور بیٹری چیک کریں\n• یادداشت محفوظ/تلاش کریں (\"یاد رکھو ...\")\n• الارم یاد دہانیاں لگائیں (\"5 منٹ کی یاد دہانی\")\n• وائس چیٹ بٹن سے دوطرفہ اردو وائس گفتگو کریں\n• انٹرنیٹ پر مفت ویب سرچ (DuckDuckGo / Wikipedia)\n• مکمل AI گفتگو اور تصویر سمجھنے کے لیے سیٹنگز میں مفت Gemini یا Groq API Key پیسٹ کریں۔"
            } else {
                "Hello! I am AIRA. Right now you can use these free tools without any API key:\n• Daily plan, local time, date & battery status\n• Save & search Memories (\"remember ...\")\n• Schedule reminders (\"remind me in 5 min\")\n• Two-way Voice Chat (Urdu & English) & speech output\n• Free web search via DuckDuckGo / Wikipedia\n• Paste a free Gemini or Groq key in Settings anytime for full AI chat & vision."
            }
            return OfflineCommandResult(handled = true, reply = msg)
        }

        return null
    }

    private fun readLocalBatteryText(language: AppLanguage): String {
        val batteryIntent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = batteryIntent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = batteryIntent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val pct = if (level >= 0 && scale > 0) (level * 100) / scale else -1
        val status = batteryIntent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val charging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
            status == BatteryManager.BATTERY_STATUS_FULL
        return if (language == AppLanguage.URDU) {
            val pctText = if (pct >= 0) "$pct%" else "نامعلوم"
            val chgText = if (charging) "چارج ہو رہا ہے" else "چارجر منسلک نہیں"
            "فون بیٹری: $pctText ($chgText)"
        } else {
            "Device Battery: ${if (pct >= 0) "$pct%" else "Unknown"} (${if (charging) "Charging" else "Not charging"})"
        }
    }

    companion object {
        private val urduScriptRegex = Regex("[\\u0600-\\u06FF]")
        private val romanUrduKeywords = listOf(
            "kya haal", "kaise ho", "kesy ho", "theek ho", "aaj ka", "yaad rakho",
            "yaad dila", "yaad dehani", "yaaddasht", "mehfooz karo", "waqt", "tareekh",
            "urdu mein", "urdu me", "baat karo", "batao", "salam", "assalam", "aoa"
        )

        fun containsUrduScript(text: String): Boolean = urduScriptRegex.containsMatchIn(text)

        fun looksLikeRomanUrdu(lowerText: String): Boolean =
            romanUrduKeywords.any { lowerText.contains(it) }

        fun stripCommandPrefix(input: String, prefixes: List<String>): String? {
            val clean = input.trim()
            val lower = clean.lowercase()
            val matched = prefixes.firstOrNull { lower.startsWith(it.lowercase()) || clean.startsWith(it) }
                ?: return null
            return clean.drop(matched.length).trim().removePrefix(":").trim()
        }

        fun cleanFreeWebQuery(rawPrompt: String): String {
            var q = rawPrompt.trim().trimEnd('؟', '?').trim()
            val leadingPhrases = listOf(
                "search for ", "search ", "google ", "look up ",
                "تلاش کریں ", "سرچ کریں ", "تلاش ", "سرچ ", "بتائیں ", "بتاؤ "
            )
            val trailingPhrases = listOf(
                " سرچ کریں", " تلاش کریں", " سرچ", " تلاش",
                " کے بارے میں بتائیں", " کے بارے میں بتاؤ", " بتائیں", " بتاؤ",
                " کیا ہے", " کون ہے", " batao", " kya hai"
            )
            for (p in leadingPhrases) {
                if (q.lowercase().startsWith(p.lowercase())) {
                    val candidate = q.drop(p.length).trim()
                    if (candidate.length >= 2) q = candidate
                    break
                }
            }
            for (p in trailingPhrases) {
                if (q.lowercase().endsWith(p.lowercase())) {
                    val candidate = q.dropLast(p.length).trim()
                    if (candidate.length >= 2) q = candidate
                    break
                }
            }
            return q.ifBlank { rawPrompt.trim() }
        }

        fun formatFreeWebReply(
            query: String,
            answer: String?,
            snippets: List<WebSearchSnippet>,
            sourceEngine: String,
            language: AppLanguage
        ): String = buildString {
            if (language == AppLanguage.URDU) {
                appendLine("مفت ویب سرچ نتائج ($sourceEngine) — \"$query\":")
            } else {
                appendLine("Free Web Search Results ($sourceEngine) — \"$query\":")
            }
            if (!answer.isNullOrBlank()) {
                appendLine()
                appendLine(answer.trim())
            }
            snippets.take(3).forEachIndexed { idx, item ->
                appendLine()
                appendLine("${idx + 1}. ${item.title}")
                if (item.content.isNotBlank() && item.content != item.title) {
                    appendLine(item.content.trim())
                }
                if (item.url.isNotBlank()) {
                    appendLine(item.url)
                }
            }
            appendLine()
            append(
                if (language == AppLanguage.URDU) {
                    "نوٹ: مکمل AI گفتگو کے لیے سیٹنگز میں مفت Gemini یا Groq API Key پیسٹ کریں۔"
                } else {
                    "Tip: Paste a free Gemini or Groq API key in Settings for full AI conversations."
                }
            )
        }.trim()

        fun formatFreeModeFallbackReply(prompt: String, language: AppLanguage): String =
            if (language == AppLanguage.URDU) {
                "اس سوال (\"${prompt.take(50)}\") کا براہِ راست خلاصہ مفت ویب سرچ میں نہیں ملا۔\n\n• نیچے \"ویب سرچ\" بٹن دبا کر Google میں کھولیں، یا\n• مکمل AI جواب، پلاننگ اور کوڈنگ کے لیے سیٹنگز میں مفت Gemini (aistudio.google.com) یا Groq کلید پیسٹ کریں۔"
            } else {
                "No instant summary matched \"${prompt.take(50)}\" in free DuckDuckGo/Wikipedia search.\n\n• Tap Search Web below to open Google in your browser, or\n• Paste a free Gemini (aistudio.google.com) or Groq key in Settings for full AI chat & planning."
            }
    }
}
