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

        // Use the shared SessionRefresher so this worker and AuthViewModel never race on
        // Supabase's single-use rotating refresh tokens or resurrect a logged-out session.
        val activeToken = when (
            val refreshResult = SessionRefresher.refreshIfNeeded(
                apiService = ApiClient.authApiService,
                sessionStore = sessionStore,
                expectedUserId = userId
            )
        ) {
            is SessionRefreshResult.Refreshed -> refreshResult.session.accessToken
            SessionRefreshResult.SessionCleared -> return Result.success()
            SessionRefreshResult.InvalidRefreshToken -> return Result.failure()
            SessionRefreshResult.TransientFailure -> return Result.retry()
        }

        // Abort if the user signed out before we start the notification query
        if (sessionStore.load()?.user?.id != userId) return Result.success()
        SessionManager.setSession(activeToken, userId)

        val repository = NotificationRepository()
        return repository.getNotifications().fold(
            onSuccess = { fetched ->
                // Do not show notifications if the user logged out while the request was in flight
                if (sessionStore.load()?.user?.id != userId) return@fold Result.success()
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
