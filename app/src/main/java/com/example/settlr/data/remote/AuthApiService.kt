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

    /**
     * Resolves a username to the login email (public.email_for_username, callable by anon).
     * Body is null when the username does not exist.
     */
    @POST("rest/v1/rpc/email_for_username")
    suspend fun emailForUsername(
        @Body request: EmailForUsernameRequest
    ): Response<String?>

    @PUT("auth/v1/user")
    suspend fun updateUser(
        @Body request: SupabaseUpdateUserRequest
    ): Response<SupabaseUser>

    @POST("rest/v1/rpc/change_my_email")
    suspend fun changeMyEmail(
        @Body request: ChangeEmailRpcRequest
    ): Response<Void>

    @POST("rest/v1/rpc/update_my_account_profile")
    suspend fun updateAccountProfile(
        @Body request: UpdateAccountProfileRpcRequest
    ): Response<Void>
}
