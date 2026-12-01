package com.example.settlr.ui.viewmodels

import com.example.settlr.data.remote.ExpenseDto
import com.example.settlr.data.remote.ExpenseSplitDto
import com.example.settlr.data.remote.SessionManager
import com.example.settlr.data.remote.SettlementDto
import com.example.settlr.data.remote.UserSearchResultDto
import com.example.settlr.data.repository.ExpenseRepository
import com.example.settlr.data.repository.GroupRepository
import com.example.settlr.fakes.FakeExpenseApiService
import com.example.settlr.fakes.FakeGroupApiService
import com.example.settlr.fakes.groupDto
import com.example.settlr.fakes.jsonError
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import retrofit2.Response
import java.math.BigDecimal

/** Loading groups also loads their expenses so the dashboard shows real totals and lists. */
@OptIn(ExperimentalCoroutinesApi::class)
class GroupViewModelExpensesTest {

    private val dispatcher = StandardTestDispatcher()
    private val groupApi = FakeGroupApiService()
    private val expenseApi = FakeExpenseApiService()
    private lateinit var viewModel: GroupViewModel

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        SessionManager.setSession("token", "me")
        groupApi.groups = { Response.success(listOf(groupDto("g1", memberIds = listOf("me", "a")), groupDto("g2", memberIds = listOf("me")))) }
        groupApi.users = { Response.success(listOf(UserSearchResultDto(id = "a", displayName = "Kasia"))) }
        expenseApi.getResult = {
            Response.success(
                listOf(
                    ExpenseDto(
                        id = "e1", groupId = "g1", paidBy = "a", title = "Pizza", amount = BigDecimal("50.00"),
                        currency = "PLN", createdAt = "2026-11-06T10:00:00Z",
                        splits = listOf(
                            ExpenseSplitDto(expenseId = "e1", userId = "me", shareAmount = BigDecimal("20.00")),
                            ExpenseSplitDto(expenseId = "e1", userId = "a", shareAmount = BigDecimal("30.00"))
                        )
                    )
                )
            )
        }
        viewModel = GroupViewModel(GroupRepository(groupApi), ExpenseRepository(expenseApi))
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
        SessionManager.clear()
    }

    @Test
    fun loadGroups_attachesExpensesTotalsAndPayerNamesPerGroup() = runTest(dispatcher) {
        viewModel.loadGroups()
        advanceUntilIdle()

        val groups = viewModel.uiState.value.groups
        val g1 = groups.first { it.id == "g1" }
        assertEquals(50.0, g1.totalGroupExpenses, 0.001)
        assertEquals(-20.0, g1.userBalance, 0.001)
        assertEquals(listOf("Pizza"), g1.expenses.map { it.title })
        assertEquals("Kasia", g1.expenses.single().paidBy)

        val g2 = groups.first { it.id == "g2" }
        assertTrue(g2.expenses.isEmpty())
        assertEquals(0.0, g2.totalGroupExpenses, 0.0)

        assertEquals("in.(g1,g2)", expenseApi.getFilters.single())
        assertEquals("in.(a)", groupApi.userFilters.single())
    }

    @Test
    fun loadGroups_expensesFail_stillShowsGroups() = runTest(dispatcher) {
        expenseApi.getResult = { jsonError(500) }

        viewModel.loadGroups()
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertEquals(listOf("g1", "g2"), state.groups.map { it.id })
        assertNull(state.errorMessage)
        assertTrue(state.groups.all { it.expenses.isEmpty() })
    }

    @Test
    fun loadGroups_payerNamesFail_usesFallbackName() = runTest(dispatcher) {
        groupApi.users = { jsonError(500) }

        viewModel.loadGroups()
        advanceUntilIdle()

        val g1 = viewModel.uiState.value.groups.first { it.id == "g1" }
        assertEquals("Użytkownik", g1.expenses.single().paidBy)
    }

    @Test
    fun loadGroups_onlyMyExpenses_skipsProfileLookup() = runTest(dispatcher) {
        expenseApi.getResult = {
            Response.success(
                listOf(
                    ExpenseDto(
                        id = "e1", groupId = "g2", paidBy = "me", title = "Kawa", amount = BigDecimal("10.00"),
                        splits = listOf(ExpenseSplitDto(expenseId = "e1", userId = "me", shareAmount = BigDecimal("10.00")))
                    )
                )
            )
        }

        viewModel.loadGroups()
        advanceUntilIdle()

        assertTrue(groupApi.userFilters.isEmpty())
        assertEquals("Ty", viewModel.uiState.value.groups.first { it.id == "g2" }.expenses.single().paidBy)
    }

    @Test
    fun loadGroups_noGroups_skipsExpenseRequest() = runTest(dispatcher) {
        groupApi.groups = { Response.success(emptyList()) }

        viewModel.loadGroups()
        advanceUntilIdle()

        assertTrue(expenseApi.getFilters.isEmpty())
        assertTrue(viewModel.uiState.value.groups.isEmpty())
    }

    @Test
    fun loadGroups_fillsMemberBalancesWithSettlementsAndNames() = runTest(dispatcher) {
        expenseApi.getResult = {
            Response.success(
                listOf(
                    ExpenseDto(
                        id = "e1", groupId = "g1", paidBy = "me", title = "Domek", amount = BigDecimal("90.00"),
                        splits = listOf(
                            ExpenseSplitDto(expenseId = "e1", userId = "me", shareAmount = BigDecimal("30.00")),
                            ExpenseSplitDto(expenseId = "e1", userId = "a", shareAmount = BigDecimal("30.00")),
                            ExpenseSplitDto(expenseId = "e1", userId = "b", shareAmount = BigDecimal("30.00"))
                        )
                    )
                )
            )
        }
        expenseApi.allSettlementsResult = {
            Response.success(listOf(SettlementDto(id = "s1", groupId = "g1", fromUserId = "b", toUserId = "me", amount = BigDecimal("10.00"))))
        }
        groupApi.users = { Response.success(listOf(UserSearchResultDto(id = "a", displayName = "Kasia"), UserSearchResultDto(id = "b", displayName = "Tomek"))) }

        viewModel.loadGroups()
        advanceUntilIdle()

        val g1 = viewModel.uiState.value.groups.first { it.id == "g1" }
        assertEquals(50.0, g1.userBalance, 0.001)
        assertEquals(
            listOf(Triple("Kasia", "jest Ci winien", "+30,00 zł"), Triple("Tomek", "jest Ci winien", "+20,00 zł")),
            g1.balances.map { Triple(it.name, it.statusText, it.amountText) }
        )
        // split participants (not only payers) are looked up by name
        assertEquals("in.(a,b)", groupApi.userFilters.single())
        assertEquals("in.(g1,g2)", expenseApi.allSettlementFilters.single())
    }

    @Test
    fun loadGroups_settlementsFail_balancesFromExpensesOnly() = runTest(dispatcher) {
        expenseApi.allSettlementsResult = { jsonError(500) }

        viewModel.loadGroups()
        advanceUntilIdle()

        val g1 = viewModel.uiState.value.groups.first { it.id == "g1" }
        assertEquals(-20.0, g1.userBalance, 0.001)
        assertEquals(listOf("jesteś winien" to "-20,00 zł"), g1.balances.map { it.statusText to it.amountText })
    }

    @Test
    fun loadGroups_silentAndShowRefreshing_updatesFlagsAndClearsAfterCompletion() = runTest(dispatcher) {
        viewModel.loadGroups(silent = true, showRefreshing = false)
        assertEquals(false, viewModel.uiState.value.isLoading)
        assertEquals(false, viewModel.uiState.value.isRefreshing)
        advanceUntilIdle()
        assertEquals(2, viewModel.uiState.value.groups.size)

        viewModel.loadGroups(silent = true, showRefreshing = true)
        advanceUntilIdle()
        assertEquals(false, viewModel.uiState.value.isLoading)
        assertEquals(false, viewModel.uiState.value.isRefreshing)
    }
}
