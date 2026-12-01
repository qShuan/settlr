package com.example.settlr.data.remote

import com.example.settlr.data.local.SessionRefresher
import okhttp3.Authenticator
import okhttp3.Dispatcher
import okhttp3.Interceptor
import com.example.settlr.BuildConfig
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.util.concurrent.TimeUnit

object ApiClient {
    private val authHeaderInterceptor = Interceptor { chain ->
        val original = chain.request()
        val requestBuilder = original.newBuilder()
            .header("apikey", SupabaseConfig.PUBLISHABLE_KEY)
        // Only default to JSON when the request does not already supply a Content-Type
        // (e.g. binary image uploads to Supabase Storage set image/jpeg on RequestBody).
        if (original.header("Content-Type") == null && original.body?.contentType() == null) {
            requestBuilder.header("Content-Type", "application/json")
        }

        // A request that signs itself (the password reset link's recovery session) keeps its own
        // token. Otherwise use the logged-in user's JWT so RLS policies can resolve auth.uid(),
        // and fall back to the anon key.
        if (original.header("Authorization") == null) {
            val token = SessionManager.accessToken ?: SupabaseConfig.PUBLISHABLE_KEY
            requestBuilder.header("Authorization", "Bearer $token")
        }

        chain.proceed(requestBuilder.build())
    }

    /**
     * Supabase access tokens expire (by default after an hour) while the app keeps running, and
     * PostgREST then answers 401. Refresh the session once ([refresh] gets the rejected token and
     * returns the one to retry with) and retry the request.
     */
    internal fun tokenAuthenticator(refresh: (failedToken: String) -> String?) = Authenticator { _, response ->
        val request = response.request
        val failedToken = request.header("Authorization")?.removePrefix("Bearer ")
        when {
            failedToken.isNullOrBlank() || failedToken == SupabaseConfig.PUBLISHABLE_KEY -> null
            response.priorResponse != null -> null
            else -> refresh(failedToken)
                ?.let { newToken -> request.newBuilder().header("Authorization", "Bearer $newToken").build() }
        }
    }

    // Request bodies carry passwords and tokens, so log only in debug builds
    private val loggingInterceptor = HttpLoggingInterceptor().apply {
        level = if (BuildConfig.DEBUG) HttpLoggingInterceptor.Level.BODY else HttpLoggingInterceptor.Level.NONE
        redactHeader("Authorization")
        redactHeader("apikey")
    }

    /**
     * Client for the auth endpoints (login, token refresh, account changes). It has no
     * authenticator, so a failing login or refresh never recurses, and its own dispatcher.
     */
    private val authHttpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .addInterceptor(authHeaderInterceptor)
            .addInterceptor(loggingInterceptor)
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .writeTimeout(20, TimeUnit.SECONDS)
            .build()
    }

    private val okHttpClient: OkHttpClient by lazy {
        withTokenRefresh(authHttpClient) { failedToken ->
            SessionRefresher.refreshAfterUnauthorized(authApiService, failedToken)
        }
    }

    /**
     * Data client built on [authClient] that refreshes the session on HTTP 401. It gets a dispatcher
     * of its own: the authenticator blocks its thread until the refresh is done, so a refresh queued
     * on the same dispatcher could wait forever for a per-host slot held by the blocked requests.
     */
    internal fun withTokenRefresh(authClient: OkHttpClient, refresh: (failedToken: String) -> String?): OkHttpClient =
        authClient.newBuilder()
            .dispatcher(Dispatcher())
            .authenticator(tokenAuthenticator(refresh))
            .build()

    private fun retrofit(client: OkHttpClient): Retrofit =
        Retrofit.Builder()
            .baseUrl(SupabaseConfig.PROJECT_URL.trimEnd('/') + "/")
            .client(client)
            .addConverterFactory(GsonConverterFactory.create())
            .build()

    private val retrofit: Retrofit by lazy { retrofit(okHttpClient) }

    val authApiService: AuthApiService by lazy { retrofit(authHttpClient).create(AuthApiService::class.java) }
    val groupApiService: GroupApiService by lazy { retrofit.create(GroupApiService::class.java) }
    val expenseApiService: ExpenseApiService by lazy { retrofit.create(ExpenseApiService::class.java) }
    val profileApiService: ProfileApiService by lazy { retrofit.create(ProfileApiService::class.java) }
    val notificationApiService: NotificationApiService by lazy { retrofit.create(NotificationApiService::class.java) }
}
