package com.example.settlr.data.repository

import com.example.settlr.data.model.GroupDashboardState
import com.example.settlr.data.model.epochDayOf
import com.example.settlr.data.remote.ExpenseDto
import com.example.settlr.data.remote.ExpensePayerDto
import com.example.settlr.data.remote.ExpenseSplitDto
import org.junit.Assert.assertEquals
import org.junit.Test
import java.math.BigDecimal

/** Expenses paid by several people: totals, my balance, pairwise balances and the list label. */
class MultiPayerBalancesTest {

    private val today = epochDayOf(2026, 11, 6)
    private val group = GroupDashboardState(id = "g1", groupName = "G", currency = "PLN", userBalance = 0.0, totalGroupExpenses = 0.0, userContributions = 0.0)

    private fun expense(amount: String, payers: Map<String, String>, splits: Map<String, String>, paidBy: String = payers.keys.first()) =
        ExpenseDto(
            id = "e-$amount", groupId = "g1", paidBy = paidBy, title = "W", amount = BigDecimal(amount),
            payers = payers.map { (u, a) -> ExpensePayerDto(expenseId = "e", userId = u, amount = BigDecimal(a)) },
            splits = splits.map { (u, s) -> ExpenseSplitDto(expenseId = "e", userId = u, shareAmount = BigDecimal(s)) }
        )

    @Test
    fun paidCents_usesPayersOrFallsBackToPaidBy() {
        assertEquals(mapOf("me" to 6000L, "a" to 4000L), expense("100.00", mapOf("me" to "60.00", "a" to "40.00"), emptyMap()).paidCents())
        val single = ExpenseDto(id = "e", groupId = "g", paidBy = "a", title = "T", amount = BigDecimal("12.50"))
        assertEquals(mapOf("a" to 1250L), single.paidCents())
        assertEquals(mapOf("a" to 1250L), single.copy(payers = emptyList()).paidCents())
    }

    @Test
    fun myContributionAndBalance_countOnlyMyPart() {
        // 100 zł: I paid 60, Kasia 40; split equally -> my share 50, balance +10
        val result = group.withExpenses(
            listOf(expense("100.00", mapOf("me" to "60.00", "a" to "40.00"), mapOf("me" to "50.00", "a" to "50.00"))),
            "me", mapOf("a" to "Kasia"), today
        )
        assertEquals(60.0, result.userContributions, 0.001)
        assertEquals(10.0, result.userBalance, 0.001)
        assertEquals(100.0, result.totalGroupExpenses, 0.001)
    }

    @Test
    fun pairwiseBalance_sharesOwedProportionallyToPayments() {
        // 100 zł: I paid 60, a paid 40; shares me 50, a 50.
        // a owes me 50 * 60/100 = 30; I owe a 50 * 40/100 = 20 -> a owes me 10
        val net = netBalanceCents(
            listOf(expense("100.00", mapOf("me" to "60.00", "a" to "40.00"), mapOf("me" to "50.00", "a" to "50.00"))),
            emptyList(), "me"
        )
        assertEquals(mapOf("a" to 1000L), net)
    }

    @Test
    fun pairwiseBalance_thirdPersonOwesBothPayers() {
        // 90 zł: me 60, a 30; b alone consumes all -> b owes me 60, b owes a 30
        val net = netBalanceCents(
            listOf(expense("90.00", mapOf("me" to "60.00", "a" to "30.00"), mapOf("b" to "90.00"))),
            emptyList(), "me"
        )
        assertEquals(mapOf("b" to 6000L), net)
    }

    @Test
    fun pairwiseBalance_singlePayerUnchanged() {
        val net = netBalanceCents(
            listOf(expense("90.00", mapOf("me" to "90.00"), mapOf("me" to "30.00", "a" to "30.00", "b" to "30.00"))),
            emptyList(), "me"
        )
        assertEquals(mapOf("a" to 3000L, "b" to 3000L), net)
    }

    @Test
    fun listLabel_namesAllPayers() {
        fun label(payers: Map<String, String>) = group.withExpenses(
            listOf(expense("90.00", payers, emptyMap())), "me", mapOf("a" to "Kasia", "b" to "Tomek"), today
        ).expenses.single().paidBy

        assertEquals("Ty", label(mapOf("me" to "90.00")))
        assertEquals("Ty i Kasia", label(mapOf("me" to "50.00", "a" to "40.00")))
        assertEquals("Kasia i Ty", label(mapOf("a" to "50.00", "me" to "40.00")))
        assertEquals("Tomek +2", label(mapOf("b" to "50.00", "me" to "20.00", "a" to "20.00")))
    }
}
