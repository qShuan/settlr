package com.example.settlr.data.local

import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BiometricAuthHelperTest {

    @After
    fun tearDown() {
        BiometricLockController.resetForTesting()
    }

    @Test
    fun `mapBiometricManagerResult maps AndroidX BiometricManager codes cleanly`() {
        assertEquals(
            BiometricAvailability.Available,
            mapBiometricManagerResult(BiometricManager.BIOMETRIC_SUCCESS)
        )
        assertEquals(
            BiometricAvailability.NoHardware,
            mapBiometricManagerResult(BiometricManager.BIOMETRIC_ERROR_NO_HARDWARE)
        )
        assertEquals(
            BiometricAvailability.NoHardware,
            mapBiometricManagerResult(BiometricManager.BIOMETRIC_ERROR_UNSUPPORTED)
        )
        assertEquals(
            BiometricAvailability.Unavailable,
            mapBiometricManagerResult(BiometricManager.BIOMETRIC_ERROR_HW_UNAVAILABLE)
        )
        assertEquals(
            BiometricAvailability.Unavailable,
            mapBiometricManagerResult(BiometricManager.BIOMETRIC_ERROR_SECURITY_UPDATE_REQUIRED)
        )
        assertEquals(
            BiometricAvailability.NoneEnrolled,
            mapBiometricManagerResult(BiometricManager.BIOMETRIC_ERROR_NONE_ENROLLED)
        )
        assertEquals(
            BiometricAvailability.UnknownError,
            mapBiometricManagerResult(BiometricManager.BIOMETRIC_STATUS_UNKNOWN)
        )
    }

    @Test
    fun `biometricUnavailableMessage returns non-empty Polish guidance only when unavailable`() {
        assertEquals("", biometricUnavailableMessage(BiometricAvailability.Available))
        assertTrue(biometricUnavailableMessage(BiometricAvailability.NoHardware).isNotBlank())
        assertTrue(biometricUnavailableMessage(BiometricAvailability.Unavailable).isNotBlank())
        assertTrue(biometricUnavailableMessage(BiometricAvailability.NoneEnrolled).isNotBlank())
        assertTrue(biometricUnavailableMessage(BiometricAvailability.UnknownError).isNotBlank())
    }

    @Test
    fun `isBiometricCancellationError distinguishes user cancel from real errors`() {
        assertTrue(isBiometricCancellationError(BiometricPrompt.ERROR_CANCELED))
        assertTrue(isBiometricCancellationError(BiometricPrompt.ERROR_USER_CANCELED))
        assertTrue(isBiometricCancellationError(BiometricPrompt.ERROR_NEGATIVE_BUTTON))
        assertFalse(isBiometricCancellationError(BiometricPrompt.ERROR_LOCKOUT))
        assertFalse(isBiometricCancellationError(BiometricPrompt.ERROR_HW_UNAVAILABLE))
    }

    @Test
    fun `shouldLockOnForegroundResume enforces enabled, background, and suppression flags`() {
        assertFalse(
            shouldLockOnForegroundResume(
                biometricsEnabled = false,
                wasInBackground = true,
                suppressNextLock = false
            )
        )
        assertFalse(
            shouldLockOnForegroundResume(
                biometricsEnabled = true,
                wasInBackground = false,
                suppressNextLock = false
            )
        )
        assertFalse(
            shouldLockOnForegroundResume(
                biometricsEnabled = true,
                wasInBackground = true,
                suppressNextLock = true
            )
        )
        assertTrue(
            shouldLockOnForegroundResume(
                biometricsEnabled = true,
                wasInBackground = true,
                suppressNextLock = false
            )
        )
    }

    @Test
    fun `BiometricLockController suppresses only a single background return`() {
        BiometricLockController.resetForTesting()
        assertFalse(BiometricLockController.consumeBackgroundLockSuppression())

        BiometricLockController.suppressNextBackgroundLock()
        assertTrue(BiometricLockController.consumeBackgroundLockSuppression())
        assertFalse(BiometricLockController.consumeBackgroundLockSuppression())
    }
}

