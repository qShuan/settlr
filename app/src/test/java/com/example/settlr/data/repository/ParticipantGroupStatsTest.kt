package com.example.settlr.data.repository

import com.example.settlr.data.remote.ExpenseDto
import com.example.settlr.data.remote.ExpensePayerDto
import com.example.settlr.data.remote.ExpenseSplitDto
import com.example.settlr.data.remote.SettlementDto
import java.math.BigDecimal
import org.junit.Assert.assertEquals
import org.junit.Test

class ParticipantGroupStatsTest {

    @Test
    fun calculateParticipantGroupStats_computesBalanceAndActivityCorrectly() {
        val expenses = listOf(
            ExpenseDto(
                id = "e1",
                groupId = "g1",
                title = "Obiad",
                amount = BigDecimal("100.00"),
                currency = "PLN",
                paidBy = "u1",
                payers = listOf(ExpensePayerDto(expenseId = "e1", userId = "u1", amount = BigDecimal("100.00"))),
                splits = listOf(
                    ExpenseSplitDto(expenseId = "e1", userId = "u1", shareAmount = BigDecimal("50.00")),
                    ExpenseSplitDto(expenseId = "e1", userId = "u2", shareAmount = BigDecimal("50.00"))
                )
            ),
            ExpenseDto(
                id = "e2",
                groupId = "g1",
                title = "Paliwo",
                amount = BigDecimal("60.00"),
                currency = "PLN",
                paidBy = "u2",
                payers = listOf(ExpensePayerDto(expenseId = "e2", userId = "u2", amount = BigDecimal("60.00"))),
                splits = listOf(
                    ExpenseSplitDto(expenseId = "e2", userId = "u1", shareAmount = BigDecimal("20.00")),
                    ExpenseSplitDto(expenseId = "e2", userId = "u2", shareAmount = BigDecimal("40.00"))
                )
            )
        )
        val settlements = listOf(
            SettlementDto(
                id = "s1",
                groupId = "g1",
                fromUserId = "u2",
                toUserId = "u1",
                amount = BigDecimal("10.00"),
                currency = "PLN"
            )
        )

        val statsU1 = calculateParticipantGroupStats("u1", expenses, settlements)
        assertEquals(1, statsU1.expensesPaidCount)
        assertEquals(2, statsU1.expensesParticipatedCount)
        assertEquals(10000L, statsU1.totalPaidCents)
        assertEquals(7000L, statsU1.totalShareCents)
        // paid 100 - share 70 - received settlement 10 = +20.00 (2000 cents)
        assertEquals(2000L, statsU1.balanceCents)

        val statsU2 = calculateParticipantGroupStats("u2", expenses, settlements)
        assertEquals(1, statsU2.expensesPaidCount)
        assertEquals(2, statsU2.expensesParticipatedCount)
        assertEquals(6000L, statsU2.totalPaidCents)
        assertEquals(9000L, statsU2.totalShareCents)
        // paid 60 - share 90 + paid settlement 10 = -20.00 (-2000 cents)
        assertEquals(-2000L, statsU2.balanceCents)
    }
}
