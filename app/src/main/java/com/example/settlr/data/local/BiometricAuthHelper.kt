package com.example.settlr.data.local

import android.content.Context
import android.content.ContextWrapper
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity

/**
 * Result of checking device biometric support and enrollment status.
 */
enum class BiometricAvailability {
    Available,
    NoHardware,
    Unavailable,
    NoneEnrolled,
    UnknownError
}

/**
 * Allowed authenticator mask covering strong and weak biometrics (including fingerprint sensors).
 */
private const val BIOMETRIC_AUTHENTICATORS =
    BiometricManager.Authenticators.BIOMETRIC_STRONG or BiometricManager.Authenticators.BIOMETRIC_WEAK

/**
 * Tracks temporary lock suppression when transitioning to an internal system picker or share sheet
 * so returning from picking an avatar, contact, or QR scan does not lock the app mid-action.
 */
object BiometricLockController {
    @Volatile
    private var suppressNextLock: Boolean = false

    fun suppressNextBackgroundLock() {
        suppressNextLock = true
    }

    fun consumeBackgroundLockSuppression(): Boolean {
        val current = suppressNextLock
        suppressNextLock = false
        return current
    }

    fun resetForTesting() {
        suppressNextLock = false
    }
}

/**
 * Maps an AndroidX [BiometricManager] status code into a [BiometricAvailability].
 */
fun mapBiometricManagerResult(statusCode: Int): BiometricAvailability = when (statusCode) {
    BiometricManager.BIOMETRIC_SUCCESS -> BiometricAvailability.Available
    BiometricManager.BIOMETRIC_ERROR_NO_HARDWARE,
    BiometricManager.BIOMETRIC_ERROR_UNSUPPORTED -> BiometricAvailability.NoHardware
    BiometricManager.BIOMETRIC_ERROR_HW_UNAVAILABLE,
    BiometricManager.BIOMETRIC_ERROR_SECURITY_UPDATE_REQUIRED -> BiometricAvailability.Unavailable
    BiometricManager.BIOMETRIC_ERROR_NONE_ENROLLED -> BiometricAvailability.NoneEnrolled
    else -> BiometricAvailability.UnknownError
}

/**
 * Returns a concise Polish message explaining why biometric unlock cannot be used right now.
 */
fun biometricUnavailableMessage(availability: BiometricAvailability): String = when (availability) {
    BiometricAvailability.Available -> ""
    BiometricAvailability.NoHardware -> "To urządzenie nie obsługuje odblokowania odciskiem palca"
    BiometricAvailability.Unavailable -> "Czytnik linii papilarnych jest obecnie niedostępny"
    BiometricAvailability.NoneEnrolled -> "Dodaj odcisk palca w ustawieniach systemu, aby włączyć blokadę"
    BiometricAvailability.UnknownError -> "Nie można zweryfikować obsługi biometrii na tym urządzeniu"
}

/**
 * Returns true if the [BiometricPrompt] error code reflects a user-initiated cancel/dismissal
 * rather than a hardware or lockout failure.
 */
fun isBiometricCancellationError(errorCode: Int): Boolean =
    errorCode == BiometricPrompt.ERROR_CANCELED ||
        errorCode == BiometricPrompt.ERROR_USER_CANCELED ||
        errorCode == BiometricPrompt.ERROR_NEGATIVE_BUTTON

/**
 * Determines whether returning from background should engage the app biometric lock screen.
 */
fun shouldLockOnForegroundResume(
    biometricsEnabled: Boolean,
    wasInBackground: Boolean,
    suppressNextLock: Boolean
): Boolean = biometricsEnabled && wasInBackground && !suppressNextLock

/**
 * Checks whether the current device can authenticate with enrolled biometrics (fingerprint/biometric).
 */
fun checkBiometricAvailability(context: Context): BiometricAvailability {
    val manager = BiometricManager.from(context)
    return mapBiometricManagerResult(manager.canAuthenticate(BIOMETRIC_AUTHENTICATORS))
}

/**
 * Unwraps nested [ContextWrapper] instances to find the hosting [FragmentActivity].
 */
tailrec fun Context.findFragmentActivity(): FragmentActivity? = when (this) {
    is FragmentActivity -> this
    is ContextWrapper -> baseContext.findFragmentActivity()
    else -> null
}

/**
 * Launches the system biometric prompt anchored to the hosting [FragmentActivity].
 * Cancellation/dismissal passes `null` to [onError]; genuine hardware or lockout errors pass a message.
 */
fun authenticateWithBiometrics(
    context: Context,
    title: String,
    subtitle: String,
    negativeButtonText: String = "Anuluj",
    onSuccess: () -> Unit,
    onError: (String?) -> Unit = {},
    onFinished: () -> Unit = {}
) {
    val activity = context.findFragmentActivity()
    if (activity == null) {
        onFinished()
        onError("Nie można uruchomić okna biometrii w tym kontekście")
        return
    }

    val availability = checkBiometricAvailability(activity)
    if (availability != BiometricAvailability.Available) {
        onFinished()
        onError(biometricUnavailableMessage(availability))
        return
    }

    val executor = ContextCompat.getMainExecutor(activity)
    val prompt = BiometricPrompt(
        activity,
        executor,
        object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                super.onAuthenticationSucceeded(result)
                onFinished()
                onSuccess()
            }

            override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                super.onAuthenticationError(errorCode, errString)
                onFinished()
                val message = if (isBiometricCancellationError(errorCode)) {
                    null
                } else {
                    errString.toString().ifBlank { "Błąd autoryzacji biometrycznej" }
                }
                onError(message)
            }
        }
    )

    val promptInfo = BiometricPrompt.PromptInfo.Builder()
        .setTitle(title)
        .setSubtitle(subtitle)
        .setNegativeButtonText(negativeButtonText)
        .setAllowedAuthenticators(BIOMETRIC_AUTHENTICATORS)
        .build()

    prompt.authenticate(promptInfo)
}

