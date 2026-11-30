package com.example.settlr.data.repository

import com.example.settlr.data.model.ExpenseShare
import com.example.settlr.data.model.NewExpense
import com.example.settlr.data.model.PayerShare
import com.example.settlr.data.model.SplitMethod
import com.example.settlr.fakes.FakeExpenseApiService
import com.example.settlr.fakes.jsonError
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigDecimal

class ExpenseEditDeleteRepositoryTest {

    private val api = FakeExpenseApiService()
    private val repository = ExpenseRepository(api)

    private fun expense(shares: List<ExpenseShare> = listOf(ExpenseShare("u1", 600), ExpenseShare("u2", 400))) = NewExpense(
        groupId = "g1",
        title = " Kino ",
        description = "",
        amountCents = 1000,
        currency = "PLN",
        paidBy = "u1",
        category = "Rozrywka",
        splitMethod = SplitMethod.EXACT,
        shares = shares,
        payers = listOf(PayerShare("u1", 700), PayerShare("u2", 300))
    )

    @Test
    fun updateExpense_sendsExpenseIdAndMappedSplitWithoutGroupOrCurrency() = runTest {
        val result = repository.updateExpense("e1", expense())

        assertTrue(result.isSuccess)
        val request = api.updateRequests.single()
        assertEquals("e1", request.expenseId)
        assertEquals(BigDecimal("10.00"), request.amount)
        assertEquals("exact", request.splitMethod)
        assertEquals(listOf(BigDecimal("6.00"), BigDecimal("4.00")), request.splits.map { it.shareAmount })
        assertEquals(listOf("u1", "u2"), request.payers?.map { it.userId })
        assertTrue(api.createRequests.isEmpty())
    }

    @Test
    fun updateExpense_splitNotMatchingAmount_failsWithoutCallingServer() = runTest {
        val result = repository.updateExpense("e1", expense(shares = listOf(ExpenseShare("u1", 999))))

        assertTrue(result.isFailure)
        assertTrue(api.updateRequests.isEmpty())
    }

    @Test
    fun updateExpense_serverRejects_returnsServerMessage() = runTest {
        api.updateResult = { jsonError(400, """{"message":"Wydatek może edytować tylko osoba, która go dodała, lub właściciel grupy"}""") }

        val result = repository.updateExpense("e1", expense())

        assertEquals("Wydatek może edytować tylko osoba, która go dodała, lub właściciel grupy", result.exceptionOrNull()?.message)
    }

    @Test
    fun deleteExpense_sendsIdAndReportsServerError() = runTest {
        assertTrue(repository.deleteExpense("e1").isSuccess)
        assertEquals("e1", api.deleteRequests.single().expenseId)

        api.deleteResult = { jsonError(400, """{"message":"Wydatek nie istnieje"}""") }
        assertEquals("Wydatek nie istnieje", repository.deleteExpense("e2").exceptionOrNull()?.message)
    }
}
