package com.example.settlr.data.repository

import com.example.settlr.data.model.GroupDashboardState
import com.example.settlr.data.model.SplitMethod
import com.example.settlr.data.model.epochDayOf
import com.example.settlr.data.remote.ExpenseDto
import com.example.settlr.data.remote.ExpenseItemDto
import com.example.settlr.data.remote.ExpensePayerDto
import com.example.settlr.data.remote.ExpenseSplitDto
import com.example.settlr.data.remote.SettlementDto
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

    @Test
    fun expenseDetails_mapDescriptionSplitMethodPayersSharesAndDebts() {
        val dto = ExpenseDto(
            id = "e1",
            groupId = "g1",
            paidBy = "me",
            title = "Kolacja",
            description = "  Włoska knajpa na Krupówkach  ",
            amount = BigDecimal("120.00"),
            currency = "PLN",
            splitMethod = "percent",
            category = "Jedzenie",
            createdAt = "2026-11-06T18:30:00Z",
            splits = listOf(
                ExpenseSplitDto("e1", "me", BigDecimal("60.00"), sharePercent = BigDecimal("50")),
                ExpenseSplitDto("e1", "a", BigDecimal("36.00"), sharePercent = BigDecimal("30")),
                ExpenseSplitDto("e1", "b", BigDecimal("24.00"), sharePercent = BigDecimal("20"))
            )
        )
        val result = group.withExpenses(
            listOf(dto),
            "me",
            mapOf("a" to "Kasia", "b" to "Tomek"),
            today
        )
        val item = result.expenses.single()
        assertEquals("Włoska knajpa na Krupówkach", item.description)
        assertEquals(SplitMethod.PERCENT, item.splitMethod)
        assertEquals(12000L, item.rawAmountCents)
        assertEquals(1, item.payers.size)
        assertEquals("Ty", item.payers.single().name)
        assertEquals(12000L, item.payers.single().amountCents)
        assertEquals(3, item.shares.size)
        assertEquals(BigDecimal("30"), item.shares[1].sharePercent)

        assertEquals(2, item.debts.size)
        assertEquals("Kasia", item.debts[0].fromName)
        assertEquals("Ty", item.debts[0].toName)
        assertEquals(3600L, item.debts[0].amountCents)
        assertTrue(item.debts[0].isToCurrentUser)
        assertEquals("Tomek", item.debts[1].fromName)
        assertEquals("Ty", item.debts[1].toName)
        assertEquals(2400L, item.debts[1].amountCents)
    }

    @Test
    fun multiPayerExpense_computesMinimalExactDebts() {
        val dto = ExpenseDto(
            id = "e2",
            groupId = "g1",
            paidBy = "a",
            title = "Domek",
            amount = BigDecimal("100.00"),
            splitMethod = "equal",
            payers = listOf(
                ExpensePayerDto("e2", "a", BigDecimal("60.00")),
                ExpensePayerDto("e2", "b", BigDecimal("40.00"))
            ),
            splits = listOf(
                ExpenseSplitDto("e2", "a", BigDecimal("25.00")),
                ExpenseSplitDto("e2", "b", BigDecimal("25.00")),
                ExpenseSplitDto("e2", "c", BigDecimal("25.00")),
                ExpenseSplitDto("e2", "me", BigDecimal("25.00"))
            )
        )
        val result = group.withExpenses(
            listOf(dto),
            "me",
            mapOf("a" to "Ania", "b" to "Bartek", "c" to "Celina"),
            today
        )
        val item = result.expenses.single()
        assertEquals(2, item.payers.size)
        assertEquals(5000L, item.debts.sumOf { it.amountCents })
        // Net credits: Ania +3500, Bartek +1500; Net debts: Celina -2500, Ty -2500
        val receivedByAnia = item.debts.filter { it.toUserId == "a" }.sumOf { it.amountCents }
        val receivedByBartek = item.debts.filter { it.toUserId == "b" }.sumOf { it.amountCents }
        val paidByMe = item.debts.filter { it.fromUserId == "me" }.sumOf { it.amountCents }
        assertEquals(3500L, receivedByAnia)
        assertEquals(1500L, receivedByBartek)
        assertEquals(2500L, paidByMe)
    }

    @Test
    fun itemizedExpenseAndSettlement_mapReceiptItemsAndNote() {
        val dto = ExpenseDto(
            id = "e3",
            groupId = "g1",
            paidBy = "me",
            title = "Paragon",
            amount = BigDecimal("50.00"),
            splitMethod = "itemized",
            splits = listOf(
                ExpenseSplitDto("e3", "me", BigDecimal("25.00")),
                ExpenseSplitDto("e3", "a", BigDecimal("25.00"))
            ),
            items = listOf(
                ExpenseItemDto("Pizza", BigDecimal("50.00"), listOf("me", "a"))
            )
        )
        val settlement = SettlementDto(
            id = "s1",
            groupId = "g1",
            fromUserId = "a",
            toUserId = "me",
            amount = BigDecimal("25.00"),
            currency = "PLN",
            status = "settled",
            note = "  Płatność BLIK  ",
            createdAt = "2026-11-06T20:00:00Z"
        )
        val result = group.withExpenses(
            listOf(dto),
            "me",
            mapOf("a" to "Kasia"),
            today,
            settlements = listOf(settlement)
        )
        val receiptItem = result.expenses.single().receiptItems.single()
        assertEquals("Pizza", receiptItem.name)
        assertEquals(5000L, receiptItem.amountCents)
        assertEquals(listOf("Ty", "Kasia"), receiptItem.participantNames)

        val mappedSettlement = result.settlements.single()
        assertEquals("Płatność BLIK", mappedSettlement.note)
        assertEquals("settled", mappedSettlement.status)
    }
}
