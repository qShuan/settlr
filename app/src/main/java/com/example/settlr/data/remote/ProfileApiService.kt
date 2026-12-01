package com.example.settlr.data.remote

import com.google.gson.annotations.SerializedName
import okhttp3.RequestBody
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.DELETE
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

/** Body of RPC POST /rest/v1/rpc/save_my_payment_details (see supabase/payment_details.sql). */
data class SavePaymentDetailsRpcRequest(
    @SerializedName("p_phone_number") val phoneNumber: String,
    @SerializedName("p_iban") val iban: String
)

/** Body of RPC POST /rest/v1/rpc/get_payment_details. */
data class GetPaymentDetailsRpcRequest(
    @SerializedName("p_user_id") val userId: String
)

/** BLIK phone number and IBAN of a user; empty strings when not set. */
data class PaymentDetailsDto(
    @SerializedName("phone_number") val phoneNumber: String? = null,
    val iban: String? = null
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

    /** Removes the user's avatar from the public "avatars" bucket (used when the account is deleted). */
    @DELETE("storage/v1/object/avatars/{userId}/avatar.jpg")
    suspend fun deleteAvatar(@Path("userId") userId: String): Response<Void>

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

    /** Stores the current user's BLIK phone number and IBAN. */
    @POST("rest/v1/rpc/save_my_payment_details")
    suspend fun saveMyPaymentDetails(@Body request: SavePaymentDetailsRpcRequest): Response<Void>

    /**
     * Payment details of a user; empty when nothing is stored or the caller shares no group with them.
     */
    @POST("rest/v1/rpc/get_payment_details")
    suspend fun getPaymentDetails(@Body request: GetPaymentDetailsRpcRequest): Response<List<PaymentDetailsDto>>
}

