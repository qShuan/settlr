package com.example.settlr.data.remote

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PasswordRecoveryLinkTest {

    @Test
    fun recoveryFragment_returnsTokens() {
        val parsed = parsePasswordRecoveryLink(
            "settlr://reset-password#access_token=abc.def&expires_in=3600&refresh_token=r%2B1&token_type=bearer&type=recovery"
        )

        assertEquals(PasswordRecoveryLink.Tokens("abc.def", "r+1", 3600L), parsed)
    }

    @Test
    fun errorFragment_returnsFailure() {
        val parsed = parsePasswordRecoveryLink(
            "settlr://reset-password#error=access_denied&error_code=otp_expired&error_description=Email+link+is+invalid+or+has+expired"
        )

        assertTrue(parsed is PasswordRecoveryLink.Failed)
    }

    @Test
    fun otherLinksOrNonRecoveryTokens_areIgnored() {
        assertNull(parsePasswordRecoveryLink(null))
        assertNull(parsePasswordRecoveryLink("https://example.com/#access_token=x&type=recovery"))
        assertNull(parsePasswordRecoveryLink("settlr://reset-password#access_token=x&type=signup"))
        assertNull(parsePasswordRecoveryLink("settlr://reset-password"))
    }
}
