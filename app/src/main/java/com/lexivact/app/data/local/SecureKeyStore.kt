package com.lexivact.app.data.local

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import com.lexivact.app.data.remote.GeminiApiMode
import com.lexivact.app.data.remote.GeminiTutorClient
import java.security.InvalidAlgorithmParameterException
import java.security.InvalidKeyException
import java.security.KeyStore
import java.security.KeyStoreException
import java.security.ProviderException
import java.security.UnrecoverableKeyException
import javax.crypto.AEADBadTagException
import javax.crypto.BadPaddingException
import javax.crypto.Cipher
import javax.crypto.IllegalBlockSizeException
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Encrypts and persists the optional BYOK Gemini API key using Android Keystore AES-256-GCM.
 */
class SecureKeyStore(context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences(
        PREFS_NAME,
        Context.MODE_PRIVATE
    )

    fun saveApiKey(key: String) {
        val normalized = key.trim()
        if (normalized.isEmpty()) {
            clearApiKey()
            return
        }

        val secretKey = getOrCreateSecretKey()
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, secretKey)
        val ciphertext = cipher.doFinal(normalized.toByteArray(Charsets.UTF_8))
        val iv = cipher.iv

        prefs.edit()
            .putString(KEY_IV, Base64.encodeToString(iv, Base64.NO_WRAP))
            .putString(KEY_CIPHERTEXT, Base64.encodeToString(ciphertext, Base64.NO_WRAP))
            .apply()
    }

    fun loadApiKey(): String? {
        val ivEncoded = prefs.getString(KEY_IV, null) ?: return null
        val cipherEncoded = prefs.getString(KEY_CIPHERTEXT, null) ?: return null

        return try {
            val iv = Base64.decode(ivEncoded, Base64.NO_WRAP)
            val ciphertext = Base64.decode(cipherEncoded, Base64.NO_WRAP)
            val secretKey = getExistingSecretKey() ?: return null
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, secretKey, GCMParameterSpec(GCM_TAG_LENGTH_BITS, iv))
            val plainBytes = cipher.doFinal(ciphertext)
            String(plainBytes, Charsets.UTF_8).takeIf { it.isNotBlank() }
        } catch (e: Throwable) {
            if (shouldClearOnDecryptError(e)) {
                clearApiKey()
            }
            null
        }
    }

    fun clearApiKey() {
        prefs.edit()
            .remove(KEY_IV)
            .remove(KEY_CIPHERTEXT)
            .apply()
    }

    fun loadGeminiModel(): String {
        val stored = prefs.getString(KEY_GEMINI_MODEL, null)
        if (stored.isNullOrBlank()) return GeminiTutorClient.DEFAULT_MODEL
        return GeminiTutorClient.normalizeModelName(stored) ?: GeminiTutorClient.DEFAULT_MODEL
    }

    fun saveGeminiModel(rawModel: String): String {
        val trimmed = rawModel.trim()
        if (trimmed.isEmpty()) {
            prefs.edit().remove(KEY_GEMINI_MODEL).apply()
            return GeminiTutorClient.DEFAULT_MODEL
        }
        val normalized = GeminiTutorClient.normalizeModelName(trimmed)
            ?: throw IllegalArgumentException(
                "Tên model Gemini không hợp lệ. Ví dụ: ${GeminiTutorClient.DEFAULT_MODEL}"
            )
        prefs.edit()
            .putString(KEY_GEMINI_MODEL, normalized)
            .apply()
        return normalized
    }

    fun loadGeminiApiMode(): GeminiApiMode {
        val stored = prefs.getString(KEY_GEMINI_API_MODE, null)
        return GeminiApiMode.entries.firstOrNull { it.name == stored }
            ?: GeminiApiMode.GENERATE_CONTENT
    }

    fun saveGeminiApiMode(mode: GeminiApiMode): GeminiApiMode {
        prefs.edit()
            .putString(KEY_GEMINI_API_MODE, mode.name)
            .apply()
        return mode
    }

    private fun getExistingSecretKey(): SecretKey? {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        return (keyStore.getEntry(KEY_ALIAS, null) as? KeyStore.SecretKeyEntry)?.secretKey
    }

    private fun getOrCreateSecretKey(): SecretKey {
        getExistingSecretKey()?.let { return it }
        val keyGenerator = KeyGenerator.getInstance(
            KeyProperties.KEY_ALGORITHM_AES,
            ANDROID_KEYSTORE
        )
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .setRandomizedEncryptionRequired(true)
            .build()
        keyGenerator.init(spec)
        return keyGenerator.generateKey()
    }

    companion object {
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val KEY_ALIAS = "lexivact_gemini_api_key_v1"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val GCM_TAG_LENGTH_BITS = 128
        private const val PREFS_NAME = "lexivact_secure_prefs"
        private const val KEY_IV = "gemini_api_key_iv"
        private const val KEY_CIPHERTEXT = "gemini_api_key_ct"
        private const val KEY_GEMINI_MODEL = "gemini_model_name"
        private const val KEY_GEMINI_API_MODE = "gemini_api_mode"

        /**
         * Returns true only for permanent ciphertext/IV/key corruption so transient
         * Keystore provider failures (such as [ProviderException] or [KeyStoreException])
         * never wipe a user's valid saved API key.
         */
        internal fun shouldClearOnDecryptError(error: Throwable): Boolean {
            var current: Throwable? = error
            val visited = mutableSetOf<Throwable>()
            while (current != null && visited.add(current)) {
                if (current is ProviderException || current is KeyStoreException) {
                    return false
                }
                if (
                    current is AEADBadTagException ||
                    current is BadPaddingException ||
                    current is IllegalBlockSizeException ||
                    current is InvalidKeyException ||
                    current is InvalidAlgorithmParameterException ||
                    current is UnrecoverableKeyException ||
                    current is IllegalArgumentException
                ) {
                    return true
                }
                current = current.cause
            }
            return false
        }
    }
}
