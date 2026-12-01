package com.example.settlr.data.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.math.BigDecimal

class MoneyTest {

    // ---------- parseAmountToCents ----------

    @Test
    fun parseAmount_integer() {
        assertEquals(1200L, parseAmountToCents("12"))
    }

    @Test
    fun parseAmount_commaAndDotDecimalSeparators() {
        assertEquals(1250L, parseAmountToCents("12,50"))
        assertEquals(1250L, parseAmountToCents("12.50"))
        assertEquals(1250L, parseAmountToCents("12,5"))
        assertEquals(5L, parseAmountToCents("0,05"))
    }

    @Test
    fun parseAmount_ignoresSurroundingAndGroupingSpaces() {
        assertEquals(120000L, parseAmountToCents("  1 200,00 "))
        assertEquals(120000L, parseAmountToCents("1 200,00"))
        assertEquals(120000L, parseAmountToCents("1 200"))
    }

    @Test
    fun parseAmount_zeroParsesAsZero() {
        assertEquals(0L, parseAmountToCents("0"))
        assertEquals(0L, parseAmountToCents("0,00"))
    }

    @Test
    fun parseAmount_rejectsInvalidInput() {
        listOf("", "   ", "abc", "12zł", "-5", "+5", "12,345", "1.2.3", "1,200.00", ",50", "12,", "1e3", "١٢").forEach {
            assertNull("'$it' should be rejected", parseAmountToCents(it))
        }
    }

    @Test
    fun parseAmount_rejectsAbsurdlyLongNumbersInsteadOfOverflowing() {
        assertNull(parseAmountToCents("99999999999999999999999"))
    }

    // ---------- parseSignedAmountToCents ----------

    @Test
    fun parseSignedAmount_acceptsOptionalSign() {
        assertEquals(1550L, parseSignedAmountToCents("15,50"))
        assertEquals(1500L, parseSignedAmountToCents("+15"))
        assertEquals(-1550L, parseSignedAmountToCents("-15,50"))
        assertEquals(-1000L, parseSignedAmountToCents(" - 10 "))
        assertEquals(-1000L, parseSignedAmountToCents("\u221210"))
    }

    @Test
    fun parseSignedAmount_rejectsInvalidInput() {
        listOf("", "-", "+", "--5", "+-5", "5-", "abc", "-1,234").forEach {
            assertNull("'$it' should be rejected", parseSignedAmountToCents(it))
        }
    }

    // ---------- parseDecimalInput ----------

    @Test
    fun parseDecimal_respectsMaxScale() {
        assertEquals(0, BigDecimal("33.33").compareTo(parseDecimalInput("33,33", maxScale = 2)))
        assertNull(parseDecimalInput("33,333", maxScale = 2))
        assertEquals(0, BigDecimal("1.5").compareTo(parseDecimalInput("1.5", maxScale = 1)))
        assertNull(parseDecimalInput("1.5", maxScale = 0))
        assertEquals(0, BigDecimal("3").compareTo(parseDecimalInput("3", maxScale = 0)))
    }

    // ---------- conversions ----------

    @Test
    fun centsToDecimal_hasTwoDecimalPlaces() {
        assertEquals(BigDecimal("12.50"), centsToDecimal(1250))
        assertEquals(BigDecimal("0.05"), centsToDecimal(5))
        assertEquals(BigDecimal("-1.00"), centsToDecimal(-100))
    }

    @Test
    fun decimalToCents_roundsHalfUp() {
        assertEquals(1250L, decimalToCents(BigDecimal("12.5")))
        assertEquals(1235L, decimalToCents(BigDecimal("12.345")))
        assertEquals(1234L, decimalToCents(BigDecimal("12.344")))
        assertEquals(-100L, decimalToCents(BigDecimal("-1")))
    }

    // ---------- formatMoney ----------

    @Test
    fun formatMoney_usesPolishFormatWithCurrencySymbol() {
        assertEquals("1 200,00 zł", formatMoney(120000, "PLN"))
        assertEquals("0,05 €", formatMoney(5, "EUR"))
        assertEquals("12,50 $", formatMoney(1250, "usd"))
    }

    @Test
    fun formatMoney_groupsThousandsAndMillions() {
        assertEquals("1 234 567,89 zł", formatMoney(123456789, "PLN"))
        assertEquals("999,99 zł", formatMoney(99999, "PLN"))
    }

    @Test
    fun formatMoney_negativeAmounts() {
        assertEquals("-85,00 zł", formatMoney(-8500, "PLN"))
        assertEquals("-1 000,01 zł", formatMoney(-100001, "PLN"))
    }

    @Test
    fun formatMoney_unknownCurrency_showsCode() {
        assertEquals("10,00 GBP", formatMoney(1000, "GBP"))
    }

    // ---------- formatExpenseDate ----------

    private val today = epochDayOf(2026, 11, 6)

    @Test
    fun epochDayOf_knownDates() {
        assertEquals(0L, epochDayOf(1970, 1, 1))
        assertEquals(1L, epochDayOf(1970, 1, 2))
        assertEquals(20454L, epochDayOf(2026, 1, 1))
        assertEquals(epochDayOf(2024, 2, 28) + 1, epochDayOf(2024, 2, 29))
        assertEquals(epochDayOf(2024, 2, 29) + 1, epochDayOf(2024, 3, 1))
    }

    @Test
    fun formatExpenseDate_relativeLabelsForRecentDays() {
        assertEquals("Dzisiaj", formatExpenseDate("2026-11-06T10:15:30.123456+00:00", today))
        assertEquals("Wczoraj", formatExpenseDate("2026-11-05T23:59:59+00:00", today))
        assertEquals("Środa", formatExpenseDate("2026-11-04T00:00:00Z", today))
        assertEquals("Sobota", formatExpenseDate("2026-10-31T12:00:00Z", today))
    }

    @Test
    fun formatExpenseDate_olderDatesUseCalendarFormat() {
        assertEquals("30 października", formatExpenseDate("2026-10-30T12:00:00Z", today))
        assertEquals("1 stycznia 2025", formatExpenseDate("2025-01-01", today))
    }

    @Test
    fun formatExpenseDate_futureDateUsesCalendarFormat() {
        assertEquals("7 listopada", formatExpenseDate("2026-11-07T08:00:00Z", today))
    }

    @Test
    fun formatExpenseDate_missingOrMalformed_returnsEmpty() {
        assertEquals("", formatExpenseDate(null, today))
        assertEquals("", formatExpenseDate("", today))
        assertEquals("", formatExpenseDate("yesterday", today))
        assertEquals("", formatExpenseDate("2026-13-45", today))
    }

    // ---------- categories ----------

    @Test
    fun expenseCategories_containDefaultAndAreUnique() {
        assertEquals("Inne", DEFAULT_EXPENSE_CATEGORY)
        assertEquals(EXPENSE_CATEGORIES.size, EXPENSE_CATEGORIES.toSet().size)
        assertEquals(DEFAULT_EXPENSE_CATEGORY, EXPENSE_CATEGORIES.last())
    }

    @Test
    fun expenseCategories_startWithTheOrderFromTheDesign() {
        assertEquals(listOf("Zakupy", "Jedzenie", "Paliwo", "Bilety", "Nocleg"), EXPENSE_CATEGORIES.take(5))
    }

    @Test
    fun categoryEmoji_everyCategoryHasItsOwnEmoji() {
        assertEquals("🛒", categoryEmoji("Zakupy"))
        assertEquals("🍔", categoryEmoji("Jedzenie"))
        assertEquals("⛽", categoryEmoji("Paliwo"))
        assertEquals("🎟️", categoryEmoji("Bilety"))
        assertEquals("🏠", categoryEmoji("Nocleg"))
        val emojis = EXPENSE_CATEGORIES.map(::categoryEmoji)
        assertEquals(emojis.size, emojis.toSet().size)
    }

    @Test
    fun categoryEmoji_unknownCategory_usesDefaultEmoji() {
        assertEquals(categoryEmoji(DEFAULT_EXPENSE_CATEGORY), categoryEmoji("Kosmos"))
    }

    @Test
    fun formatSignedMoney_usesPolishFormatAndExplicitPlus() {
        assertEquals("+12,30 zł", formatSignedMoney(1230L, "PLN"))
        assertEquals("-1 200,00 €", formatSignedMoney(-120000L, "EUR"))
        assertEquals("0,00 zł", formatSignedMoney(0L, "PLN"))
        assertEquals("-12,30 zł", formatSignedMoney(-12.3, "PLN"))
    }
}
