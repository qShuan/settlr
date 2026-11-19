package com.example.settlr.data.repository

import com.example.settlr.data.model.ExpenseShare
import com.example.settlr.data.model.NewExpense
import com.example.settlr.data.model.SplitMethod
import com.example.settlr.data.remote.ExpenseDto
import com.example.settlr.data.remote.SettlementDto
import com.example.settlr.fakes.FakeExpenseApiService
import com.example.settlr.fakes.jsonError
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.Response
import java.io.IOException
import java.math.BigDecimal

class ExpenseRepositoryTest {

    private val api = FakeExpenseApiService()
    private val repository = ExpenseRepository(api)

    private fun newExpense(
        amountCents: Long = 9000,
        method: SplitMethod = SplitMethod.EQUAL,
        shares: List<ExpenseShare> = listOf(ExpenseShare("u1", 4500), ExpenseShare("u2", 4500))
    ) = NewExpense(
        groupId = "g1",
        title = "Pizza",
        description = "piątek",
        amountCents = amountCents,
        currency = "PLN",
        paidBy = "u1",
        category = "Jedzenie",
        splitMethod = method,
        shares = shares
    )

    // ---------- createExpense ----------

    @Test
    fun createExpense_success_returnsIdAndSendsMappedRequest() = runTest {
        api.createResult = { Response.success("new-id") }

        val result = repository.createExpense(
            newExpense(
                method = SplitMethod.PERCENT,
                shares = listOf(
                    ExpenseShare("u1", 6750, percent = BigDecimal("75")),
                    ExpenseShare("u2", 2250, percent = BigDecimal("25"))
                )
            )
        )

        assertEquals("new-id", result.getOrNull())
        val request = api.createRequests.single()
        assertEquals("g1", request.groupId)
        assertEquals("Pizza", request.title)
        assertEquals("piątek", request.description)
        assertEquals(BigDecimal("90.00"), request.amount)
        assertEquals("PLN", request.currency)
        assertEquals("u1", request.paidBy)
        assertEquals("percent", request.splitMethod)
        assertEquals("Jedzenie", request.category)
        assertEquals(listOf("u1", "u2"), request.splits.map { it.userId })
        assertEquals(listOf(BigDecimal("67.50"), BigDecimal("22.50")), request.splits.map { it.shareAmount })
        assertEquals(BigDecimal("75"), request.splits[0].sharePercent)
        assertNull(request.splits[0].shareWeight)
    }

    @Test
    fun createExpense_sharesMethod_sendsWeights() = runTest {
        repository.createExpense(
            newExpense(
                method = SplitMethod.SHARES,
                shares = listOf(ExpenseShare("u1", 6000, weight = BigDecimal("2")), ExpenseShare("u2", 3000, weight = BigDecimal("1")))
            )
        )
        val request = api.createRequests.single()
        assertEquals("shares", request.splitMethod)
        assertEquals(listOf(BigDecimal("2"), BigDecimal("1")), request.splits.map { it.shareWeight })
    }

    @Test
    fun createExpense_sharesNotMatchingTotal_failsWithoutCallingApi() = runTest {
        val result = repository.createExpense(newExpense(amountCents = 9000, shares = listOf(ExpenseShare("u1", 4000))))

        assertTrue(result.isFailure)
        assertTrue(api.createRequests.isEmpty())
    }

    @Test
    fun createExpense_noShares_failsWithoutCallingApi() = runTest {
        val result = repository.createExpense(newExpense(shares = emptyList()))
        assertTrue(result.isFailure)
        assertTrue(api.createRequests.isEmpty())
    }

    @Test
    fun createExpense_missingRpcFunction_explainsWhichScriptToRun() = runTest {
        api.createResult = {
            jsonError(404, """{"code":"PGRST202","details":"Searched for the function public.create_expense","hint":null,"message":"Could not find the function public.create_expense"}""")
        }

        val message = repository.createExpense(newExpense()).exceptionOrNull()?.message

        assertEquals(
            "Brak funkcji create_expense w Supabase. Uruchom skrypty 'supabase/expenses.sql' i 'supabase/advanced_split_rules.sql' w panelu Supabase.",
            message
        )
    }

    @Test
    fun createExpense_serverValidationError_returnsServerMessage() = runTest {
        api.createResult = { jsonError(400, """{"code":"P0001","message":"Płacący musi być członkiem grupy"}""") }

        assertEquals("Płacący musi być członkiem grupy", repository.createExpense(newExpense()).exceptionOrNull()?.message)
    }

    @Test
    fun createExpense_errorWithoutJson_fallsBackToStatusCode() = runTest {
        api.createResult = { jsonError(500, "<html>oops</html>") }

        assertEquals("Błąd zapisu wydatku (kod 500)", repository.createExpense(newExpense()).exceptionOrNull()?.message)
    }

    @Test
    fun createExpense_successWithoutId_fails() = runTest {
        api.createResult = { Response.success<String>(null) }

        assertEquals("Serwer nie zwrócił identyfikatora wydatku", repository.createExpense(newExpense()).exceptionOrNull()?.message)
    }

    @Test
    fun createExpense_networkException_isWrappedInFailure() = runTest {
        api.createResult = { throw IOException("offline") }

        val error = repository.createExpense(newExpense()).exceptionOrNull()
        assertTrue(error is IOException)
    }

    // ---------- getExpenses ----------

    @Test
    fun getExpenses_emptyGroupList_skipsNetwork() = runTest {
        assertEquals(emptyList<ExpenseDto>(), repository.getExpenses(emptyList()).getOrNull())
        assertTrue(api.getFilters.isEmpty())
    }

    @Test
    fun getExpenses_buildsInFilterAndReturnsRows() = runTest {
        val row = ExpenseDto(id = "e", groupId = "g1", paidBy = "u", title = "T", amount = BigDecimal.ONE)
        api.getResult = { Response.success(listOf(row)) }

        val result = repository.getExpenses(listOf("g1", "g2"))

        assertEquals(listOf(row), result.getOrNull())
        assertEquals("in.(g1,g2)", api.getFilters.single())
    }

    @Test
    fun getExpenses_nullBody_isEmptyList() = runTest {
        api.getResult = { Response.success<List<ExpenseDto>>(null) }
        assertEquals(emptyList<ExpenseDto>(), repository.getExpenses(listOf("g")).getOrNull())
    }

    @Test
    fun getExpenses_httpError_fails() = runTest {
        api.getResult = { jsonError(401, """{"message":"JWT expired"}""") }
        assertEquals("JWT expired", repository.getExpenses(listOf("g")).exceptionOrNull()?.message)
    }

    @Test
    fun getExpenses_exception_fails() = runTest {
        api.getResult = { throw IOException("x") }
        assertTrue(repository.getExpenses(listOf("g")).isFailure)
    }

    // ---------- getSettlements ----------

    @Test
    fun getSettlements_emptyGroupList_skipsNetwork() = runTest {
        assertEquals(emptyList<SettlementDto>(), repository.getSettlements(emptyList()).getOrNull())
        assertTrue(api.settlementFilters.isEmpty())
    }

    @Test
    fun getSettlements_buildsInFilterAndReturnsRows() = runTest {
        val row = SettlementDto(id = "s", groupId = "g1", fromUserId = "a", toUserId = "b", amount = BigDecimal.TEN)
        api.settlementsResult = { Response.success(listOf(row)) }

        val result = repository.getSettlements(listOf("g1", "g2"))

        assertEquals(listOf(row), result.getOrNull())
        assertEquals("in.(g1,g2)", api.settlementFilters.single())
    }

    @Test
    fun getSettlements_httpError_fails() = runTest {
        api.settlementsResult = { jsonError(403, """{"message":"permission denied for table settlements"}""") }
        assertEquals("permission denied for table settlements", repository.getSettlements(listOf("g")).exceptionOrNull()?.message)
    }
}
