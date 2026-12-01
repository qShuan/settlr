package com.example.settlr.data.local

import com.example.settlr.data.remote.AuthApiService
import com.example.settlr.data.remote.SessionManager
import com.example.settlr.data.remote.SupabaseAuthResponse
import com.example.settlr.data.remote.SupabaseRefreshTokenRequest
import com.example.settlr.data.remote.SupabaseUser
import com.google.gson.Gson
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Outcome of attempting to obtain a fresh access token via [SessionRefresher].
 */
sealed class SessionRefreshResult {
    data class Refreshed(val session: PersistedAuthSession) : SessionRefreshResult()
    data object SessionCleared : SessionRefreshResult()
    data object InvalidRefreshToken : SessionRefreshResult()
    data object TransientFailure : SessionRefreshResult()
}

/**
 * Process-wide coordinator for rotating Supabase refresh tokens.
 *
 * Serializes refresh requests across foreground UI ([com.example.settlr.ui.viewmodels.AuthViewModel])
 * and background workers ([NotificationSyncWorker]) so a single-use refresh token is never
 * submitted twice in parallel, and verifies before persisting that the user has not logged out
 * or switched accounts while the network request was in flight.
 */
object SessionRefresher {
    private val refreshMutex = Mutex()
    private val sessionStateLock = Any()
    private var sessionGeneration: Long = 0L
    private val gson = Gson()

    private val INVALID_REFRESH_ERROR_CODES = setOf(
        "refresh_token_not_found",
        "refresh_token_already_used",
        "invalid_grant",
        "session_not_found",
        "session_expired",
        "user_not_found",
        "user_banned"
    )

    /**
     * Atomically clears the active in-memory and persisted session under [sessionStateLock]
     * and advances [sessionGeneration] so any in-flight refresh cannot write a stale session back.
     */
    fun clearSession(sessionStore: SessionStore?) {
        synchronized(sessionStateLock) {
            sessionGeneration++
            SessionManager.clear()
            sessionStore?.clear()
        }
    }

    /**
     * Like [clearSession], but only while [userId] is still the signed-in user, so a late
     * "session invalid" for an old account never signs out the account that replaced it.
     */
    fun clearSessionOf(sessionStore: SessionStore?, userId: String): Boolean =
        synchronized(sessionStateLock) {
            val currentUserId = sessionStore?.load()?.user?.id ?: SessionManager.currentUserId
            if (currentUserId != userId) return@synchronized false
            sessionGeneration++
            SessionManager.clear()
            sessionStore?.clear()
            true
        }

    @Volatile
    private var installedStore: SessionStore? = null

    /** Called (on an OkHttp thread) after [refreshAfterUnauthorized] obtained a new session. */
    @Volatile
    var onSessionRefreshed: ((PersistedAuthSession) -> Unit)? = null

    /**
     * Called (on an OkHttp thread) when [refreshAfterUnauthorized] found the refresh token of the
     * given user revoked or expired. Only that user should be signed out: by the time this runs,
     * someone else may already be signed in.
     */
    @Volatile
    var onSessionInvalid: ((userId: String?) -> Unit)? = null

    /**
     * Removes the callbacks only while they are still [onRefreshed] and [onInvalid]: a new screen may
     * have installed its own before the old one is cleared.
     */
    fun clearCallbacks(onRefreshed: (PersistedAuthSession) -> Unit, onInvalid: (String?) -> Unit) {
        if (onSessionRefreshed === onRefreshed) onSessionRefreshed = null
        if (onSessionInvalid === onInvalid) onSessionInvalid = null
    }

    /** Lets [refreshAfterUnauthorized] use the app's persisted session. */
    fun install(sessionStore: SessionStore) {
        installedStore = sessionStore
    }

    /**
     * Blocking refresh used by OkHttp's authenticator after a request signed with [failedAccessToken]
     * got HTTP 401. Returns the access token to retry with, or null when the request should fail.
     */
    fun refreshAfterUnauthorized(apiService: AuthApiService, failedAccessToken: String): String? {
        val store = installedStore ?: return null
        val userId = store.load()?.user?.id
        val result = runBlocking {
            refreshIfNeeded(apiService, store, expectedUserId = userId, failedAccessToken = failedAccessToken)
        }
        return when (result) {
            is SessionRefreshResult.Refreshed -> {
                onSessionRefreshed?.invoke(result.session)
                result.session.accessToken
            }
            SessionRefreshResult.InvalidRefreshToken -> {
                onSessionInvalid?.invoke(userId)
                null
            }
            SessionRefreshResult.SessionCleared,
            SessionRefreshResult.TransientFailure -> null
        }
    }

    suspend fun refreshIfNeeded(
        apiService: AuthApiService,
        sessionStore: SessionStore?,
        expectedUserId: String? = null,
        fallbackRefreshToken: String? = null,
        fallbackUser: SupabaseUser? = null,
        failedAccessToken: String? = null
    ): SessionRefreshResult = refreshMutex.withLock {
        val generationBefore: Long
        val storedBefore: PersistedAuthSession?
        val earlyResult = synchronized(sessionStateLock) {
            generationBefore = sessionGeneration
            storedBefore = sessionStore?.load()

            if (sessionStore != null) {
                val current = storedBefore
                if (current == null) {
                    return@synchronized SessionRefreshResult.SessionCleared
                }
                if (!expectedUserId.isNullOrBlank() && current.user.id != expectedUserId) {
                    return@synchronized SessionRefreshResult.SessionCleared
                }
                val tokenAlreadyRotated = failedAccessToken == null || current.accessToken != failedAccessToken
                if (tokenAlreadyRotated && !isAccessTokenExpired(current.expiresAtEpochMs)) {
                    SessionManager.setSession(current.accessToken, current.user.id)
                    return@synchronized SessionRefreshResult.Refreshed(current)
                }
            }
            null
        }
        if (earlyResult != null) {
            return@withLock earlyResult
        }

        val tokenToUse = storedBefore?.refreshToken ?: fallbackRefreshToken
        if (tokenToUse.isNullOrBlank()) {
            return@withLock SessionRefreshResult.TransientFailure
        }

        val targetUserId = expectedUserId ?: storedBefore?.user?.id ?: fallbackUser?.id

        return@withLock try {
            val response = apiService.refreshToken(SupabaseRefreshTokenRequest(tokenToUse))
            if (response.isSuccessful && response.body() != null) {
                val authResponse = response.body()!!
                val newAccessToken = authResponse.accessToken
                    ?: return@withLock SessionRefreshResult.TransientFailure

                val effectiveUser = authResponse.getEffectiveUser()
                    ?: storedBefore?.user
                    ?: fallbackUser
                    ?: return@withLock SessionRefreshResult.TransientFailure

                val refreshedSession = PersistedAuthSession(
                    accessToken = newAccessToken,
                    refreshToken = authResponse.refreshToken ?: tokenToUse,
                    expiresAtEpochMs = computeExpiresAtEpochMs(authResponse.expiresIn),
                    user = effectiveUser
                )

                // Atomically verify logout/account-switch state and persist under sessionStateLock
                // so a concurrent clearSession() cannot interleave between the check and the write.
                synchronized(sessionStateLock) {
                    if (sessionGeneration != generationBefore) {
                        return@synchronized SessionRefreshResult.SessionCleared
                    }
                    if (sessionStore != null) {
                        val storedAfter = sessionStore.load()
                        if (storedAfter == null) {
                            return@synchronized SessionRefreshResult.SessionCleared
                        }
                        if (!targetUserId.isNullOrBlank() && storedAfter.user.id != targetUserId) {
                            return@synchronized SessionRefreshResult.SessionCleared
                        }
                    }

                    SessionManager.setSession(refreshedSession.accessToken, effectiveUser.id)
                    if (!effectiveUser.id.isNullOrBlank()) {
                        sessionStore?.save(refreshedSession)
                    }
                    SessionRefreshResult.Refreshed(refreshedSession)
                }
            } else {
                val errorBody = response.errorBody()?.string()
                if (!isInvalidRefreshTokenError(response.code(), errorBody)) {
                    SessionRefreshResult.TransientFailure
                } else {
                    // Only the session this refresh started from is invalid: if the user logged out
                    // or switched accounts meanwhile, the new session must stay.
                    synchronized(sessionStateLock) {
                        if (sessionGeneration != generationBefore) {
                            return@synchronized SessionRefreshResult.SessionCleared
                        }
                        if (sessionStore != null) {
                            val storedAfter = sessionStore.load()
                                ?: return@synchronized SessionRefreshResult.SessionCleared
                            if (!targetUserId.isNullOrBlank() && storedAfter.user.id != targetUserId) {
                                return@synchronized SessionRefreshResult.SessionCleared
                            }
                        }
                        SessionRefreshResult.InvalidRefreshToken
                    }
                }
            }
        } catch (_: Exception) {
            SessionRefreshResult.TransientFailure
        }
    }

    internal fun isInvalidRefreshTokenError(statusCode: Int, errorBody: String?): Boolean {
        if (statusCode in listOf(401, 403)) return true
        if (errorBody.isNullOrBlank()) return false

        val parsed = try {
            gson.fromJson(errorBody, SupabaseAuthResponse::class.java)
        } catch (_: Exception) {
            null
        }
        val errorCode = parsed?.errorCode?.trim()?.lowercase()
        val error = parsed?.error?.trim()?.lowercase()

        if (errorCode in INVALID_REFRESH_ERROR_CODES || error in INVALID_REFRESH_ERROR_CODES) {
            return true
        }
        return parsed?.getErrorMessage().orEmpty().contains("Invalid Refresh Token", ignoreCase = true)
    }
}
