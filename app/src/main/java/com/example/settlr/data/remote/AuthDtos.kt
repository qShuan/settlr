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

/** Body of POST auth/v1/recover: e-mails a password reset code to [email]. */
data class SupabaseRecoverRequest(
    val email: String
)

/** Body of POST auth/v1/verify: exchanges the e-mailed one-time code for a session. */
data class SupabaseVerifyOtpRequest(
    val email: String,
    val token: String,
    val type: String = "recovery"
)

data class SupabaseRefreshTokenRequest(
    @SerializedName("refresh_token")
    val refreshToken: String
)

data class SupabaseUpdateUserRequest(
    val email: String? = null,
    val password: String? = null,
    val data: Map<String, String>? = null
)

data class UpdateAccountProfileRpcRequest(
    @SerializedName("p_new_username")
    val newUsername: String
)

data class SupabaseUser(
    val id: String? = null,
    val email: String? = null,
    @SerializedName("new_email")
    val newEmail: String? = null,
    @SerializedName("user_metadata")
    val userMetadata: Map<String, Any>? = null,
    @SerializedName("created_at")
    val createdAt: String? = null
) {
    val username: String?
        get() = (userMetadata?.get("username") as? String)
            ?: (userMetadata?.get("display_name") as? String)
            ?: email?.substringBefore("@")

    val initials: String
        get() {
            val fullName = (userMetadata?.get("full_name") as? String)
                ?: (userMetadata?.get("name") as? String)
            if (!fullName.isNullOrBlank()) {
                return extractInitials(fullName)
            }
            val name = username ?: email?.substringBefore("@")
            return extractInitials(name)
        }
}

fun extractInitials(raw: String?): String {
    if (raw.isNullOrBlank()) return "U"
    val clean = raw.trim()
    val parts = clean.split(' ', '.', '_', '-').filter { it.isNotBlank() }
    return when {
        parts.size >= 2 -> {
            "${parts[0].first().uppercaseChar()}${parts[1].first().uppercaseChar()}"
        }
        clean.length >= 2 -> {
            clean.take(2).uppercase()
        }
        else -> {
            clean.uppercase()
        }
    }
}

data class SupabaseAuthResponse(
    @SerializedName("access_token")
    val accessToken: String? = null,
    @SerializedName("refresh_token")
    val refreshToken: String? = null,
    @SerializedName("expires_in")
    val expiresIn: Long? = null,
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
    @SerializedName("error_code")
    val errorCode: String? = null,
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
