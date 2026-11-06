package com.example.settlr.data.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigDecimal

class ExpenseSplitCalculatorTest {

    private fun success(result: SplitResult): List<ExpenseShare> {
        assertTrue("Expected success but got $result", result is SplitResult.Success)
        return (result as SplitResult.Success).shares
    }

    private fun failure(result: SplitResult): SplitError {
        assertTrue("Expected failure but got $result", result is SplitResult.Failure)
        return (result as SplitResult.Failure).error
    }

    private fun amounts(shares: List<ExpenseShare>) = shares.associate { it.userId to it.amountCents }

    private fun pct(value: String) = BigDecimal(value)

    // ---------- EQUAL ----------

    @Test
    fun equal_divisibleAmount_splitsEvenly() {
        val shares = success(ExpenseSplitCalculator.split(3000, SplitInput.Equal(listOf("a", "b", "c"))))
        assertEquals(mapOf("a" to 1000L, "b" to 1000L, "c" to 1000L), amounts(shares))
    }

    @Test
    fun equal_indivisibleAmount_givesLeftoverCentsToFirstParticipants() {
        val shares = success(ExpenseSplitCalculator.split(1000, SplitInput.Equal(listOf("a", "b", "c"))))
        assertEquals(listOf(334L, 333L, 333L), shares.map { it.amountCents })
        assertEquals(1000L, shares.sumOf { it.amountCents })
    }

    @Test
    fun equal_keepsParticipantOrder() {
        val shares = success(ExpenseSplitCalculator.split(200, SplitInput.Equal(listOf("z", "a"))))
        assertEquals(listOf("z", "a"), shares.map { it.userId })
    }

    @Test
    fun equal_singleParticipant_getsWholeAmount() {
        val shares = success(ExpenseSplitCalculator.split(1234, SplitInput.Equal(listOf("a"))))
        assertEquals(listOf(1234L), shares.map { it.amountCents })
    }

    @Test
    fun equal_moreParticipantsThanCents_includesZeroShares() {
        val shares = success(ExpenseSplitCalculator.split(2, SplitInput.Equal(listOf("a", "b", "c"))))
        assertEquals(listOf(1L, 1L, 0L), shares.map { it.amountCents })
    }

    @Test
    fun equal_hasNoPercentOrWeight() {
        val share = success(ExpenseSplitCalculator.split(100, SplitInput.Equal(listOf("a")))).single()
        assertNull(share.percent)
        assertNull(share.weight)
    }

    @Test
    fun equal_noParticipants_fails() {
        assertEquals(SplitError.NoParticipants, failure(ExpenseSplitCalculator.split(100, SplitInput.Equal(emptyList()))))
    }

    @Test
    fun equal_duplicateParticipant_fails() {
        assertEquals(
            SplitError.DuplicateParticipant("a"),
            failure(ExpenseSplitCalculator.split(100, SplitInput.Equal(listOf("a", "b", "a"))))
        )
    }

    // ---------- total validation (all methods) ----------

    @Test
    fun zeroOrNegativeTotal_fails() {
        assertEquals(SplitError.InvalidTotal, failure(ExpenseSplitCalculator.split(0, SplitInput.Equal(listOf("a")))))
        assertEquals(SplitError.InvalidTotal, failure(ExpenseSplitCalculator.split(-5, SplitInput.Exact(mapOf("a" to -5L)))))
    }

    // ---------- EXACT ----------

    @Test
    fun exact_matchingSum_usesGivenAmounts() {
        val shares = success(ExpenseSplitCalculator.split(5000, SplitInput.Exact(mapOf("a" to 3000L, "b" to 2000L))))
        assertEquals(mapOf("a" to 3000L, "b" to 2000L), amounts(shares))
    }

    @Test
    fun exact_sumTooLow_failsWithBothSums() {
        assertEquals(
            SplitError.ExactSumMismatch(expectedCents = 5000, actualCents = 4999),
            failure(ExpenseSplitCalculator.split(5000, SplitInput.Exact(mapOf("a" to 2999L, "b" to 2000L))))
        )
    }

    @Test
    fun exact_sumTooHigh_fails() {
        val error = failure(ExpenseSplitCalculator.split(100, SplitInput.Exact(mapOf("a" to 101L))))
        assertEquals(SplitError.ExactSumMismatch(expectedCents = 100, actualCents = 101), error)
    }

    @Test
    fun exact_zeroAmounts_areDroppedFromShares() {
        val shares = success(ExpenseSplitCalculator.split(100, SplitInput.Exact(mapOf("a" to 100L, "b" to 0L))))
        assertEquals(listOf("a"), shares.map { it.userId })
    }

    @Test
    fun exact_allZero_failsAsNoParticipants() {
        assertEquals(
            SplitError.NoParticipants,
            failure(ExpenseSplitCalculator.split(100, SplitInput.Exact(mapOf("a" to 0L))))
        )
    }

    @Test
    fun exact_negativeAmount_fails() {
        assertEquals(
            SplitError.NegativeValue("b"),
            failure(ExpenseSplitCalculator.split(100, SplitInput.Exact(mapOf("a" to 150L, "b" to -50L))))
        )
    }

    // ---------- PERCENT ----------

    @Test
    fun percent_exactPercentages_splitAccordingly() {
        val shares = success(
            ExpenseSplitCalculator.split(20000, SplitInput.Percent(mapOf("a" to pct("75"), "b" to pct("25"))))
        )
        assertEquals(mapOf("a" to 15000L, "b" to 5000L), amounts(shares))
        assertEquals(0, pct("75").compareTo(shares.first { it.userId == "a" }.percent))
    }

    @Test
    fun percent_roundingLeftover_goesToLargestRemainder() {
        // 1001 * 50% = 500.5, 1001 * 30% = 300.3, 1001 * 20% = 200.2 -> floors 500/300/200, 1 cent left for "a"
        val shares = success(
            ExpenseSplitCalculator.split(
                1001,
                SplitInput.Percent(mapOf("a" to pct("50"), "b" to pct("30"), "c" to pct("20")))
            )
        )
        assertEquals(mapOf("a" to 501L, "b" to 300L, "c" to 200L), amounts(shares))
    }

    @Test
    fun percent_equalRemainders_tieBrokenByOrder() {
        val third = pct("33.33")
        val shares = success(
            ExpenseSplitCalculator.split(100, SplitInput.Percent(mapOf("a" to third, "b" to third, "c" to pct("33.34"))))
        )
        assertEquals(100L, shares.sumOf { it.amountCents })
        assertEquals(mapOf("a" to 33L, "b" to 33L, "c" to 34L), amounts(shares))
    }

    @Test
    fun percent_decimalPercentages_sumTo100() {
        val shares = success(
            ExpenseSplitCalculator.split(10000, SplitInput.Percent(mapOf("a" to pct("12.5"), "b" to pct("87.5"))))
        )
        assertEquals(mapOf("a" to 1250L, "b" to 8750L), amounts(shares))
    }

    @Test
    fun percent_sumNot100_fails() {
        val error = failure(
            ExpenseSplitCalculator.split(100, SplitInput.Percent(mapOf("a" to pct("60"), "b" to pct("30"))))
        )
        assertTrue(error is SplitError.PercentSumNot100)
        assertEquals(0, pct("90").compareTo((error as SplitError.PercentSumNot100).actual))
    }

    @Test
    fun percent_sumOver100_fails() {
        val error = failure(
            ExpenseSplitCalculator.split(100, SplitInput.Percent(mapOf("a" to pct("60"), "b" to pct("50"))))
        )
        assertTrue(error is SplitError.PercentSumNot100)
    }

    @Test
    fun percent_negativeValue_fails() {
        assertEquals(
            SplitError.NegativeValue("b"),
            failure(ExpenseSplitCalculator.split(100, SplitInput.Percent(mapOf("a" to pct("110"), "b" to pct("-10")))))
        )
    }

    @Test
    fun percent_zeroPercentParticipant_isDropped() {
        val shares = success(
            ExpenseSplitCalculator.split(100, SplitInput.Percent(mapOf("a" to pct("100"), "b" to pct("0"))))
        )
        assertEquals(listOf("a"), shares.map { it.userId })
    }

    @Test
    fun percent_empty_failsAsNoParticipants() {
        assertEquals(SplitError.NoParticipants, failure(ExpenseSplitCalculator.split(100, SplitInput.Percent(emptyMap()))))
    }

    // ---------- SHARES (weights) ----------

    @Test
    fun shares_weights_splitProportionally() {
        val shares = success(
            ExpenseSplitCalculator.split(9000, SplitInput.Shares(mapOf("a" to pct("2"), "b" to pct("1"))))
        )
        assertEquals(mapOf("a" to 6000L, "b" to 3000L), amounts(shares))
        assertEquals(0, pct("2").compareTo(shares.first { it.userId == "a" }.weight))
    }

    @Test
    fun shares_indivisible_sumAlwaysMatchesTotal() {
        val shares = success(
            ExpenseSplitCalculator.split(1000, SplitInput.Shares(mapOf("a" to pct("1"), "b" to pct("1"), "c" to pct("1"))))
        )
        assertEquals(listOf(334L, 333L, 333L), shares.map { it.amountCents })
    }

    @Test
    fun shares_fractionalWeights_areSupported() {
        val shares = success(
            ExpenseSplitCalculator.split(300, SplitInput.Shares(mapOf("a" to pct("0.5"), "b" to pct("1"))))
        )
        assertEquals(mapOf("a" to 100L, "b" to 200L), amounts(shares))
    }

    @Test
    fun shares_zeroWeightParticipant_isDropped() {
        val shares = success(
            ExpenseSplitCalculator.split(100, SplitInput.Shares(mapOf("a" to pct("1"), "b" to pct("0"))))
        )
        assertEquals(listOf("a"), shares.map { it.userId })
    }

    @Test
    fun shares_allZero_fails() {
        assertEquals(
            SplitError.ZeroTotalWeight,
            failure(ExpenseSplitCalculator.split(100, SplitInput.Shares(mapOf("a" to pct("0"), "b" to pct("0")))))
        )
    }

    @Test
    fun shares_negativeWeight_fails() {
        assertEquals(
            SplitError.NegativeValue("a"),
            failure(ExpenseSplitCalculator.split(100, SplitInput.Shares(mapOf("a" to pct("-1"), "b" to pct("2")))))
        )
    }

    @Test
    fun shares_empty_failsAsNoParticipants() {
        assertEquals(SplitError.NoParticipants, failure(ExpenseSplitCalculator.split(100, SplitInput.Shares(emptyMap()))))
    }

    // ---------- invariants ----------

    @Test
    fun allMethods_sumOfSharesEqualsTotal_forAwkwardAmounts() {
        val totals = listOf(1L, 7L, 99L, 1001L, 33333L, 999_999_999L)
        totals.forEach { total ->
            val inputs = listOf(
                SplitInput.Equal(listOf("a", "b", "c", "d", "e", "f", "g")),
                SplitInput.Percent(mapOf("a" to pct("14.29"), "b" to pct("14.29"), "c" to pct("71.42"))),
                SplitInput.Shares(mapOf("a" to pct("3"), "b" to pct("7"), "c" to pct("11")))
            )
            inputs.forEach { input ->
                val shares = success(ExpenseSplitCalculator.split(total, input))
                assertEquals("total=$total input=$input", total, shares.sumOf { it.amountCents })
                assertTrue(shares.all { it.amountCents >= 0 })
            }
        }
    }

    @Test
    fun splitMethod_apiValues_roundTrip() {
        assertEquals("equal", SplitMethod.EQUAL.apiValue)
        assertEquals("exact", SplitMethod.EXACT.apiValue)
        assertEquals("percent", SplitMethod.PERCENT.apiValue)
        assertEquals("shares", SplitMethod.SHARES.apiValue)
        SplitMethod.entries.forEach { assertEquals(it, SplitMethod.fromApi(it.apiValue)) }
        assertNull(SplitMethod.fromApi("unknown"))
        assertNull(SplitMethod.fromApi(null))
    }

    @Test
    fun splitInput_reportsItsMethod() {
        assertEquals(SplitMethod.EQUAL, SplitInput.Equal(listOf("a")).method)
        assertEquals(SplitMethod.EXACT, SplitInput.Exact(emptyMap()).method)
        assertEquals(SplitMethod.PERCENT, SplitInput.Percent(emptyMap()).method)
        assertEquals(SplitMethod.SHARES, SplitInput.Shares(emptyMap()).method)
    }
}
