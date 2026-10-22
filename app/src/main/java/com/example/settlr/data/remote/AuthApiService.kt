package com.example.settlr.data.remote

import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.Headers
import retrofit2.http.POST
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
     * search for user mail by username
     */
    @GET("rest/v1/users")
    suspend fun findUserByUsername(
        @Query("username") usernameFilter: String,
        @Query("select") select: String = "email"
    ): Response<List<SupabaseEmailLookup>>

    /**
     * add user profile to table public.users after register
     */
    @POST("rest/v1/users")
    @Headers("Prefer: return=minimal")
    suspend fun createPublicUserProfile(
        @Header("Authorization") userBearerToken: String,
        @Body userRow: UserRowDto
    ): Response<Void>
}
