package com.example.settlr.data.remote

import android.content.Context
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential

/** A Google ID token from the native account sheet, with the unhashed nonce it was issued for. */
data class GoogleIdTokenResult(
    val idToken: String,
    val rawNonce: String
)

/** The credential sheet returned something other than a Google ID token. */
class UnexpectedGoogleCredentialException(val credentialType: String) :
    Exception("Nieobsługiwany typ poświadczeń Google")

/**
 * Shows the native Google account sheet (Credential Manager) and returns a fresh ID token.
 * [activityContext] must be an Activity context. Throws [androidx.credentials.exceptions.GetCredentialException]
 * (including cancellation by the user) or [UnexpectedGoogleCredentialException].
 */
suspend fun requestGoogleIdToken(activityContext: Context): GoogleIdTokenResult {
    val rawNonce = generateGoogleSignInNonce()
    val googleIdOption = GetSignInWithGoogleOption.Builder(
        serverClientId = SupabaseConfig.GOOGLE_WEB_CLIENT_ID
    )
        .setNonce(sha256Hex(rawNonce))
        .build()
    val request = GetCredentialRequest.Builder()
        .addCredentialOption(googleIdOption)
        .build()
    val credential = CredentialManager.create(activityContext)
        .getCredential(request = request, context = activityContext)
        .credential
    if (credential is CustomCredential &&
        credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
    ) {
        val idToken = GoogleIdTokenCredential.createFrom(credential.data).idToken
        return GoogleIdTokenResult(idToken = idToken, rawNonce = rawNonce)
    }
    throw UnexpectedGoogleCredentialException(credential.type)
}
