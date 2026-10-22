package com.example.settlr.data.remote

import okhttp3.Interceptor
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
            .header("Content-Type", "application/json")

        //publishable key as bearer
        if (original.header("Authorization") == null) {
            requestBuilder.header("Authorization", "Bearer ${SupabaseConfig.PUBLISHABLE_KEY}")
        }

        chain.proceed(requestBuilder.build())
    }

    private val loggingInterceptor = HttpLoggingInterceptor().apply {
        level = HttpLoggingInterceptor.Level.BODY
    }

    private val okHttpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .addInterceptor(authHeaderInterceptor)
            .addInterceptor(loggingInterceptor)
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .writeTimeout(20, TimeUnit.SECONDS)
            .build()
    }

    private var retrofitInstance: Retrofit? = null

    private fun getRetrofit(): Retrofit {
        val url = if (SupabaseConfig.PROJECT_URL.endsWith("/")) {
            SupabaseConfig.PROJECT_URL
        } else {
            "${SupabaseConfig.PROJECT_URL}/"
        }

        return retrofitInstance ?: Retrofit.Builder()
            .baseUrl(url)
            .client(okHttpClient)
            .addConverterFactory(GsonConverterFactory.create())
            .build().also { retrofitInstance = it }
    }

    val authApiService: AuthApiService
        get() = getRetrofit().create(AuthApiService::class.java)

    fun resetClient() {
        retrofitInstance = null
    }
}
