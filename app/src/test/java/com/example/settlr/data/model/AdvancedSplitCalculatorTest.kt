package com.example.settlr.data.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Adjusted (equal + corrections), itemized splits and multiple payers. */
class AdvancedSplitCalculatorTest {

    private fun success(result: SplitResult): List<ExpenseShare> {
        assertTrue("Expected success but got $result", result is SplitResult.Success)
        return (result as SplitResult.Success).shares
    }

    private fun failure(result: SplitResult): SplitError {
        assertTrue("Expected failure but got $result", result is SplitResult.Failure)
        return (result as SplitResult.Failure).error
    }

    private fun amounts(shares: List<ExpenseShare>) = shares.associate { it.userId to it.amountCents }

    // ---------- ADJUSTMENT ----------

    @Test
    fun adjusted_extraForOnePerson_restSplitEqually() {
        // 100 zł, Tomek +10 zł for drinks: remaining 90 split by 3 -> 30 each, Tomek 40
        val shares = success(ExpenseSplitCalculator.split(10000, SplitInput.Adjusted(mapOf("a" to 0L, "b" to 0L, "t" to 1000L))))
        assertEquals(mapOf("a" to 3000L, "b" to 3000L, "t" to 4000L), amounts(shares))
        assertEquals(1000L, shares.first { it.userId == "t" }.adjustment)
        assertEquals(0L, shares.first { it.userId == "a" }.adjustment)
    }

    @Test
    fun adjusted_discountForOnePerson() {
        // 90 zł, a -15 zł: remaining 105 split by 3 = 35, a pays 20
        val shares = success(ExpenseSplitCalculator.split(9000, SplitInput.Adjusted(mapOf("a" to -1500L, "b" to 0L, "c" to 0L))))
        assertEquals(mapOf("a" to 2000L, "b" to 3500L, "c" to 3500L), amounts(shares))
    }

    @Test
    fun adjusted_noCorrections_behavesLikeEqual() {
        val shares = success(ExpenseSplitCalculator.split(1000, SplitInput.Adjusted(mapOf("a" to 0L, "b" to 0L, "c" to 0L))))
        assertEquals(listOf(334L, 333L, 333L), shares.map { it.amountCents })
    }

    @Test
    fun adjusted_leftoverCentsGoToFirstParticipants() {
        val shares = success(ExpenseSplitCalculator.split(1001, SplitInput.Adjusted(mapOf("a" to 0L, "b" to 0L, "c" to 1L))))
        assertEquals(1001L, shares.sumOf { it.amountCents })
        assertEquals(mapOf("a" to 334L, "b" to 333L, "c" to 334L), amounts(shares))
    }

    @Test
    fun adjusted_correctionsCanCoverWholeAmount() {
        val shares = success(ExpenseSplitCalculator.split(5000, SplitInput.Adjusted(mapOf("a" to 5000L, "b" to 0L))))
        assertEquals(mapOf("a" to 5000L, "b" to 0L), amounts(shares))
    }

    @Test
    fun adjusted_correctionMakingSomeoneNegative_fails() {
        // 30 zł, a +40: remaining -10 split by 2 = -5 -> b would pay -5
        assertEquals(
            SplitError.NegativeShare("b"),
            failure(ExpenseSplitCalculator.split(3000, SplitInput.Adjusted(mapOf("a" to 4000L, "b" to 0L))))
        )
    }

    @Test
    fun adjusted_discountLargerThanShare_fails() {
        assertEquals(
            SplitError.NegativeShare("a"),
            failure(ExpenseSplitCalculator.split(2000, SplitInput.Adjusted(mapOf("a" to -3000L, "b" to 0L))))
        )
    }

    @Test
    fun adjusted_noParticipants_fails() {
        assertEquals(SplitError.NoParticipants, failure(ExpenseSplitCalculator.split(100, SplitInput.Adjusted(emptyMap()))))
    }

    // ---------- ITEMIZED ----------

    private fun item(name: String, cents: Long, vararg users: String) = ExpenseItem(name, cents, users.toList())

    @Test
    fun itemized_eachItemSplitAmongItsParticipants() {
        // pizza 90 for a,b,c (30 each), beer 20 for b,c (10 each)
        val shares = success(
            ExpenseSplitCalculator.split(11000, SplitInput.Itemized(listOf(item("Pizza", 9000, "a", "b", "c"), item("Piwo", 2000, "b", "c"))))
        )
        assertEquals(mapOf("a" to 3000L, "b" to 4000L, "c" to 4000L), amounts(shares))
    }

    @Test
    fun itemized_participantOrderFollowsFirstAppearance() {
        val shares = success(
            ExpenseSplitCalculator.split(300, SplitInput.Itemized(listOf(item("x", 100, "c"), item("y", 200, "a", "c"))))
        )
        assertEquals(listOf("c", "a"), shares.map { it.userId })
    }

    @Test
    fun itemized_indivisibleItems_sumStillMatchesTotal() {
        val shares = success(
            ExpenseSplitCalculator.split(
                200,
                SplitInput.Itemized(listOf(item("x", 100, "a", "b", "c"), item("y", 100, "a", "b", "c")))
            )
        )
        assertEquals(200L, shares.sumOf { it.amountCents })
        assertEquals(mapOf("a" to 67L, "b" to 67L, "c" to 66L), amounts(shares))
    }

    @Test
    fun itemized_duplicatedParticipantInItemCountsOnce() {
        val shares = success(ExpenseSplitCalculator.split(100, SplitInput.Itemized(listOf(item("x", 100, "a", "a", "b")))))
        assertEquals(mapOf("a" to 50L, "b" to 50L), amounts(shares))
    }

    @Test
    fun itemized_itemsNotSummingToTotal_fails() {
        assertEquals(
            SplitError.ItemsSumMismatch(expectedCents = 10000, actualCents = 9000),
            failure(ExpenseSplitCalculator.split(10000, SplitInput.Itemized(listOf(item("Pizza", 9000, "a")))))
        )
    }

    @Test
    fun itemized_itemWithoutParticipants_fails() {
        assertEquals(
            SplitError.ItemWithoutParticipants(1),
            failure(ExpenseSplitCalculator.split(200, SplitInput.Itemized(listOf(item("x", 100, "a"), item("y", 100)))))
        )
    }

    @Test
    fun itemized_nonPositiveItemAmount_fails() {
        assertEquals(
            SplitError.InvalidItem(0),
            failure(ExpenseSplitCalculator.split(100, SplitInput.Itemized(listOf(item("x", 0, "a"), item("y", 100, "a")))))
        )
    }

    @Test
    fun itemized_noItems_fails() {
        assertEquals(SplitError.NoItems, failure(ExpenseSplitCalculator.split(100, SplitInput.Itemized(emptyList()))))
    }

    // ---------- payers ----------

    @Test
    fun payers_amountsMatchingTotal_areAccepted() {
        val payers = success(ExpenseSplitCalculator.validatePayers(10000, mapOf("a" to 6000L, "b" to 4000L)))
        assertEquals(mapOf("a" to 6000L, "b" to 4000L), amounts(payers))
    }

    @Test
    fun payers_sumMismatch_fails() {
        assertEquals(
            SplitError.ExactSumMismatch(expectedCents = 10000, actualCents = 9000),
            failure(ExpenseSplitCalculator.validatePayers(10000, mapOf("a" to 6000L, "b" to 3000L)))
        )
    }

    @Test
    fun payers_zeroAmountsDropped_andEmptyFails() {
        assertEquals(listOf("a"), success(ExpenseSplitCalculator.validatePayers(100, mapOf("a" to 100L, "b" to 0L))).map { it.userId })
        assertEquals(SplitError.NoParticipants, failure(ExpenseSplitCalculator.validatePayers(100, mapOf("a" to 0L))))
    }

    // ---------- methods ----------

    @Test
    fun newMethods_haveApiValuesAndGroupDefaultSupport() {
        assertEquals("adjustment", SplitMethod.ADJUSTMENT.apiValue)
        assertEquals("itemized", SplitMethod.ITEMIZED.apiValue)
        assertEquals(SplitMethod.ADJUSTMENT, SplitInput.Adjusted(emptyMap()).method)
        assertEquals(SplitMethod.ITEMIZED, SplitInput.Itemized(emptyList()).method)
        assertEquals(
            setOf(SplitMethod.EQUAL, SplitMethod.PERCENT, SplitMethod.SHARES),
            SplitMethod.entries.filter { it.canBeGroupDefault }.toSet()
        )
    }
}
