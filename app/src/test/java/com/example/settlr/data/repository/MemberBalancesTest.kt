package com.example.settlr.data.repository

import com.example.settlr.data.model.GroupDashboardState
import com.example.settlr.data.model.epochDayOf
import com.example.settlr.data.remote.ExpenseDto
import com.example.settlr.data.remote.ExpenseSplitDto
import com.example.settlr.data.remote.SettlementDto
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigDecimal

/** Per-member balances between the current user ("me") and everyone else in the group. */
class MemberBalancesTest {

    private val names = mapOf("a" to "Kasia M.", "b" to "Tomek", "c" to "Piotr")

    private fun expense(id: String, paidBy: String, amount: String, splits: Map<String, String>) = ExpenseDto(
        id = id, groupId = "g1", paidBy = paidBy, title = "Wydatek $id", amount = BigDecimal(amount),
        splits = splits.map { (user, share) -> ExpenseSplitDto(expenseId = id, userId = user, shareAmount = BigDecimal(share)) }
    )

    private fun settlement(from: String, to: String, amount: String) = SettlementDto(
        id = "s-$from-$to-$amount", groupId = "g1", fromUserId = from, toUserId = to,
        amount = BigDecimal(amount), settledAt = "2026-11-06T10:00:00Z"
    )

    @Test
    fun netBalanceCents_iPaid_othersOweTheirShares() {
        val net = netBalanceCents(
            listOf(expense("e1", "me", "90.00", mapOf("me" to "30.00", "a" to "30.00", "b" to "30.00"))),
            emptyList(), "me"
        )
        assertEquals(mapOf("a" to 3000L, "b" to 3000L), net)
    }

    @Test
    fun netBalanceCents_multipleExpensesAndPayers_areNettedPerPerson() {
        val net = netBalanceCents(
            listOf(
                expense("e1", "me", "90.00", mapOf("me" to "30.00", "a" to "30.00", "b" to "30.00")),
                expense("e2", "a", "60.00", mapOf("me" to "20.00", "a" to "20.00", "b" to "20.00")),
                expense("e3", "b", "100.00", mapOf("me" to "50.00", "b" to "50.00"))
            ),
            emptyList(), "me"
        )
        // a: +30 − 20 = +10; b: +30 − 50 = −20
        assertEquals(mapOf("a" to 1000L, "b" to -2000L), net)
    }

    @Test
    fun netBalanceCents_expensesBetweenOthers_doNotAffectMe() {
        val net = netBalanceCents(
            listOf(expense("e1", "a", "40.00", mapOf("a" to "20.00", "c" to "20.00"))),
            emptyList(), "me"
        )
        assertTrue(net.isEmpty())
    }

    @Test
    fun netBalanceCents_unevenCentSplits_areExact() {
        // 100,00 split three ways by the calculator: 33,34 / 33,33 / 33,33
        val expenses = listOf(expense("e1", "me", "100.00", mapOf("me" to "33.34", "a" to "33.33", "b" to "33.33"))) +
            (1..10).map { expense("x$it", "a", "0.10", mapOf("me" to "0.10")) }
        val net = netBalanceCents(expenses, emptyList(), "me")
        assertEquals(mapOf("a" to 3233L, "b" to 3333L), net)
    }

    @Test
    fun netBalanceCents_settlementsReduceDebtsInBothDirections() {
        val net = netBalanceCents(
            listOf(
                expense("e1", "me", "90.00", mapOf("me" to "30.00", "a" to "30.00", "b" to "30.00")),
                expense("e2", "c", "40.00", mapOf("me" to "40.00"))
            ),
            listOf(
                settlement(from = "a", to = "me", amount = "30.00"), // a paid me back fully
                settlement(from = "b", to = "me", amount = "10.00"), // b paid part
                settlement(from = "me", to = "c", amount = "15.50"), // I paid c part
                settlement(from = "a", to = "b", amount = "99.00") // not mine
            ),
            "me"
        )
        assertEquals(mapOf("a" to 0L, "b" to 2000L, "c" to -2450L), net)
    }

    @Test
    fun netBalanceCents_noCurrentUser_isEmpty() {
        val net = netBalanceCents(listOf(expense("e1", "a", "10.00", mapOf("b" to "10.00"))), emptyList(), null)
        assertTrue(net.isEmpty())
    }

    @Test
    fun memberBalances_mapsStatusAmountAndNames_sortedByDebtThenSettled() {
        val items = memberBalances(mapOf("c" to 0L, "a" to 3000L, "b" to -1250L, "ghost" to 500L), names, "PLN")

        assertEquals(listOf("a", "b", "ghost", "c"), items.map { it.id })

        val a = items[0]
        assertEquals("Kasia M.", a.name)
        assertEquals("KM", a.initial)
        assertEquals("K", a.badgeLetter)
        assertEquals("jest Ci winien", a.statusText)
        assertEquals("+30,00 zł", a.amountText)
        assertFalse(a.isSettled)
        assertTrue(a.canRemind)

        val b = items[1]
        assertEquals("jesteś winien", b.statusText)
        assertEquals("-12,50 zł", b.amountText)
        assertFalse(b.isSettled)
        assertFalse(b.canRemind)

        assertEquals("Użytkownik", items[2].name)

        val c = items[3]
        assertEquals("Rozliczone", c.statusText)
        assertEquals("0,00 zł", c.amountText)
        assertTrue(c.isSettled)
        assertFalse(c.canRemind)
    }

    @Test
    fun withExpenses_fillsBalancesAndAppliesSettlementsToMyBalance() {
        val group = GroupDashboardState(id = "g1", currency = "PLN", userBalance = 0.0, totalGroupExpenses = 0.0, userContributions = 0.0)
        val result = group.withExpenses(
            listOf(expense("e1", "me", "90.00", mapOf("me" to "30.00", "a" to "30.00", "b" to "30.00"))),
            "me", names, epochDayOf(2026, 11, 6),
            settlements = listOf(settlement(from = "a", to = "me", amount = "30.00"))
        )

        assertEquals(30.0, result.userBalance, 0.001)
        assertEquals(listOf("b" to "+30,00 zł", "a" to "0,00 zł"), result.balances.map { it.id to it.amountText })
        // sum of per-member balances equals my balance
        assertEquals(3000L, netBalanceCents(listOf(expense("e1", "me", "90.00", mapOf("me" to "30.00", "a" to "30.00", "b" to "30.00"))),
            listOf(settlement("a", "me", "30.00")), "me").values.sum())
    }
}
