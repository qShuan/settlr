package com.example.settlr.data.repository

import android.content.Context
import com.example.settlr.data.local.UserProfilePreferences
import com.example.settlr.data.local.UserProfileSettings
import com.example.settlr.data.remote.ApiClient
import com.example.settlr.data.remote.GetPaymentDetailsRpcRequest
import com.example.settlr.data.remote.PaymentDetailsDto
import com.example.settlr.data.remote.ProfileApiService
import com.example.settlr.data.remote.SavePaymentDetailsRpcRequest
import com.example.settlr.data.remote.SessionManager
import com.example.settlr.data.remote.SupabaseConfig
import com.example.settlr.data.remote.UpdateAvatarUrlRequest
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * Handles syncing user avatar images between local storage, Supabase Storage, and public.users.
 */
class ProfileRepository(
    private val apiService: ProfileApiService = ApiClient.profileApiService,
    private val downloadBytes: suspend (String) -> ByteArray? = ::defaultDownloadBytes,
    /** Dispatcher for network calls; tests pass their own so they can wait for the result. */
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO
) {

    /**
     * Uploads [localFile] to Supabase Storage ("avatars/{userId}/avatar.jpg") and updates
     * public.users.avatar_url with a cache-busted public URL.
     */
    suspend fun uploadAndSaveAvatar(
        localFile: File,
        userId: String? = SessionManager.currentUserId,
        timestampMillis: Long = System.currentTimeMillis()
    ): Result<String> = withContext(ioDispatcher) {
        if (userId.isNullOrBlank()) {
            return@withContext Result.failure(IllegalStateException("Brak zalogowanego użytkownika"))
        }
        if (!localFile.exists() || localFile.length() <= 0L) {
            return@withContext Result.failure(IllegalArgumentException("Plik avatara nie istnieje"))
        }

        try {
            val imageBytes = localFile.readBytes()
            val body = imageBytes.toRequestBody("image/jpeg".toMediaType())

            val uploadResponse = apiService.uploadAvatar(userId = userId, imageBody = body)
            if (!uploadResponse.isSuccessful) {
                val errorText = uploadResponse.errorBody()?.string().orEmpty()
                return@withContext Result.failure(
                    Exception("Błąd wysyłania zdjęcia (${uploadResponse.code()}): $errorText")
                )
            }

            val publicUrl = buildPublicAvatarUrl(userId, timestampMillis)
            val updateResponse = apiService.updateUserAvatarUrl(
                idFilter = "eq.$userId",
                request = UpdateAvatarUrlRequest(avatarUrl = publicUrl)
            )

            if (!updateResponse.isSuccessful) {
                val errorText = updateResponse.errorBody()?.string().orEmpty()
                return@withContext Result.failure(
                    Exception("Błąd zapisu avatar_url (${updateResponse.code()}): $errorText")
                )
            }

            val updatedRows = updateResponse.body().orEmpty()
            if (updatedRows.isEmpty()) {
                return@withContext Result.failure(
                    Exception("Nie zaktualizowano profilu w bazie (sprawdź polityki RLS)")
                )
            }

            Result.success(publicUrl)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Fetches the user's remote avatar_url from public.users.
     */
    suspend fun fetchRemoteAvatarUrl(userId: String): Result<String?> = withContext(ioDispatcher) {
        try {
            val response = apiService.getUserProfile(idFilter = "eq.$userId")
            if (!response.isSuccessful) {
                return@withContext Result.failure(
                    Exception("Nie udało się pobrać profilu (${response.code()})")
                )
            }
            val avatarUrl = response.body()?.firstOrNull()?.avatarUrl?.takeIf { it.isNotBlank() }
            Result.success(avatarUrl)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Downloads and caches the remote avatar locally if [currentSettings] does not already
     * have the matching [avatarUrl] file on disk. Returns updated settings when changed.
     */
    suspend fun syncAvatarFromCloud(
        context: Context,
        userId: String,
        currentSettings: UserProfileSettings
    ): UserProfileSettings? {
        val remoteUrl = fetchRemoteAvatarUrl(userId).getOrNull() ?: return null
        val localFileExists = currentSettings.avatarPath?.let { File(it).exists() } == true
        if (currentSettings.avatarUrl == remoteUrl && localFileExists) {
            return null
        }

        val bytes = downloadBytes(remoteUrl) ?: return null
        val savedPath = UserProfilePreferences.saveAvatarBytes(
            context = context,
            userId = userId,
            bytes = bytes,
            avatarUrl = remoteUrl
        ) ?: return null

        return currentSettings.copy(
            avatarPath = savedPath,
            avatarUrl = remoteUrl,
            avatarVersion = currentSettings.avatarVersion + 1
        )
    }

    /** Saves the current user's BLIK phone number and IBAN in Supabase (empty string clears a value). */
    suspend fun savePaymentDetails(phoneNumber: String, iban: String): Result<Unit> = withContext(ioDispatcher) {
        try {
            val response = apiService.saveMyPaymentDetails(
                SavePaymentDetailsRpcRequest(phoneNumber = phoneNumber.trim(), iban = iban.trim())
            )
            if (response.isSuccessful) {
                Result.success(Unit)
            } else {
                val errorText = response.errorBody()?.string().orEmpty()
                Result.failure(Exception("Błąd zapisu danych do spłaty (${response.code()}): $errorText"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Payment details of [userId], or null when they have not stored any
     * (or the current user shares no group with them).
     */
    suspend fun fetchPaymentDetails(userId: String): Result<PaymentDetailsDto?> = withContext(ioDispatcher) {
        try {
            val response = apiService.getPaymentDetails(GetPaymentDetailsRpcRequest(userId))
            if (response.isSuccessful) {
                Result.success(response.body()?.firstOrNull())
            } else {
                Result.failure(Exception("Nie udało się pobrać danych do spłaty (${response.code()})"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Aligns the locally cached phone number and IBAN with Supabase.
     * - Local changes that failed to upload earlier (see [UserProfilePreferences.isPaymentDetailsSyncPending])
     *   are newer than the server copy, so they are uploaded instead of being overwritten.
     * - Otherwise stored remote values win; when nothing is stored remotely yet, local values
     *   (saved before the cloud sync existed) are uploaded.
     * Returns updated settings when the local copy changed, null otherwise.
     */
    suspend fun syncPaymentDetailsWithCloud(
        context: Context,
        userId: String,
        currentSettings: UserProfileSettings
    ): UserProfileSettings? {
        if (UserProfilePreferences.isPaymentDetailsSyncPending(context, userId)) {
            savePaymentDetails(currentSettings.phoneNumber, currentSettings.iban).onSuccess {
                UserProfilePreferences.setPaymentDetailsSyncPending(context, userId, false)
            }
            return null
        }

        val remote = fetchPaymentDetails(userId).getOrElse { return null }
        if (remote == null) {
            if (currentSettings.phoneNumber.isNotBlank() || currentSettings.iban.isNotBlank()) {
                savePaymentDetails(currentSettings.phoneNumber, currentSettings.iban)
            }
            return null
        }

        val remotePhone = remote.phoneNumber.orEmpty()
        val remoteIban = remote.iban.orEmpty()
        if (remotePhone == currentSettings.phoneNumber && remoteIban == currentSettings.iban) {
            return null
        }
        UserProfilePreferences.savePhoneNumber(context, userId, remotePhone)
        UserProfilePreferences.saveIban(context, userId, remoteIban)
        return currentSettings.copy(phoneNumber = remotePhone, iban = remoteIban)
    }

    companion object {
        fun buildPublicAvatarUrl(userId: String, timestampMillis: Long): String {
            val base = SupabaseConfig.PROJECT_URL.trimEnd('/')
            return "$base/storage/v1/object/public/avatars/$userId/avatar.jpg?t=$timestampMillis"
        }

        private val downloadClient: OkHttpClient by lazy {
            OkHttpClient.Builder()
                .connectTimeout(15, TimeUnit.SECONDS)
                .readTimeout(20, TimeUnit.SECONDS)
                .build()
        }

        private suspend fun defaultDownloadBytes(url: String): ByteArray? = withContext(Dispatchers.IO) {
            runCatching {
                val request = Request.Builder().url(url).get().build()
                downloadClient.newCall(request).execute().use { response ->
                    if (response.isSuccessful) response.body?.bytes() else null
                }
            }.getOrNull()
        }
    }
}

