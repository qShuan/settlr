package com.example.settlr.data.remote

import java.net.URLDecoder

/** Where Supabase sends the user after they open the password reset e-mail (allowed in Auth -> URL Configuration). */
const val PASSWORD_RESET_REDIRECT = "settlr://reset-password"

/** What the password reset link carried back to the app. */
sealed interface PasswordRecoveryLink {
    /** A recovery session that may set a new password. */
    data class Tokens(val accessToken: String, val refreshToken: String?, val expiresIn: Long?) : PasswordRecoveryLink

    /** The link was rejected by Supabase (e.g. expired or already used). */
    data class Failed(val message: String) : PasswordRecoveryLink
}

/**
 * Reads `settlr://reset-password#access_token=...&refresh_token=...&type=recovery` (or the
 * `error_description` Supabase puts there instead). Returns null for any other link.
 */
fun parsePasswordRecoveryLink(link: String?): PasswordRecoveryLink? {
    // Exactly settlr://reset-password (scheme and host are case-insensitive), not e.g. .../reset-password-other
    val target = link?.substringBefore('#')?.substringBefore('?') ?: return null
    if (!target.trimEnd('/').equals(PASSWORD_RESET_REDIRECT, ignoreCase = true)) return null
    val params = link.substringAfter('#', "").ifEmpty { link.substringAfter('?', "") }
        .split('&')
        .filter { it.contains('=') }
        .associate { pair ->
            val (key, value) = pair.split('=', limit = 2)
            key to runCatching { URLDecoder.decode(value, "UTF-8") }.getOrDefault(value)
        }
    val accessToken = params["access_token"]
    return when {
        !accessToken.isNullOrBlank() && params["type"] == "recovery" ->
            PasswordRecoveryLink.Tokens(accessToken, params["refresh_token"], params["expires_in"]?.toLongOrNull())
        params.containsKey("error") || params.containsKey("error_description") || params.containsKey("error_code") ->
            PasswordRecoveryLink.Failed(
                if (params["error_code"] == "otp_expired") {
                    "Link do resetu hasła wygasł lub został już użyty. Poproś o nowy."
                } else {
                    "Nie udało się otworzyć linku do resetu hasła. Poproś o nowy."
                }
            )
        else -> null
    }
}
