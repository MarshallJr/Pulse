package io.github.marshalljr.pulse.core.datastore

import android.content.Context
import android.content.SharedPreferences
import android.util.Base64
import com.google.crypto.tink.Aead
import com.google.crypto.tink.KeyTemplates
import com.google.crypto.tink.aead.AeadConfig
import com.google.crypto.tink.integration.android.AndroidKeysetManager
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Stocke la clé Garmin Personal API chiffrée (AES-256-GCM via Tink), avec une clé maîtresse
 * dans l'Android Keystore. La clé n'est jamais écrite en clair sur le disque.
 */
@Singleton
class SecretStore @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private val prefs: SharedPreferences by lazy {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }

    private val aead: Aead by lazy {
        AeadConfig.register()
        AndroidKeysetManager.Builder()
            .withSharedPref(context, KEYSET_NAME, KEYSET_PREFS)
            .withKeyTemplate(KeyTemplates.get("AES256_GCM"))
            .withMasterKeyUri(MASTER_KEY_URI)
            .build()
            .keysetHandle
            .getPrimitive(Aead::class.java)
    }

    suspend fun saveApiKey(apiKey: String) = withContext(Dispatchers.IO) {
        val cipher: ByteArray = aead.encrypt(apiKey.trim().toByteArray(Charsets.UTF_8), ASSOCIATED_DATA)
        prefs.edit().putString(KEY_API, Base64.encodeToString(cipher, Base64.NO_WRAP)).apply()
    }

    suspend fun apiKey(): String? = withContext(Dispatchers.IO) {
        val encoded: String = prefs.getString(KEY_API, null) ?: return@withContext null
        runCatching {
            String(aead.decrypt(Base64.decode(encoded, Base64.NO_WRAP), ASSOCIATED_DATA), Charsets.UTF_8)
        }.getOrNull()
    }

    suspend fun clear() = withContext(Dispatchers.IO) {
        prefs.edit().remove(KEY_API).remove(KEY_TOKEN).remove(KEY_TOKEN_EXPIRES).apply()
    }

    /** Jeton d'accès Garmin (valable 24 h), chiffré comme la clé. */
    suspend fun saveToken(token: String?, expiresAtMillis: Long) = withContext(Dispatchers.IO) {
        if (token == null) {
            prefs.edit().remove(KEY_TOKEN).remove(KEY_TOKEN_EXPIRES).apply()
        } else {
            val cipher: ByteArray = aead.encrypt(token.toByteArray(Charsets.UTF_8), TOKEN_ASSOCIATED_DATA)
            prefs.edit()
                .putString(KEY_TOKEN, Base64.encodeToString(cipher, Base64.NO_WRAP))
                .putLong(KEY_TOKEN_EXPIRES, expiresAtMillis)
                .apply()
        }
    }

    /** Renvoie le jeton et son expiration (epoch ms), ou null. */
    suspend fun token(): Pair<String, Long>? = withContext(Dispatchers.IO) {
        val encoded: String = prefs.getString(KEY_TOKEN, null) ?: return@withContext null
        val expires: Long = prefs.getLong(KEY_TOKEN_EXPIRES, 0L)
        runCatching {
            String(aead.decrypt(Base64.decode(encoded, Base64.NO_WRAP), TOKEN_ASSOCIATED_DATA), Charsets.UTF_8) to expires
        }.getOrNull()
    }

    private companion object {
        const val PREFS_NAME = "pulse_secrets"
        const val KEY_API = "garmin_api_key"
        const val KEY_TOKEN = "garmin_access_token"
        const val KEY_TOKEN_EXPIRES = "garmin_access_token_expires"
        const val KEYSET_NAME = "pulse_keyset"
        const val KEYSET_PREFS = "pulse_keyset_prefs"
        const val MASTER_KEY_URI = "android-keystore://pulse_master_key"
        val ASSOCIATED_DATA: ByteArray = "pulse-garmin-api-key".toByteArray(Charsets.UTF_8)
        val TOKEN_ASSOCIATED_DATA: ByteArray = "pulse-garmin-access-token".toByteArray(Charsets.UTF_8)
    }
}
