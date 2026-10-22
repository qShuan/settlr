package com.example.settlr.data.remote

import com.google.gson.annotations.SerializedName

data class SupabaseSignUpRequest(
    val email: String,
    val password: String,
    val data: Map<String, String>? = null
)

data class SupabaseLoginRequest(
    val email: String,
    val password: String
)

data class SupabaseUser(
    val id: String? = null,
    val email: String? = null,
    @SerializedName("user_metadata")
    val userMetadata: Map<String, Any>? = null,
    @SerializedName("created_at")
    val createdAt: String? = null
) {
    val username: String?
        get() = (userMetadata?.get("username") as? String)
            ?: (userMetadata?.get("display_name") as? String)
            ?: email?.substringBefore("@")
}

data class SupabaseAuthResponse(
    @SerializedName("access_token")
    val accessToken: String? = null,
    @SerializedName("token_type")
    val tokenType: String? = null,
    val user: SupabaseUser? = null,
    val id: String? = null,
    val email: String? = null,
    @SerializedName("msg")
    val msg: String? = null,
    @SerializedName("message")
    val message: String? = null,
    @SerializedName("error_description")
    val errorDescription: String? = null,
    val error: String? = null
) {
    fun getEffectiveUser(): SupabaseUser? {
        return user ?: if (id != null) SupabaseUser(id = id, email = email) else null
    }

    //supabase has different naming for different endpoints
    fun getErrorMessage(): String? {
        return message ?: msg ?: errorDescription ?: error
    }
}

data class SupabaseEmailLookup(
    val email: String
)

data class UserRowDto(
    val id: String,
    val username: String,
    val email: String,
    @SerializedName("display_name")
    val displayName: String? = null
)
