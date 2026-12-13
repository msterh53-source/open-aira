package com.example.privacy

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.nio.charset.StandardCharsets
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

enum class ApiKeySlot(val id: String) {
    GEMINI("gemini"),
    BACKUP_LLM("backup_llm"),
    TAVILY_SEARCH("tavily"),
    ELEVENLABS("elevenlabs"),
    IMAGE_GEN("image_gen"),
    MCP_TOKEN("mcp_token")
}

/**
 * Stores user-entered API keys encrypted locally with Android Keystore (AES-256/GCM).
 * Keys are never logged or transmitted anywhere except the corresponding provider endpoint.
 */
class ApiKeyStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun hasKey(): Boolean = hasAnyAiKey()

    fun hasAnyAiKey(): Boolean = hasKey(ApiKeySlot.GEMINI) || hasKey(ApiKeySlot.BACKUP_LLM)

    fun hasKey(slot: ApiKeySlot): Boolean =
        !prefs.getString(cipherKey(slot), null).isNullOrBlank() &&
            !prefs.getString(ivKey(slot), null).isNullOrBlank()

    fun saveKey(rawKey: String) = saveKey(ApiKeySlot.GEMINI, rawKey)

    fun saveKey(slot: ApiKeySlot, rawKey: String) {
        val trimmed = rawKey.trim()
        if (trimmed.isEmpty()) {
            deleteKey(slot)
            return
        }
        val secretKey = getOrCreateSecretKey()
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, secretKey)
        val encrypted = cipher.doFinal(trimmed.toByteArray(StandardCharsets.UTF_8))
        val ivEncoded = Base64.encodeToString(cipher.iv, Base64.NO_WRAP)
        val dataEncoded = Base64.encodeToString(encrypted, Base64.NO_WRAP)
        prefs.edit()
            .putString(ivKey(slot), ivEncoded)
            .putString(cipherKey(slot), dataEncoded)
            .apply()
    }

    fun getKey(slot: ApiKeySlot): String? {
        val ivEncoded = prefs.getString(ivKey(slot), null) ?: return null
        val dataEncoded = prefs.getString(cipherKey(slot), null) ?: return null
        if (ivEncoded.isBlank() || dataEncoded.isBlank()) return null

        return runCatching {
            val secretKey = getOrCreateSecretKey()
            val iv = Base64.decode(ivEncoded, Base64.NO_WRAP)
            val encrypted = Base64.decode(dataEncoded, Base64.NO_WRAP)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, secretKey, GCMParameterSpec(GCM_TAG_BITS, iv))
            String(cipher.doFinal(encrypted), StandardCharsets.UTF_8).trim().takeIf { it.isNotEmpty() }
        }.getOrNull()
    }

    fun maskedPreview(slot: ApiKeySlot): String? {
        val raw = getKey(slot) ?: return null
        return if (raw.length <= 8) "••••" else "${raw.take(4)}••••${raw.takeLast(4)}"
    }

    fun deleteKey() = deleteKey(ApiKeySlot.GEMINI)

    fun deleteKey(slot: ApiKeySlot) {
        prefs.edit()
            .remove(ivKey(slot))
            .remove(cipherKey(slot))
            .apply()
    }

    fun deleteAllKeys() {
        val editor = prefs.edit()
        ApiKeySlot.entries.forEach { slot ->
            editor.remove(ivKey(slot)).remove(cipherKey(slot))
        }
        editor.apply()
    }

    private fun ivKey(slot: ApiKeySlot): String = "k_iv_${slot.id}"
    private fun cipherKey(slot: ApiKeySlot): String = "k_data_${slot.id}"

    private fun getOrCreateSecretKey(): SecretKey {
        val ks = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val existing = ks.getKey(KEY_ALIAS, null) as? SecretKey
        if (existing != null) return existing

        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        generator.init(spec)
        return generator.generateKey()
    }

    companion object {
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val KEY_ALIAS = "jarvis_user_api_key_aes"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val GCM_TAG_BITS = 128
        private const val PREFS_NAME = "jarvis_secure_prefs"
    }
}
