package com.example.settlr.data.local

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.settlr.data.remote.ApiClient
import com.example.settlr.data.remote.SessionManager
import com.example.settlr.data.remote.SupabaseRefreshTokenRequest
import com.example.settlr.data.repository.NotificationRepository
import java.util.concurrent.TimeUnit

/**
 * Background worker that periodically checks Supabase for unread notifications even when
 * the app process is closed, and posts Android system notifications via [NotificationHelper].
 */
class NotificationSyncWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val sessionStore = AuthSessionPreferences.createStore(applicationContext)
        val saved = sessionStore.load() ?: return Result.success()
        val userId = saved.user.id?.takeIf { it.isNotBlank() } ?: return Result.success()

        val profileSettings = UserProfilePreferences.load(applicationContext, userId)
        if (!profileSettings.pushNotificationsEnabled) return Result.success()
        if (!NotificationHelper.hasSystemPermission(applicationContext)) return Result.success()

        // Restore or refresh the access token so RLS-protected notification queries succeed
        val activeToken = if (isAccessTokenExpired(saved.expiresAtEpochMs) && !saved.refreshToken.isNullOrBlank()) {
            try {
                val refreshResponse = ApiClient.authApiService.refreshToken(
                    SupabaseRefreshTokenRequest(saved.refreshToken)
                )
                if (refreshResponse.isSuccessful && refreshResponse.body()?.accessToken != null) {
                    val authBody = refreshResponse.body()!!
                    val effectiveUser = authBody.getEffectiveUser() ?: saved.user
                    val newToken = authBody.accessToken!!
                    sessionStore.save(
                        PersistedAuthSession(
                            accessToken = newToken,
                            refreshToken = authBody.refreshToken ?: saved.refreshToken,
                            expiresAtEpochMs = computeExpiresAtEpochMs(authBody.expiresIn),
                            user = effectiveUser
                        )
                    )
                    newToken
                } else if (refreshResponse.code() in listOf(401, 403)) {
                    // Refresh token revoked/expired; stop retrying until the user signs in again
                    return Result.failure()
                } else {
                    return Result.retry()
                }
            } catch (_: Exception) {
                return Result.retry()
            }
        } else {
            saved.accessToken
        }

        SessionManager.setSession(activeToken, userId)

        val repository = NotificationRepository()
        return repository.getNotifications().fold(
            onSuccess = { fetched ->
                NotificationHelper.notifyNewUnread(
                    context = applicationContext,
                    userId = userId,
                    notifications = fetched,
                    notificationsEnabled = true
                )
                Result.success()
            },
            onFailure = {
                Result.retry()
            }
        )
    }
}

/**
 * Schedules or cancels the periodic [NotificationSyncWorker] that delivers system notifications
 * while the app is closed or in the background.
 */
object NotificationSyncScheduler {
    private const val UNIQUE_WORK_NAME = "settlr_background_notifications_sync"
    private const val SYNC_INTERVAL_MINUTES = 15L

    fun schedule(context: Context) {
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()

        val request = PeriodicWorkRequestBuilder<NotificationSyncWorker>(
            SYNC_INTERVAL_MINUTES,
            TimeUnit.MINUTES
        )
            .setConstraints(constraints)
            .build()

        WorkManager.getInstance(context.applicationContext).enqueueUniquePeriodicWork(
            UNIQUE_WORK_NAME,
            ExistingPeriodicWorkPolicy.KEEP,
            request
        )
    }

    fun cancel(context: Context) {
        WorkManager.getInstance(context.applicationContext).cancelUniqueWork(UNIQUE_WORK_NAME)
    }
}
