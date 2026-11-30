package com.example.settlr.data.remote

import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.PUT

interface AuthApiService {

    /**
     * Check current state of supabase auth
     */
    @GET("auth/v1/health")
    suspend fun healthCheck(): Response<Map<String, Any>>

    /**
     * Reigster a new user
     */
    @POST("auth/v1/signup")
    suspend fun signUp(
        @Body request: SupabaseSignUpRequest
    ): Response<SupabaseAuthResponse>

    /**
     * Login user
     */
    @POST("auth/v1/token?grant_type=password")
    suspend fun login(
        @Body request: SupabaseLoginRequest
    ): Response<SupabaseAuthResponse>

    /**
     * Refreshes an expired access token using a persisted refresh token.
     */
    @POST("auth/v1/token?grant_type=refresh_token")
    suspend fun refreshToken(
        @Body request: SupabaseRefreshTokenRequest
    ): Response<SupabaseAuthResponse>

    /** Sends the password recovery e-mail (its template must contain the {{ .Token }} code). */
    @POST("auth/v1/recover")
    suspend fun recover(
        @Body request: SupabaseRecoverRequest
    ): Response<Void>

    /** Verifies the e-mailed recovery code and returns a session for setting a new password. */
    @POST("auth/v1/verify")
    suspend fun verifyOtp(
        @Body request: SupabaseVerifyOtpRequest
    ): Response<SupabaseAuthResponse>

    @PUT("auth/v1/user")
    suspend fun updateUser(
        @Body request: SupabaseUpdateUserRequest
    ): Response<SupabaseUser>

    /** Anonymises and disables the caller's account (see supabase/delete_my_account.sql). */
    @POST("rest/v1/rpc/delete_my_account")
    suspend fun deleteMyAccount(@Body emptyBody: Map<String, String>): Response<Void>

    @POST("rest/v1/rpc/update_my_account_profile")
    suspend fun updateAccountProfile(
        @Body request: UpdateAccountProfileRpcRequest
    ): Response<Void>
}
