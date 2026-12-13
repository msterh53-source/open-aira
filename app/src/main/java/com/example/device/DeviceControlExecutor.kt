package com.example.device

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import com.example.data.model.ParsedAction
import com.example.data.model.SafeActionType

data class DeviceControlOutcome(
    val success: Boolean,
    val message: String,
    val openInAppUrl: String? = null,
    val fallbackToReminderText: String? = null
)

object DeviceControlExecutor {
    @Volatile
    private var flashlightOnState: Boolean = false

    fun normalizeHttpUrl(raw: String): String? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return null
        val lower = trimmed.lowercase()
        if (lower.startsWith("javascript:") || lower.startsWith("file:") || lower.startsWith("content:")) {
            return null
        }
        val candidate = if (lower.startsWith("http://") || lower.startsWith("https://")) {
            trimmed
        } else {
            "https://$trimmed"
        }
        val parsed = runCatching { Uri.parse(candidate) }.getOrNull() ?: return null
        val host = parsed.host?.trim().orEmpty()
        if (host.isEmpty() || !host.contains('.')) return null
        return candidate
    }

    fun normalizeWhatsAppDigits(rawNumber: String): String {
        val digits = rawNumber.filter { it.isDigit() }
        if (digits.isEmpty()) return ""
        return if (digits.startsWith("03") && digits.length == 11) {
            "92" + digits.drop(1)
        } else {
            digits
        }
    }

    fun parseAlarmSpec(payload: String): Triple<Int, Int, String>? {
        val match = Regex("(\\d{1,2})[:.](\\d{2})(?:\\s*(am|pm))?", RegexOption.IGNORE_CASE).find(payload)
            ?: return null
        var hour = match.groupValues[1].toIntOrNull() ?: return null
        val minute = match.groupValues[2].toIntOrNull()?.coerceIn(0, 59) ?: 0
        val amPm = match.groupValues[3].lowercase()
        if (amPm == "pm" && hour in 1..11) hour += 12
        else if (amPm == "am" && hour == 12) hour = 0
        val label = payload.substringAfter("::", "").trim().ifBlank { "AIRA Alarm" }
        return Triple(hour.coerceIn(0, 23), minute, label)
    }

    fun parseTimerSeconds(payload: String): Pair<Int, String>? {
        val lower = payload.lowercase()
        val numMatch = Regex("(\\d{1,4})").find(lower) ?: return null
        val rawNum = numMatch.groupValues[1].toIntOrNull()?.coerceAtLeast(1) ?: return null
        val seconds = when {
            lower.contains("hour") || lower.contains("hr") || lower.contains("گھنٹ") ->
                (rawNum * 3600).coerceIn(1, 86_400)
            lower.contains("sec") || lower.contains("سیکنڈ") ->
                rawNum.coerceIn(1, 86_400)
            else ->
                (rawNum * 60).coerceIn(1, 86_400)
        }
        val label = payload.substringAfter("::", "").trim().ifBlank { "AIRA Timer" }
        return seconds to label
    }

    suspend fun executeConfirmedAction(
        context: Context,
        action: ParsedAction
    ): DeviceControlOutcome {
        val outcome = when (action.type) {
            SafeActionType.WEB_SEARCH -> {
                val query = action.payload.trim()
                val url = "https://www.google.com/search?q=" + Uri.encode(query)
                launchExternal(context, Intent(Intent.ACTION_VIEW, Uri.parse(url)), "Opened Google search for \"$query\"")
            }

            SafeActionType.OPEN_URL -> {
                val url = normalizeHttpUrl(action.payload)
                if (url != null) {
                    DeviceControlOutcome(
                        success = true,
                        message = "Opening in-app browser for $url",
                        openInAppUrl = url
                    )
                } else {
                    DeviceControlOutcome(success = false, message = "Invalid web URL provided.")
                }
            }

            SafeActionType.YOUTUBE_SEARCH -> {
                val query = action.payload.trim()
                val ytIntent = Intent(Intent.ACTION_VIEW, Uri.parse("vnd.youtube://results?search_query=" + Uri.encode(query)))
                val webIntent = Intent(Intent.ACTION_VIEW, Uri.parse("https://www.youtube.com/results?search_query=" + Uri.encode(query)))
                val intent = if (ytIntent.resolveActivity(context.packageManager) != null) ytIntent else webIntent
                launchExternal(context, intent, "Opened YouTube search for \"$query\"")
            }

            SafeActionType.MAPS_SEARCH -> {
                val query = action.payload.trim()
                val uri = Uri.parse("geo:0,0?q=" + Uri.encode(query))
                val intent = Intent(Intent.ACTION_VIEW, uri).apply {
                    setPackage("com.google.android.apps.maps")
                }
                val webIntent = Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/maps/search/?api=1&query=" + Uri.encode(query)))
                val resolved = if (intent.resolveActivity(context.packageManager) != null) intent else webIntent
                launchExternal(context, resolved, "Opened Maps for \"$query\"")
            }

            SafeActionType.SEND_SMS -> {
                val parts = action.payload.split("::", limit = 2)
                val rawNumber = parts.getOrNull(0)?.trim().orEmpty()
                val body = parts.getOrNull(1)?.trim().orEmpty()
                val digits = rawNumber.filter { it.isDigit() || it == '+' }
                val smsUri = Uri.parse("smsto:$digits")
                val intent = Intent(Intent.ACTION_SENDTO, smsUri).apply {
                    putExtra("sms_body", body)
                }
                launchExternal(context, intent, "Opened SMS composer")
            }

            SafeActionType.OPEN_WHATSAPP -> {
                val parts = action.payload.split("::", limit = 2)
                val rawNum = parts.getOrNull(0)?.trim().orEmpty()
                val message = parts.getOrNull(1)?.trim().orEmpty()
                val phone = normalizeWhatsAppDigits(rawNum)
                val url = if (phone.isNotBlank()) {
                    "https://api.whatsapp.com/send?phone=$phone&text=" + Uri.encode(message)
                } else {
                    "https://api.whatsapp.com/send?text=" + Uri.encode(message)
                }
                val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
                launchExternal(context, intent, "Opened WhatsApp")
            }

            SafeActionType.SET_CLOCK_ALARM -> {
                val spec = parseAlarmSpec(action.payload)
                if (spec != null) {
                    val (h, m, label) = spec
                    val intent = Intent("android.intent.action.SET_ALARM").apply {
                        putExtra("android.intent.extra.alarm.MESSAGE", label)
                        putExtra("android.intent.extra.alarm.HOUR", h)
                        putExtra("android.intent.extra.alarm.MINUTES", m)
                        putExtra("android.intent.extra.alarm.SKIP_UI", false)
                    }
                    launchExternal(context, intent, "Set alarm for $h:$m ($label)")
                } else {
                    DeviceControlOutcome(success = false, message = "Could not parse alarm time. E.g. 07:30 AM")
                }
            }

            SafeActionType.SET_TIMER -> {
                val parsed = parseTimerSeconds(action.payload)
                if (parsed != null) {
                    val (seconds, label) = parsed
                    val intent = Intent("android.intent.action.SET_TIMER").apply {
                        putExtra("android.intent.extra.alarm.MESSAGE", label)
                        putExtra("android.intent.extra.alarm.LENGTH", seconds)
                        putExtra("android.intent.extra.alarm.SKIP_UI", false)
                    }
                    launchExternal(context, intent, "Set timer for ${seconds}s ($label)")
                } else {
                    DeviceControlOutcome(success = false, message = "Could not parse timer duration.")
                }
            }

            SafeActionType.TOGGLE_FLASHLIGHT -> {
                val targetOn = if (action.payload.contains("off", ignoreCase = true)) false
                else if (action.payload.contains("on", ignoreCase = true)) true
                else !flashlightOnState
                
                val success = setFlashlightTorch(context, targetOn)
                if (success) {
                    flashlightOnState = targetOn
                    DeviceControlOutcome(success = true, message = if (targetOn) "Flashlight turned ON" else "Flashlight turned OFF")
                } else {
                    DeviceControlOutcome(success = false, message = "Flashlight control unavailable on this device.")
                }
            }

            SafeActionType.OPEN_APP -> {
                val appName = action.payload.trim().lowercase()
                val pkg = when {
                    appName.contains("whatsapp") -> "com.whatsapp"
                    appName.contains("youtube") -> "com.google.android.youtube"
                    appName.contains("maps") || appName.contains("map") -> "com.google.android.apps.maps"
                    appName.contains("camera") -> "com.android.camera2"
                    appName.contains("settings") -> Settings.ACTION_SETTINGS
                    else -> null
                }
                if (pkg != null && pkg.startsWith("action:")) {
                    launchExternal(context, Intent(pkg.removePrefix("action:")), "Opened system settings")
                } else if (pkg != null) {
                    val launchIntent = context.packageManager.getLaunchIntentForPackage(pkg)
                    if (launchIntent != null) {
                        launchExternal(context, launchIntent, "Opened app")
                    } else {
                        DeviceControlOutcome(success = false, message = "App $appName not installed.")
                    }
                } else {
                    DeviceControlOutcome(success = false, message = "Could not find package for $appName")
                }
            }

            SafeActionType.OPEN_SYSTEM_PANEL -> {
                val panel = action.payload.trim().lowercase()
                val intent = when {
                    panel.contains("wifi") || panel.contains("وائی فائی") -> Intent(Settings.ACTION_WIFI_SETTINGS)
                    panel.contains("bluetooth") || panel.contains("بلوٹوتھ") -> Intent(Settings.ACTION_BLUETOOTH_SETTINGS)
                    panel.contains("sound") || panel.contains("volume") || panel.contains("آواز") -> Intent(Settings.ACTION_SOUND_SETTINGS)
                    panel.contains("display") || panel.contains("screen") || panel.contains("اسکرین") -> Intent(Settings.ACTION_DISPLAY_SETTINGS)
                    else -> Intent(Settings.ACTION_SETTINGS)
                }
                launchExternal(context, intent, "Opened system panel")
            }

            else -> {
                DeviceControlOutcome(success = true, message = "Executed action: ${action.label}")
            }
        }
        return outcome
    }

    private fun launchExternal(context: Context, intent: Intent, successMsg: String): DeviceControlOutcome {
        return try {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
            DeviceControlOutcome(success = true, message = successMsg)
        } catch (e: Exception) {
            DeviceControlOutcome(success = false, message = "Failed to launch action: ${e.localizedMessage}")
        }
    }

    private fun setFlashlightTorch(context: Context, turnOn: Boolean): Boolean {
        return runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                val camManager = context.getSystemService(Context.CAMERA_SERVICE) as? CameraManager
                val cameraId = camManager?.cameraIdList?.firstOrNull { id ->
                    val chars = camManager.getCameraCharacteristics(id)
                    chars.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
                }
                if (cameraId != null) {
                    camManager.setTorchMode(cameraId, turnOn)
                    true
                } else false
            } else false
        }.getOrDefault(false)
    }
}
