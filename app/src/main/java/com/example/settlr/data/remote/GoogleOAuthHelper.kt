package com.example.settlr.data.remote

import android.content.Context
import java.net.URLDecoder
import java.net.URLEncoder
import java.security.MessageDigest
import java.security.SecureRandom

/** Where Supabase redirects back after Google OAuth (must be listed in Auth -> URL Configuration). */
const val OAUTH_CALLBACK_REDIRECT = "settlr://auth-callback"

/** Result parsed from a `settlr://auth-callback` deep link. */
sealed interface OAuthCallbackLink {
    /** PKCE authorization code to exchange at `POST /auth/v1/token?grant_type=pkce`. */
    data class Code(val authCode: String) : OAuthCallbackLink

    /** OAuth failed or was cancelled by the user. */
    data class Failed(val message: String) : OAuthCallbackLink
}

/** Persists the one-time PKCE verifier across app process death while the browser is open. */
interface PkceStore {
    fun saveVerifier(verifier: String)
    fun consumeVerifier(): String?
}

class InMemoryPkceStore : PkceStore {
    @Volatile
    private var verifier: String? = null

    override fun saveVerifier(verifier: String) {
        this.verifier = verifier
    }

    override fun consumeVerifier(): String? {
        val value = verifier
        verifier = null
        return value
    }
}

class SharedPrefsPkceStore(context: Context) : PkceStore {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    override fun saveVerifier(verifier: String) {
        prefs.edit().putString(KEY_VERIFIER, verifier).apply()
    }

    override fun consumeVerifier(): String? {
        val value = prefs.getString(KEY_VERIFIER, null)
        if (value != null) {
            prefs.edit().remove(KEY_VERIFIER).apply()
        }
        return value
    }

    private companion object {
        const val PREFS_NAME = "settlr_oauth_pkce"
        const val KEY_VERIFIER = "code_verifier"
    }
}

private const val BASE64_URL_ALPHABET =
    "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-_"

/** Pure-Kotlin RFC 4648 URL-safe Base64 encoder without padding (works on API 24+ and JVM unit tests). */
internal fun encodeBase64UrlNoPad(bytes: ByteArray): String {
    val out = StringBuilder((bytes.size * 4 + 2) / 3)
    var i = 0
    while (i < bytes.size) {
        val b0 = bytes[i].toInt() and 0xFF
        val b1 = if (i + 1 < bytes.size) bytes[i + 1].toInt() and 0xFF else 0
        val b2 = if (i + 2 < bytes.size) bytes[i + 2].toInt() and 0xFF else 0
        val remaining = bytes.size - i

        out.append(BASE64_URL_ALPHABET[b0 ushr 2])
        out.append(BASE64_URL_ALPHABET[((b0 and 0x03) shl 4) or (b1 ushr 4)])
        if (remaining > 1) {
            out.append(BASE64_URL_ALPHABET[((b1 and 0x0F) shl 2) or (b2 ushr 6)])
        }
        if (remaining > 2) {
            out.append(BASE64_URL_ALPHABET[b2 and 0x3F])
        }
        i += 3
    }
    return out.toString()
}

/** Generates a 43-character cryptographic PKCE code_verifier (RFC 7636). */
fun generatePkceVerifier(): String {
    val bytes = ByteArray(32)
    SecureRandom().nextBytes(bytes)
    return encodeBase64UrlNoPad(bytes)
}

/** Computes the S256 PKCE code_challenge for [verifier]. */
fun computePkceChallenge(verifier: String): String {
    val digest = MessageDigest.getInstance("SHA-256").digest(verifier.toByteArray(Charsets.US_ASCII))
    return encodeBase64UrlNoPad(digest)
}

/** Generates a cryptographic raw nonce for native Google ID token sign-in. */
fun generateGoogleSignInNonce(): String = generatePkceVerifier()

/** Computes lowercase hex SHA-256 of [value], matching what Google embeds in the ID token nonce claim for Supabase. */
fun sha256Hex(value: String): String {
    val digest = MessageDigest.getInstance("SHA-256").digest(value.toByteArray(Charsets.UTF_8))
    return digest.joinToString("") { "%02x".format(it) }
}

/** Builds the Supabase Google OAuth authorize URL using PKCE (S256). */
fun buildGoogleOAuthUrl(
    codeChallenge: String,
    projectUrl: String = SupabaseConfig.PROJECT_URL,
    redirectTo: String = OAUTH_CALLBACK_REDIRECT
): String {
    val base = projectUrl.trimEnd('/')
    val encodedRedirect = URLEncoder.encode(redirectTo, "UTF-8")
    return "$base/auth/v1/authorize?provider=google" +
        "&redirect_to=$encodedRedirect" +
        "&code_challenge=$codeChallenge" +
        "&code_challenge_method=S256"
}

/**
 * Parses `settlr://auth-callback?code=...` (or `?error=...` / `#error=...`).
 * Returns null for any unrelated link.
 */
fun parseOAuthCallbackLink(link: String?): OAuthCallbackLink? {
    val target = link?.substringBefore('#')?.substringBefore('?') ?: return null
    if (!target.trimEnd('/').equals(OAUTH_CALLBACK_REDIRECT, ignoreCase = true)) return null

    val queryPart = link.substringAfter('?', "").substringBefore('#')
    val fragmentPart = link.substringAfter('#', "")
    val combined = listOf(queryPart, fragmentPart).filter { it.isNotBlank() }.joinToString("&")
    val params = combined
        .split('&')
        .filter { it.contains('=') }
        .associate { pair ->
            val (key, value) = pair.split('=', limit = 2)
            key to runCatching { URLDecoder.decode(value, "UTF-8") }.getOrDefault(value)
        }

    val code = params["code"]
    return when {
        !code.isNullOrBlank() -> OAuthCallbackLink.Code(code)
        params.containsKey("error") || params.containsKey("error_description") -> {
            val error = params["error"].orEmpty()
            val message = if (error.equals("access_denied", ignoreCase = true)) {
                "Anulowano logowanie przez Google."
            } else {
                "Nie udało się zalogować przez Google. Spróbuj ponownie."
            }
            OAuthCallbackLink.Failed(message)
        }
        else -> OAuthCallbackLink.Failed("Nieprawidłowa odpowiedź z Google. Spróbuj ponownie.")
    }
}
