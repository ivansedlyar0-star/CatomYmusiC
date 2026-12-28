package com.catom.ymusic.data.auth

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import com.catom.ymusic.data.api.UserAccount
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Stores the Yandex Music OAuth token encrypted with an Android Keystore AES-256-GCM key.
 */
class TokenStorage(context: Context) {
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun saveToken(token: String) {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateSecretKey())
        val iv = cipher.iv
        val ciphertext = cipher.doFinal(token.trim().toByteArray(Charsets.UTF_8))
        prefs.edit()
            .putString(KEY_TOKEN_CT, Base64.encodeToString(ciphertext, Base64.NO_WRAP))
            .putString(KEY_TOKEN_IV, Base64.encodeToString(iv, Base64.NO_WRAP))
            .apply()
    }

    fun getToken(): String? {
        val ctB64 = prefs.getString(KEY_TOKEN_CT, null) ?: return null
        val ivB64 = prefs.getString(KEY_TOKEN_IV, null) ?: return null
        return runCatching {
            val ct = Base64.decode(ctB64, Base64.NO_WRAP)
            val iv = Base64.decode(ivB64, Base64.NO_WRAP)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateSecretKey(), GCMParameterSpec(128, iv))
            String(cipher.doFinal(ct), Charsets.UTF_8).takeIf { it.isNotBlank() }
        }.getOrNull()
    }

    fun saveAccount(account: UserAccount) {
        prefs.edit()
            .putLong(KEY_UID, account.uid)
            .putString(KEY_LOGIN, account.login)
            .putString(KEY_DISPLAY_NAME, account.displayName)
            .putBoolean(KEY_PLUS, account.hasPlus)
            .apply()
    }

    fun getAccount(): UserAccount? {
        val uid = prefs.getLong(KEY_UID, 0L)
        if (uid <= 0L) return null
        val login = prefs.getString(KEY_LOGIN, "").orEmpty()
        val display = prefs.getString(KEY_DISPLAY_NAME, login).orEmpty().ifBlank { login }
        val plus = prefs.getBoolean(KEY_PLUS, false)
        return UserAccount(uid = uid, login = login, displayName = display, hasPlus = plus)
    }

    fun clear() {
        prefs.edit().clear().apply()
    }

    private fun getOrCreateSecretKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val existing = keyStore.getKey(KEY_ALIAS, null) as? SecretKey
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

    private companion object {
        const val PREFS_NAME = "catom_auth"
        const val ANDROID_KEYSTORE = "AndroidKeyStore"
        const val KEY_ALIAS = "catom_ymusic_oauth_key_v1"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val KEY_TOKEN_CT = "token_ct"
        const val KEY_TOKEN_IV = "token_iv"
        const val KEY_UID = "account_uid"
        const val KEY_LOGIN = "account_login"
        const val KEY_DISPLAY_NAME = "account_display_name"
        const val KEY_PLUS = "account_plus"
    }
}
