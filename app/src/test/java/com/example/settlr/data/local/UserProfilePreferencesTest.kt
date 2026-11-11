package com.example.settlr.data.local

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class UserProfilePreferencesTest {

    @Test
    fun `normalizeAndValidatePhone formats 9-digit Polish number`() {
        val result = UserProfilePreferences.normalizeAndValidatePhone("501234567")
        assertTrue(result.isSuccess)
        assertEquals("+48 501 234 567", result.getOrNull())
    }

    @Test
    fun `normalizeAndValidatePhone formats +48 number with spaces and dashes`() {
        val result = UserProfilePreferences.normalizeAndValidatePhone("+48 501-234-567")
        assertTrue(result.isSuccess)
        assertEquals("+48 501 234 567", result.getOrNull())
    }

    @Test
    fun `normalizeAndValidatePhone converts 00 prefix to international format`() {
        val result = UserProfilePreferences.normalizeAndValidatePhone("0048 501 234 567")
        assertTrue(result.isSuccess)
        assertEquals("+48 501 234 567", result.getOrNull())
    }

    @Test
    fun `normalizeAndValidatePhone rejects too short or blank input`() {
        assertTrue(UserProfilePreferences.normalizeAndValidatePhone("").isFailure)
        assertTrue(UserProfilePreferences.normalizeAndValidatePhone("12345").isFailure)
        assertTrue(UserProfilePreferences.normalizeAndValidatePhone("abc123456").isFailure)
    }

    @Test
    fun `normalizeAndValidateIban prepends PL to 26-digit NRB`() {
        val result = UserProfilePreferences.normalizeAndValidateIban("84 1050 1025 1000 0090 3014 9201")
        assertTrue(result.isSuccess)
        assertEquals("PL84105010251000009030149201", result.getOrNull())
    }

    @Test
    fun `normalizeAndValidateIban accepts valid PL and foreign IBAN`() {
        val pl = UserProfilePreferences.normalizeAndValidateIban("pl84105010251000009030149201")
        assertTrue(pl.isSuccess)
        assertEquals("PL84105010251000009030149201", pl.getOrNull())

        val de = UserProfilePreferences.normalizeAndValidateIban("DE89 3704 0044 0532 0130 00")
        assertTrue(de.isSuccess)
        assertEquals("DE89370400440532013000", de.getOrNull())
    }

    @Test
    fun `normalizeAndValidateIban rejects invalid length`() {
        assertTrue(UserProfilePreferences.normalizeAndValidateIban("").isFailure)
        assertTrue(UserProfilePreferences.normalizeAndValidateIban("PL1234").isFailure)
    }

    @Test
    fun `formatIbanForDisplay masks middle digits`() {
        assertEquals("Nie ustawiono", UserProfilePreferences.formatIbanForDisplay(""))
        assertEquals(
            "PL 84 1050 •••• 9201",
            UserProfilePreferences.formatIbanForDisplay("PL84105010251000009030149201")
        )
        assertEquals(
            "DE89 •••• 3000",
            UserProfilePreferences.formatIbanForDisplay("DE89370400440532013000")
        )
    }

    @Test
    fun `formatIbanForInput groups IBAN in blocks of 4`() {
        assertEquals("", UserProfilePreferences.formatIbanForInput("   "))
        assertEquals(
            "PL84 1050 1025 1000 0090 3014 9201",
            UserProfilePreferences.formatIbanForInput("pl84105010251000009030149201")
        )
    }

    @Test
    fun `currencyDisplayName and currencyFullLabel format supported currencies`() {
        assertEquals("PLN (Polski złoty)", UserProfilePreferences.currencyDisplayName("PLN"))
        assertEquals("USD (Dolar amerykański)", UserProfilePreferences.currencyDisplayName("USD"))
        assertEquals("EUR (Euro)", UserProfilePreferences.currencyDisplayName("EUR"))
        assertEquals("Polski złoty", UserProfilePreferences.currencyFullLabel("PLN"))
        assertEquals("Dolar amerykański", UserProfilePreferences.currencyFullLabel("USD"))
        assertEquals("Euro", UserProfilePreferences.currencyFullLabel("EUR"))
    }
}

