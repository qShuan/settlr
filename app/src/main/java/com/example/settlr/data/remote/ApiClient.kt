package com.example.settlr.data.remote

import com.example.settlr.data.local.SessionRefresher
import okhttp3.Authenticator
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

        // Use the logged-in user's JWT when available so RLS policies
        // can resolve auth.uid(); fall back to the anon key otherwise.
        val userToken = SessionManager.accessToken
        if (userToken != null) {
            requestBuilder.header("Authorization", "Bearer $userToken")
        } else if (original.header("Authorization") == null) {
            requestBuilder.header("Authorization", "Bearer ${SupabaseConfig.PUBLISHABLE_KEY}")
        }

        chain.proceed(requestBuilder.build())
    }

    /**
     * Supabase access tokens expire (by default after an hour) while the app keeps running, and
     * PostgREST then answers 401. Refresh the session once and retry the request with the new token.
     * Auth endpoints are skipped so a failing login or token refresh never recurses.
     */
    private val tokenAuthenticator = Authenticator { _, response ->
        val request = response.request
        val failedToken = request.header("Authorization")?.removePrefix("Bearer ")
        when {
            request.url.encodedPath.startsWith("/auth/v1/") -> null
            failedToken.isNullOrBlank() || failedToken == SupabaseConfig.PUBLISHABLE_KEY -> null
            response.priorResponse != null -> null
            else -> SessionRefresher.refreshAfterUnauthorized(authApiService, failedToken)
                ?.let { newToken -> request.newBuilder().header("Authorization", "Bearer $newToken").build() }
        }
    }

    // Request bodies carry passwords and tokens, so log only in debug builds
    private val loggingInterceptor = HttpLoggingInterceptor().apply {
        level = if (BuildConfig.DEBUG) HttpLoggingInterceptor.Level.BODY else HttpLoggingInterceptor.Level.NONE
        redactHeader("Authorization")
        redactHeader("apikey")
    }

    private val okHttpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .addInterceptor(authHeaderInterceptor)
            .addInterceptor(loggingInterceptor)
            .authenticator(tokenAuthenticator)
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .writeTimeout(20, TimeUnit.SECONDS)
            .build()
    }

    private val retrofit: Retrofit by lazy {
        val baseUrl = SupabaseConfig.PROJECT_URL.trimEnd('/') + "/"
        Retrofit.Builder()
            .baseUrl(baseUrl)
            .client(okHttpClient)
            .addConverterFactory(GsonConverterFactory.create())
            .build()
    }

    val authApiService: AuthApiService by lazy { retrofit.create(AuthApiService::class.java) }
    val groupApiService: GroupApiService by lazy { retrofit.create(GroupApiService::class.java) }
    val expenseApiService: ExpenseApiService by lazy { retrofit.create(ExpenseApiService::class.java) }
    val profileApiService: ProfileApiService by lazy { retrofit.create(ProfileApiService::class.java) }
    val notificationApiService: NotificationApiService by lazy { retrofit.create(NotificationApiService::class.java) }
}
