package com.example.settlr.data.repository

import com.example.settlr.data.model.ExpenseItem
import com.example.settlr.data.model.ExpenseShare
import com.example.settlr.data.model.GroupSplitRule
import com.example.settlr.data.model.NewExpense
import com.example.settlr.data.model.PayerShare
import com.example.settlr.data.model.SplitMethod
import com.example.settlr.data.remote.GroupSplitRuleDto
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

class AdvancedExpenseRepositoryTest {

    private val api = FakeExpenseApiService()
    private val repository = ExpenseRepository(api)

    private fun expense(
        payers: List<PayerShare> = emptyList(),
        items: List<ExpenseItem> = emptyList(),
        method: SplitMethod = SplitMethod.EQUAL,
        shares: List<ExpenseShare> = listOf(ExpenseShare("a", 5000), ExpenseShare("b", 5000))
    ) = NewExpense(
        groupId = "g", title = "T", description = "", amountCents = 10000, currency = "PLN", paidBy = "a",
        category = "Inne", splitMethod = method, shares = shares, payers = payers, items = items
    )

    // ---------- payers ----------

    @Test
    fun singlePayer_sendsNoPayersList() = runTest {
        repository.createExpense(expense())
        assertNull(api.createRequests.single().payers)
    }

    @Test
    fun multiplePayers_areSentWithAmounts() = runTest {
        repository.createExpense(expense(payers = listOf(PayerShare("a", 6000), PayerShare("b", 4000))))

        val payers = api.createRequests.single().payers!!
        assertEquals(listOf("a", "b"), payers.map { it.userId })
        assertEquals(listOf(BigDecimal("60.00"), BigDecimal("40.00")), payers.map { it.amount })
    }

    @Test
    fun payersNotSummingToAmount_failWithoutCallingApi() = runTest {
        val result = repository.createExpense(expense(payers = listOf(PayerShare("a", 6000), PayerShare("b", 3000))))
        assertTrue(result.isFailure)
        assertTrue(api.createRequests.isEmpty())
    }

    @Test
    fun primaryPayerMissingFromPayers_failsWithoutCallingApi() = runTest {
        val result = repository.createExpense(expense(payers = listOf(PayerShare("b", 10000))))
        assertTrue(result.isFailure)
        assertTrue(api.createRequests.isEmpty())
    }

    // ---------- items / adjustments ----------

    @Test
    fun itemizedExpense_sendsItems() = runTest {
        repository.createExpense(
            expense(
                method = SplitMethod.ITEMIZED,
                items = listOf(ExpenseItem("Pizza", 9000, listOf("a", "b")), ExpenseItem("Piwo", 1000, listOf("b")))
            )
        )
        val request = api.createRequests.single()
        assertEquals("itemized", request.splitMethod)
        assertEquals(listOf("Pizza", "Piwo"), request.items!!.map { it.name })
        assertEquals(listOf(BigDecimal("90.00"), BigDecimal("10.00")), request.items!!.map { it.amount })
        assertEquals(listOf("b"), request.items!![1].userIds)
    }

    @Test
    fun nonItemizedExpense_sendsNoItems() = runTest {
        repository.createExpense(expense())
        assertNull(api.createRequests.single().items)
    }

    @Test
    fun adjustments_areSentPerSplit() = runTest {
        repository.createExpense(
            expense(
                method = SplitMethod.ADJUSTMENT,
                shares = listOf(ExpenseShare("a", 6000, adjustment = 1000), ExpenseShare("b", 4000, adjustment = -1000))
            )
        )
        val splits = api.createRequests.single().splits
        assertEquals(listOf(BigDecimal("10.00"), BigDecimal("-10.00")), splits.map { it.shareAdjustment })
    }

    // ---------- group split rules ----------

    @Test
    fun getGroupSplitRule_mapsRow() = runTest {
        api.splitRuleResult = {
            Response.success(listOf(GroupSplitRuleDto("g", "percent", mapOf("a" to BigDecimal("40"), "b" to BigDecimal("60")))))
        }

        val rule = repository.getGroupSplitRule("g").getOrNull()

        assertEquals(GroupSplitRule("g", SplitMethod.PERCENT, mapOf("a" to BigDecimal("40"), "b" to BigDecimal("60"))), rule)
        assertEquals("eq.g", api.splitRuleFilters.single())
    }

    @Test
    fun getGroupSplitRule_noRow_isNull() = runTest {
        assertNull(repository.getGroupSplitRule("g").getOrThrow())
    }

    @Test
    fun getGroupSplitRule_unsupportedMethod_isIgnored() = runTest {
        api.splitRuleResult = { Response.success(listOf(GroupSplitRuleDto("g", "exact", emptyMap()))) }
        assertNull(repository.getGroupSplitRule("g").getOrThrow())
    }

    @Test
    fun getGroupSplitRule_errors_fail() = runTest {
        api.splitRuleResult = { jsonError(404, """{"code":"PGRST205","message":"Could not find the table"}""") }
        assertTrue(repository.getGroupSplitRule("g").isFailure)

        api.splitRuleResult = { throw IOException("x") }
        assertTrue(repository.getGroupSplitRule("g").isFailure)
    }

    @Test
    fun saveGroupSplitRule_upsertsRow() = runTest {
        val result = repository.saveGroupSplitRule(GroupSplitRule("g", SplitMethod.SHARES, mapOf("a" to BigDecimal("2"))))

        assertTrue(result.isSuccess)
        assertEquals(GroupSplitRuleDto("g", "shares", mapOf("a" to BigDecimal("2"))), api.savedSplitRules.single())
    }

    @Test
    fun saveGroupSplitRule_unsupportedMethod_failsWithoutCallingApi() = runTest {
        val result = repository.saveGroupSplitRule(GroupSplitRule("g", SplitMethod.EXACT, emptyMap()))
        assertTrue(result.isFailure)
        assertTrue(api.savedSplitRules.isEmpty())
    }

    @Test
    fun saveGroupSplitRule_httpError_returnsMessage() = runTest {
        api.saveSplitRuleResult = { jsonError(403, """{"message":"new row violates row-level security policy"}""") }
        assertEquals(
            "new row violates row-level security policy",
            repository.saveGroupSplitRule(GroupSplitRule("g", SplitMethod.EQUAL, mapOf("a" to BigDecimal.ONE))).exceptionOrNull()?.message
        )
    }
}
