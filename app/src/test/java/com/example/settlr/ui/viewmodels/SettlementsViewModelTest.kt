package com.example.settlr.ui.viewmodels

import com.example.settlr.data.remote.ExpenseDto
import com.example.settlr.data.remote.ExpenseSplitDto
import com.example.settlr.data.remote.RecordSettlementRpcRequest
import com.example.settlr.data.remote.SessionManager
import com.example.settlr.data.remote.SettlementActionRpcRequest
import com.example.settlr.data.remote.SettlementDto
import com.example.settlr.data.remote.UserSearchResultDto
import com.example.settlr.data.repository.ExpenseRepository
import com.example.settlr.data.repository.GroupRepository
import com.example.settlr.fakes.FakeExpenseApiService
import com.example.settlr.fakes.FakeGroupApiService
import com.example.settlr.fakes.groupDto
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import retrofit2.Response
import java.math.BigDecimal

@OptIn(ExperimentalCoroutinesApi::class)
class SettlementsViewModelTest {

    private val dispatcher = StandardTestDispatcher()
    private val groupApi = FakeGroupApiService()
    private val expenseApi = FakeExpenseApiService()
    private lateinit var viewModel: SettlementsViewModel

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        SessionManager.setSession("token", "me")
        viewModel = SettlementsViewModel(
            expenseRepository = ExpenseRepository(expenseApi),
            groupRepository = GroupRepository(groupApi)
        )
    }

    @After
    fun tearDown() {
        SessionManager.clear()
        Dispatchers.resetMain()
    }

    @Test
    fun loadSettlements_filtersBySelectedCurrency_andDoesNotMixCurrencies() = runTest(dispatcher) {
        val groupPln = groupDto("g_pln", name = "Polska", currency = "PLN", memberIds = listOf("me", "u_pln"))
        val groupEur = groupDto("g_eur", name = "Włochy", currency = "EUR", memberIds = listOf("me", "u_eur"))
        groupApi.groups = { Response.success(listOf(groupPln, groupEur)) }
        groupApi.users = {
            Response.success(
                listOf(
                    UserSearchResultDto(id = "u_pln", displayName = "Janek"),
                    UserSearchResultDto(id = "u_eur", displayName = "Marco")
                )
            )
        }

        expenseApi.getResult = {
            Response.success(
                listOf(
                    ExpenseDto(
                        id = "e1", groupId = "g_pln", paidBy = "u_pln", title = "Obiad",
                        amount = BigDecimal("100.00"), currency = "PLN",
                        splits = listOf(
                            ExpenseSplitDto(expenseId = "e1", userId = "u_pln", shareAmount = BigDecimal("50.00")),
                            ExpenseSplitDto(expenseId = "e1", userId = "me", shareAmount = BigDecimal("50.00"))
                        )
                    ),
                    ExpenseDto(
                        id = "e2", groupId = "g_eur", paidBy = "u_eur", title = "Pizza",
                        amount = BigDecimal("60.00"), currency = "EUR",
                        splits = listOf(
                            ExpenseSplitDto(expenseId = "e2", userId = "u_eur", shareAmount = BigDecimal("30.00")),
                            ExpenseSplitDto(expenseId = "e2", userId = "me", shareAmount = BigDecimal("30.00"))
                        )
                    )
                )
            )
        }

        viewModel.loadSettlements()
        advanceUntilIdle()

        val statePln = viewModel.uiState.value
        assertEquals("PLN", statePln.selectedCurrency)
        assertEquals(listOf("PLN", "EUR"), statePln.availableCurrencies)
        assertEquals(5000L, statePln.totalToPayCents)
        assertEquals(-5000L, statePln.totalBalanceCents)
        assertEquals(1, statePln.mustPayList.size)
        assertEquals("Janek", statePln.mustPayList.first().name)
        assertEquals("PLN", statePln.mustPayList.first().currency)
        assertEquals(-5000L, statePln.mustPayList.first().totalBalanceCents)

        // Switch to EUR tab
        viewModel.selectCurrency("EUR")
        advanceUntilIdle()

        val stateEur = viewModel.uiState.value
        assertEquals("EUR", stateEur.selectedCurrency)
        assertEquals(3000L, stateEur.totalToPayCents)
        assertEquals(-3000L, stateEur.totalBalanceCents)
        assertEquals(1, stateEur.mustPayList.size)
        assertEquals("Marco", stateEur.mustPayList.first().name)
        assertEquals("EUR", stateEur.mustPayList.first().currency)
        assertEquals(-3000L, stateEur.mustPayList.first().totalBalanceCents)
    }

    @Test
    fun recordSettlements_cash_sendsPendingRpcWithAmountInCents() = runTest(dispatcher) {
        val group = groupDto("g1", currency = "PLN", memberIds = listOf("me", "u1"))
        groupApi.groups = { Response.success(listOf(group)) }
        viewModel.loadSettlements()
        advanceUntilIdle()

        var successCalled = false
        expenseApi.recordSettlementRpcResult = { req ->
            assertEquals(BigDecimal("35.00"), req.amount)
            assertEquals("PLN", req.currency)
            assertEquals("u1", req.toUserId)
            Response.success(
                SettlementDto(
                    id = "s1", groupId = req.groupId, fromUserId = "me", toUserId = req.toUserId,
                    amount = req.amount, currency = req.currency, status = "pending"
                )
            )
        }

        viewModel.recordSettlements(
            items = listOf(GroupSettlementItem(groupId = "g1", amountCents = 3500L)),
            toUserId = "u1",
            currency = "PLN",
            note = "Gotówka",
            onSuccess = { successCalled = true },
            onError = {}
        )
        advanceUntilIdle()

        assertTrue(successCalled)
        assertEquals(1, expenseApi.recordSettlementRpcRequests.size)
    }

    @Test
    fun recordSettlements_blik_sendsPendingRpc() = runTest(dispatcher) {
        val group = groupDto("g1", currency = "PLN", memberIds = listOf("me", "u1"))
        groupApi.groups = { Response.success(listOf(group)) }
        viewModel.loadSettlements()
        advanceUntilIdle()

        var successCalled = false
        expenseApi.recordSettlementRpcResult = { req ->
            assertEquals("BLIK", req.note)
            Response.success(
                SettlementDto(
                    id = "s1", groupId = req.groupId, fromUserId = "me", toUserId = req.toUserId,
                    amount = req.amount, currency = req.currency, status = "pending"
                )
            )
        }

        viewModel.recordSettlements(
            items = listOf(GroupSettlementItem(groupId = "g1", amountCents = 5000L)),
            toUserId = "u1",
            currency = "PLN",
            note = "BLIK",
            onSuccess = { successCalled = true },
            onError = {}
        )
        advanceUntilIdle()

        assertTrue(successCalled)
        assertEquals(1, expenseApi.recordSettlementRpcRequests.size)
    }

    @Test
    fun recordSettlements_usesGroupCurrencyInsteadOfFallback() = runTest(dispatcher) {
        val groupEur = groupDto("g_eur", currency = "EUR", memberIds = listOf("me", "u1"))
        groupApi.groups = { Response.success(listOf(groupEur)) }
        viewModel.loadSettlements()
        advanceUntilIdle()

        expenseApi.recordSettlementRpcResult = { req ->
            assertEquals("EUR", req.currency)
            Response.success(
                SettlementDto(
                    id = "s1", groupId = req.groupId, fromUserId = "me", toUserId = req.toUserId,
                    amount = req.amount, currency = "EUR", status = "pending"
                )
            )
        }

        viewModel.recordSettlements(
            items = listOf(GroupSettlementItem(groupId = "g_eur", amountCents = 2500L)),
            toUserId = "u1",
            currency = "PLN", // Caller mistakenly passed PLN, but group is EUR
            onSuccess = {},
            onError = {}
        )
        advanceUntilIdle()

        assertEquals("EUR", expenseApi.recordSettlementRpcRequests.first().currency)
    }

    @Test
    fun loadSettlements_pendingSettlements_surfaceInWaitingForReturnWithDoZatwierdzenia() = runTest(dispatcher) {
        val group = groupDto("g1", currency = "PLN", memberIds = listOf("me", "u2"))
        groupApi.groups = { Response.success(listOf(group)) }
        groupApi.users = { Response.success(listOf(UserSearchResultDto(id = "u2", displayName = "Bartek"))) }

        // Bartek owes me 100 PLN from an expense
        expenseApi.getResult = {
            Response.success(
                listOf(
                    ExpenseDto(
                        id = "e1", groupId = "g1", paidBy = "me", title = "Paliwo",
                        amount = BigDecimal("200.00"), currency = "PLN",
                        splits = listOf(
                            ExpenseSplitDto(expenseId = "e1", userId = "me", shareAmount = BigDecimal("100.00")),
                            ExpenseSplitDto(expenseId = "e1", userId = "u2", shareAmount = BigDecimal("100.00"))
                        )
                    )
                )
            )
        }

        // Bartek marked 50 PLN as paid via Cash (pending approval)
        expenseApi.allSettlementsResult = {
            Response.success(
                listOf(
                    SettlementDto(
                        id = "s_pending", groupId = "g1", fromUserId = "u2", toUserId = "me",
                        amount = BigDecimal("50.00"), currency = "PLN", status = "pending", note = "Gotówka"
                    )
                )
            )
        }

        viewModel.loadSettlements()
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertEquals(1, state.waitingForReturnList.size)
        val person = state.waitingForReturnList.first()
        assertEquals("Bartek", person.name)
        assertNotNull(person.pendingSettlement)
        assertEquals("s_pending", person.pendingSettlement?.id)
        assertEquals(1, person.pendingSettlements.size)
    }

    @Test
    fun approveSettlement_invokesApprovalRpcAndReloads() = runTest(dispatcher) {
        var approvedId: String? = null
        expenseApi.approveSettlementRpcResult = { req ->
            approvedId = req.settlementId
            Response.success(
                SettlementDto(
                    id = req.settlementId, groupId = "g1", fromUserId = "u1", toUserId = "me",
                    amount = BigDecimal("50.00"), status = "settled"
                )
            )
        }

        var success = false
        viewModel.approveSettlement(
            settlementId = "s_to_approve",
            onSuccess = { success = true },
            onError = {}
        )
        advanceUntilIdle()

        assertTrue(success)
        assertEquals("s_to_approve", approvedId)
    }

    @Test
    fun rejectSettlement_invokesRejectRpcAndReloads() = runTest(dispatcher) {
        var rejectedId: String? = null
        expenseApi.rejectSettlementRpcResult = { req ->
            rejectedId = req.settlementId
            Response.success(true)
        }

        var success = false
        viewModel.rejectSettlement(
            settlementId = "s_to_reject",
            onSuccess = { success = true },
            onError = {}
        )
        advanceUntilIdle()

        assertTrue(success)
        assertEquals("s_to_reject", rejectedId)
    }
}
