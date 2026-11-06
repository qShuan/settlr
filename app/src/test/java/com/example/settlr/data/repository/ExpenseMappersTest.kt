package com.example.settlr.data.repository

import com.example.settlr.data.model.GroupDashboardState
import com.example.settlr.data.model.epochDayOf
import com.example.settlr.data.remote.ExpenseDto
import com.example.settlr.data.remote.ExpenseSplitDto
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigDecimal

class ExpenseMappersTest {

    private val today = epochDayOf(2026, 11, 6)
    private val group = GroupDashboardState(
        id = "g1", groupName = "Tatry", currency = "PLN",
        userBalance = 0.0, totalGroupExpenses = 0.0, userContributions = 0.0
    )

    private fun expense(
        id: String,
        paidBy: String,
        amount: String,
        splits: Map<String, String>,
        createdAt: String = "2026-11-06T10:00:00+00:00",
        category: String? = "Jedzenie",
        currency: String? = "PLN"
    ) = ExpenseDto(
        id = id, groupId = "g1", paidBy = paidBy, title = "Wydatek $id", amount = BigDecimal(amount),
        currency = currency, category = category, createdAt = createdAt,
        splits = splits.map { (user, share) -> ExpenseSplitDto(expenseId = id, userId = user, shareAmount = BigDecimal(share)) }
    )

    @Test
    fun noExpenses_resetsTotalsToZero() {
        val result = group.copy(userBalance = 5.0, totalGroupExpenses = 9.0).withExpenses(emptyList(), "me", emptyMap(), today)
        assertEquals(0.0, result.totalGroupExpenses, 0.0)
        assertEquals(0.0, result.userContributions, 0.0)
        assertEquals(0.0, result.userBalance, 0.0)
        assertTrue(result.expenses.isEmpty())
    }

    @Test
    fun iPaidForEveryone_balanceIsWhatOthersOweMe() {
        val result = group.withExpenses(
            listOf(expense("e1", "me", "90.00", mapOf("me" to "30.00", "a" to "30.00", "b" to "30.00"))),
            "me", emptyMap(), today
        )
        assertEquals(90.0, result.totalGroupExpenses, 0.001)
        assertEquals(90.0, result.userContributions, 0.001)
        assertEquals(60.0, result.userBalance, 0.001)
    }

    @Test
    fun someoneElsePaid_myBalanceIsNegativeShare() {
        val result = group.withExpenses(
            listOf(expense("e1", "a", "50.00", mapOf("me" to "20.00", "a" to "30.00"))),
            "me", emptyMap(), today
        )
        assertEquals(0.0, result.userContributions, 0.001)
        assertEquals(-20.0, result.userBalance, 0.001)
    }

    @Test
    fun iPaidButAmNotInSplit_balanceIsFullAmount() {
        val result = group.withExpenses(
            listOf(expense("e1", "me", "40.00", mapOf("a" to "40.00"))),
            "me", emptyMap(), today
        )
        assertEquals(40.0, result.userBalance, 0.001)
    }

    @Test
    fun multipleExpenses_areSummedWithoutFloatingPointDrift() {
        val expenses = (1..10).map { expense("e$it", "me", "0.10", mapOf("a" to "0.10")) }
        val result = group.withExpenses(expenses, "me", emptyMap(), today)
        assertEquals(1.0, result.totalGroupExpenses, 0.0)
        assertEquals(1.0, result.userBalance, 0.0)
    }

    @Test
    fun noCurrentUser_totalsOnlyGroupSum() {
        val result = group.withExpenses(listOf(expense("e1", "a", "10.00", mapOf("a" to "10.00"))), null, emptyMap(), today)
        assertEquals(10.0, result.totalGroupExpenses, 0.001)
        assertEquals(0.0, result.userContributions, 0.0)
        assertEquals(0.0, result.userBalance, 0.0)
    }

    @Test
    fun expenseItems_areMappedForTheList() {
        val result = group.withExpenses(
            listOf(
                expense("e1", "a", "1200.00", mapOf("a" to "1200.00"), createdAt = "2026-11-05T10:00:00Z", category = "Nocleg"),
                expense("e2", "me", "12.50", mapOf("me" to "12.50"), createdAt = "2026-11-06T09:00:00Z", category = null)
            ),
            "me", mapOf("a" to "Kasia M."), today
        )

        // newest first
        assertEquals(listOf("e2", "e1"), result.expenses.map { it.id })

        val mine = result.expenses[0]
        assertEquals("Wydatek e2", mine.title)
        assertEquals("Ty", mine.paidBy)
        assertEquals("12,50 zł", mine.amount)
        assertEquals("Dzisiaj", mine.date)
        assertEquals("Inne", mine.category)

        val theirs = result.expenses[1]
        assertEquals("Kasia M.", theirs.paidBy)
        assertEquals("1 200,00 zł", theirs.amount)
        assertEquals("Wczoraj", theirs.date)
        assertEquals("Nocleg", theirs.category)
    }

    @Test
    fun unknownPayer_getsGenericName() {
        val result = group.withExpenses(listOf(expense("e1", "ghost", "1.00", mapOf("ghost" to "1.00"))), "me", emptyMap(), today)
        assertEquals("Użytkownik", result.expenses.single().paidBy)
    }

    @Test
    fun expenseWithoutCurrency_usesGroupCurrency() {
        val result = group.copy(currency = "EUR")
            .withExpenses(listOf(expense("e1", "me", "5.00", mapOf("me" to "5.00"), currency = null)), "me", emptyMap(), today)
        assertEquals("5,00 €", result.expenses.single().amount)
    }

    @Test
    fun otherGroupFields_areLeftUntouched() {
        val result = group.copy(memberCount = 7, emoji = "🍕").withExpenses(emptyList(), "me", emptyMap(), today)
        assertEquals(7, result.memberCount)
        assertEquals("🍕", result.emoji)
        assertEquals("Tatry", result.groupName)
    }
}
