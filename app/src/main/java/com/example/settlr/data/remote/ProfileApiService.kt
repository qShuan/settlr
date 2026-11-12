package com.example.settlr.data.remote

import com.google.gson.annotations.SerializedName
import okhttp3.RequestBody
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.Headers
import retrofit2.http.PATCH
import retrofit2.http.POST
import retrofit2.http.Path
import retrofit2.http.Query

/**
 * Request body for updating public.users.avatar_url via PostgREST.
 */
data class UpdateAvatarUrlRequest(
    @SerializedName("avatar_url")
    val avatarUrl: String?
)

/**
 * Request body for updating public.users account fields via PostgREST.
 */
data class UpdateUserProfileRequest(
    val username: String? = null,
    @SerializedName("display_name")
    val displayName: String? = null,
    val email: String? = null
)

/**
 * Retrofit endpoints for Supabase Storage avatar uploads and public.users profile sync.
 */
interface ProfileApiService {

    /**
     * Uploads or overwrites the user's avatar JPEG in the "avatars" bucket under {userId}/avatar.jpg.
     */
    @POST("storage/v1/object/avatars/{userId}/avatar.jpg")
    suspend fun uploadAvatar(
        @Path("userId") userId: String,
        @Body imageBody: RequestBody,
        @Header("x-upsert") upsert: String = "true"
    ): Response<Void>

    /**
     * Persists the public avatar URL on the user's row in public.users.
     */
    @PATCH("rest/v1/users")
    @Headers("Prefer: return=representation")
    suspend fun updateUserAvatarUrl(
        @Query(value = "id", encoded = true) idFilter: String,
        @Body request: UpdateAvatarUrlRequest
    ): Response<List<UserSearchResultDto>>

    /**
     * Fetches the user's profile row including avatar_url from public.users.
     */
    @GET("rest/v1/users")
    suspend fun getUserProfile(
        @Query(value = "id", encoded = true) idFilter: String,
        @Query("select") select: String = "id,username,email,display_name,avatar_url"
    ): Response<List<UserSearchResultDto>>

    /**
     * Updates account fields (username, display_name, email) on the user's row in public.users.
     */
    @PATCH("rest/v1/users")
    @Headers("Prefer: return=representation")
    suspend fun updateUserProfileFields(
        @Query(value = "id", encoded = true) idFilter: String,
        @Body request: UpdateUserProfileRequest
    ): Response<List<UserSearchResultDto>>
}

