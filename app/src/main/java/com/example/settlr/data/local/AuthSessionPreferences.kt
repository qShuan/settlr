package com.example.settlr.data.local

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import com.example.settlr.data.remote.SupabaseUser
import com.google.gson.Gson

private const val DEFAULT_EXPIRES_IN_SECONDS = 3600L
private const val EXPIRY_LEEWAY_MS = 60_000L

/**
 * Snapshot of an authenticated Supabase session persisted across app restarts.
 */
data class PersistedAuthSession(
    val accessToken: String,
    val refreshToken: String? = null,
    val expiresAtEpochMs: Long = 0L,
    val user: SupabaseUser
)

/**
 * Abstraction over local session persistence so [com.example.settlr.ui.viewmodels.AuthViewModel]
 * can be unit tested without Android [Context].
 */
interface SessionStore {
    fun load(): PersistedAuthSession?
    fun save(session: PersistedAuthSession)
    fun clear()
}

private val sessionGson = Gson()

/**
 * Computes the absolute expiration timestamp (epoch ms) from Supabase's relative `expires_in` seconds.
 */
fun computeExpiresAtEpochMs(
    expiresInSeconds: Long?,
    nowEpochMs: Long = System.currentTimeMillis()
): Long {
    val safeSeconds = if (expiresInSeconds != null && expiresInSeconds > 0L) {
        expiresInSeconds
    } else {
        DEFAULT_EXPIRES_IN_SECONDS
    }
    return nowEpochMs + safeSeconds * 1_000L
}

/**
 * Returns true if the stored access token is missing an expiry or will expire within [leewayMs].
 */
fun isAccessTokenExpired(
    expiresAtEpochMs: Long,
    nowEpochMs: Long = System.currentTimeMillis(),
    leewayMs: Long = EXPIRY_LEEWAY_MS
): Boolean = expiresAtEpochMs <= 0L || (nowEpochMs + leewayMs) >= expiresAtEpochMs

/**
 * Serializes a [PersistedAuthSession] to JSON for SharedPreferences storage.
 */
fun serializeSessionJson(session: PersistedAuthSession): String = sessionGson.toJson(session)

/**
 * Deserializes a [PersistedAuthSession] from JSON, returning null if corrupted or incomplete.
 */
fun deserializeSessionJson(raw: String?): PersistedAuthSession? {
    if (raw.isNullOrBlank()) return null
    return try {
        val parsed = sessionGson.fromJson(raw, PersistedAuthSession::class.java) ?: return null
        if (parsed.accessToken.isBlank() || parsed.user.id.isNullOrBlank()) {
            null
        } else {
            parsed
        }
    } catch (_: Exception) {
        null
    }
}

/**
 * Persists the signed-in user's Supabase tokens and metadata locally in Keystore-backed
 * [EncryptedSharedPreferences] so the app keeps users logged in across process kills and restarts.
 */
object AuthSessionPreferences {
    private const val LEGACY_PREFS_NAME = "settlr_auth_session_prefs"
    private const val SECURE_PREFS_NAME = "settlr_auth_session_encrypted_prefs"
    private const val KEY_SESSION_JSON = "persisted_auth_session"

    fun createStore(context: Context): SessionStore {
        val appContext = context.applicationContext
        return object : SessionStore {
            override fun load(): PersistedAuthSession? = load(appContext)
            override fun save(session: PersistedAuthSession) = save(appContext, session)
            override fun clear() = clear(appContext)
        }
    }

    fun load(context: Context): PersistedAuthSession? {
        val securePrefs = getEncryptedPrefs(context)
        if (securePrefs == null) {
            clearLegacyPrefs(context)
            return null
        }

        val encryptedSession = deserializeSessionJson(securePrefs.getString(KEY_SESSION_JSON, null))
        if (encryptedSession != null) {
            clearLegacyPrefs(context)
            return encryptedSession
        }

        // One-time migration from legacy unencrypted SharedPreferences if present
        val legacyPrefs = context.getSharedPreferences(LEGACY_PREFS_NAME, Context.MODE_PRIVATE)
        val legacySession = deserializeSessionJson(legacyPrefs.getString(KEY_SESSION_JSON, null))
        if (legacySession != null) {
            securePrefs.edit()
                .putString(KEY_SESSION_JSON, serializeSessionJson(legacySession))
                .apply()
            clearLegacyPrefs(context)
        }
        return legacySession
    }

    fun save(context: Context, session: PersistedAuthSession) {
        getEncryptedPrefs(context)
            ?.edit()
            ?.putString(KEY_SESSION_JSON, serializeSessionJson(session))
            ?.apply()
        clearLegacyPrefs(context)
    }

    fun clear(context: Context) {
        getEncryptedPrefs(context)
            ?.edit()
            ?.remove(KEY_SESSION_JSON)
            ?.apply()
        clearLegacyPrefs(context)
    }

    private fun getEncryptedPrefs(context: Context): SharedPreferences? {
        return try {
            createEncryptedPrefs(context)
        } catch (_: Exception) {
            // Reset corrupted encrypted prefs (e.g. after Keystore invalidation) and retry once
            try {
                context.deleteSharedPreferences(SECURE_PREFS_NAME)
                createEncryptedPrefs(context)
            } catch (_: Exception) {
                // Never fall back to plaintext SharedPreferences; keep session in memory only
                null
            }
        }
    }

    private fun createEncryptedPrefs(context: Context): SharedPreferences {
        val appContext = context.applicationContext
        val masterKey = MasterKey.Builder(appContext)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build()
        return EncryptedSharedPreferences.create(
            appContext,
            SECURE_PREFS_NAME,
            masterKey,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
        )
    }

    private fun clearLegacyPrefs(context: Context) {
        val legacyPrefs = context.getSharedPreferences(LEGACY_PREFS_NAME, Context.MODE_PRIVATE)
        if (legacyPrefs.contains(KEY_SESSION_JSON)) {
            legacyPrefs.edit().remove(KEY_SESSION_JSON).apply()
        }
    }
}

