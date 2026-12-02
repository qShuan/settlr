package com.example.settlr.data.remote

import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Query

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
     * Exchanges a PKCE OAuth authorization code (e.g. from Google Sign-In) for a Supabase session.
     */
    @POST("auth/v1/token?grant_type=pkce")
    suspend fun exchangePkceCode(
        @Body request: SupabasePkceExchangeRequest
    ): Response<SupabaseAuthResponse>

    /**
     * Signs in using a native Google ID token obtained from Android Credential Manager.
     */
    @POST("auth/v1/token?grant_type=id_token")
    suspend fun signInWithIdToken(
        @Body request: SupabaseIdTokenSignInRequest
    ): Response<SupabaseAuthResponse>

    /** Sends the password recovery e-mail; its link opens [redirectTo] with a recovery session. */
    @POST("auth/v1/recover")
    suspend fun recover(
        @Query("redirect_to") redirectTo: String,
        @Body request: SupabaseRecoverRequest
    ): Response<Void>

    /**
     * Updates the signed-in user. [authorization] ("Bearer <token>") signs the request with another
     * session than [SessionManager]'s, e.g. the recovery session from a password reset link.
     */
    @PUT("auth/v1/user")
    suspend fun updateUser(
        @Body request: SupabaseUpdateUserRequest,
        @Header("Authorization") authorization: String? = null
    ): Response<SupabaseUser>

    /** Anonymises and disables the caller's account (see supabase/delete_my_account.sql). */
    @POST("rest/v1/rpc/delete_my_account")
    suspend fun deleteMyAccount(@Body emptyBody: Map<String, String>): Response<Void>

    @POST("rest/v1/rpc/update_my_account_profile")
    suspend fun updateAccountProfile(
        @Body request: UpdateAccountProfileRpcRequest
    ): Response<Void>
}
