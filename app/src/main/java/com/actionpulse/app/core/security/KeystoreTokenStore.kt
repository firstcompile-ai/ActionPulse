package com.actionpulse.app.core.security

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

class KeystoreCipherManager(
    private val keyAlias: String = DEFAULT_KEY_ALIAS
) {
    private val keyStore: KeyStore by lazy {
        KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
    }

    private fun getOrCreateSecretKey(): SecretKey {
        val existing = keyStore.getEntry(keyAlias, null) as? KeyStore.SecretKeyEntry
        if (existing != null) return existing.secretKey

        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        val spec = KeyGenParameterSpec.Builder(
            keyAlias,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        generator.init(spec)
        return generator.generateKey()
    }

    fun encrypt(plainText: String): EncryptedPayload {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateSecretKey())
        val cipherBytes = cipher.doFinal(plainText.toByteArray(Charsets.UTF_8))
        return EncryptedPayload(
            ivBase64 = Base64.encodeToString(cipher.iv, Base64.NO_WRAP),
            cipherBase64 = Base64.encodeToString(cipherBytes, Base64.NO_WRAP)
        )
    }

    fun decrypt(payload: EncryptedPayload): String {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        val iv = Base64.decode(payload.ivBase64, Base64.NO_WRAP)
        val cipherBytes = Base64.decode(payload.cipherBase64, Base64.NO_WRAP)
        cipher.init(Cipher.DECRYPT_MODE, getOrCreateSecretKey(), GCMParameterSpec(GCM_TAG_BITS, iv))
        return String(cipher.doFinal(cipherBytes), Charsets.UTF_8)
    }

    fun deleteKey() {
        runCatching {
            if (keyStore.containsAlias(keyAlias)) {
                keyStore.deleteEntry(keyAlias)
            }
        }
    }

    data class EncryptedPayload(
        val ivBase64: String,
        val cipherBase64: String
    )

    companion object {
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val DEFAULT_KEY_ALIAS = "actionpulse_token_aes256_v1"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val GCM_TAG_BITS = 128
    }
}

class EncryptedTokenStore(
    context: Context,
    private val cipherManager: KeystoreCipherManager = KeystoreCipherManager()
) {
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    @Volatile
    private var cachedToken: String? = null

    fun saveToken(token: String, authMethod: String, scopes: String) {
        val trimmed = token.trim()
        val encrypted = cipherManager.encrypt(trimmed)
        prefs.edit()
            .putString(KEY_TOKEN_IV, encrypted.ivBase64)
            .putString(KEY_TOKEN_DATA, encrypted.cipherBase64)
            .putString(KEY_AUTH_METHOD, authMethod)
            .putString(KEY_SCOPES, scopes)
            .putLong(KEY_SAVED_AT, System.currentTimeMillis())
            .apply()
        cachedToken = trimmed
    }

    fun getToken(): String? {
        cachedToken?.let { return it }
        val iv = prefs.getString(KEY_TOKEN_IV, null) ?: return null
        val data = prefs.getString(KEY_TOKEN_DATA, null) ?: return null
        return try {
            val decrypted = cipherManager.decrypt(KeystoreCipherManager.EncryptedPayload(iv, data))
            cachedToken = decrypted
            decrypted
        } catch (_: Exception) {
            clear()
            null
        }
    }

    fun hasToken(): Boolean = !getToken().isNullOrBlank()

    fun getAuthMethod(): String = prefs.getString(KEY_AUTH_METHOD, "PAT") ?: "PAT"

    fun getScopes(): String = prefs.getString(KEY_SCOPES, "") ?: ""

    fun updateScopes(scopes: String) {
        prefs.edit().putString(KEY_SCOPES, scopes).apply()
    }

    fun clear() {
        cachedToken = null
        prefs.edit().clear().apply()
        cipherManager.deleteKey()
    }

    companion object {
        private const val PREFS_NAME = "actionpulse_secure_prefs"
        private const val KEY_TOKEN_IV = "token_iv"
        private const val KEY_TOKEN_DATA = "token_data"
        private const val KEY_AUTH_METHOD = "auth_method"
        private const val KEY_SCOPES = "token_scopes"
        private const val KEY_SAVED_AT = "saved_at"
    }
}
