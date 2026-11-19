package com.example.settlr.ui.viewmodels

import com.example.settlr.data.remote.ExpenseDto
import com.example.settlr.data.remote.ExpenseSplitDto
import com.example.settlr.data.remote.PaymentDetailsDto
import com.example.settlr.data.remote.SessionManager
import com.example.settlr.data.remote.SettlementActionRpcRequest
import com.example.settlr.data.remote.SettlementDto
import com.example.settlr.data.remote.UserSearchResultDto
import com.example.settlr.data.repository.ExpenseRepository
import com.example.settlr.data.repository.GroupRepository
import com.example.settlr.data.repository.ProfileRepository
import com.example.settlr.fakes.FakeExpenseApiService
import com.example.settlr.fakes.FakeGroupApiService
import com.example.settlr.fakes.FakeProfileApiService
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
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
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
    private val profileApi = FakeProfileApiService()
    private lateinit var viewModel: SettlementsViewModel

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        SessionManager.setSession("token", "me")
        viewModel = SettlementsViewModel(
            expenseRepository = ExpenseRepository(expenseApi),
            groupRepository = GroupRepository(groupApi),
            profileRepository = ProfileRepository(profileApi, ioDispatcher = dispatcher)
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
    fun loadSettlements_expensesFetchFails_setsErrorInsteadOfEmptyLists() = runTest(dispatcher) {
        val group = groupDto("g1", currency = "PLN", memberIds = listOf("me", "u1"))
        groupApi.groups = { Response.success(listOf(group)) }
        expenseApi.getResult = { jsonError(500, "{}") }

        viewModel.loadSettlements()
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertNotNull(state.errorMessage)
        assertFalse(state.isLoading)
    }

    @Test
    fun loadSettlements_settlementsFetchFails_setsError() = runTest(dispatcher) {
        val group = groupDto("g1", currency = "PLN", memberIds = listOf("me", "u1"))
        groupApi.groups = { Response.success(listOf(group)) }
        expenseApi.allSettlementsResult = { jsonError(500, "{}") }

        viewModel.loadSettlements()
        advanceUntilIdle()

        assertNotNull(viewModel.uiState.value.errorMessage)
    }

    @Test
    fun recordSettlements_cash_sendsPendingRpcWithAmountInCents() = runTest(dispatcher) {
        val group = groupDto("g1", currency = "PLN", memberIds = listOf("me", "u1"))
        groupApi.groups = { Response.success(listOf(group)) }
        viewModel.loadSettlements()
        advanceUntilIdle()

        var successCalled = false
        viewModel.recordSettlements(
            items = listOf(GroupSettlementItem(groupId = "g1", amountCents = 3500L)),
            toUserId = "u1",
            note = "Gotówka",
            onSuccess = { successCalled = true },
            onError = {}
        )
        advanceUntilIdle()

        assertTrue(successCalled)
        assertEquals(1, expenseApi.recordSettlementsRpcRequests.size)
        val request = expenseApi.recordSettlementsRpcRequests.first()
        assertEquals("u1", request.toUserId)
        assertEquals("Gotówka", request.note)
        assertEquals(1, request.items.size)
        assertEquals("g1", request.items.first().groupId)
        assertEquals(BigDecimal("35.00"), request.items.first().amount)
    }

    @Test
    fun recordSettlements_severalGroups_sentInOneAtomicRequest() = runTest(dispatcher) {
        val groupA = groupDto("g1", currency = "PLN", memberIds = listOf("me", "u1"))
        val groupB = groupDto("g2", currency = "PLN", memberIds = listOf("me", "u1"))
        groupApi.groups = { Response.success(listOf(groupA, groupB)) }
        viewModel.loadSettlements()
        advanceUntilIdle()

        viewModel.recordSettlements(
            items = listOf(
                GroupSettlementItem(groupId = "g1", amountCents = 5000L),
                GroupSettlementItem(groupId = "g2", amountCents = 1999L)
            ),
            toUserId = "u1",
            note = "BLIK",
            onSuccess = {},
            onError = {}
        )
        advanceUntilIdle()

        assertEquals(1, expenseApi.recordSettlementsRpcRequests.size)
        val amounts = expenseApi.recordSettlementsRpcRequests.first().items.associate { it.groupId to it.amount }
        assertEquals(mapOf("g1" to BigDecimal("50.00"), "g2" to BigDecimal("19.99")), amounts)
    }

    @Test
    fun recordSettlements_rpcFails_reportsErrorWithoutSuccess() = runTest(dispatcher) {
        val group = groupDto("g1", currency = "PLN", memberIds = listOf("me", "u1"))
        groupApi.groups = { Response.success(listOf(group)) }
        viewModel.loadSettlements()
        advanceUntilIdle()

        expenseApi.recordSettlementsRpcResult = {
            jsonError(400, """{"message":"Odbiorca nie jest członkiem tej grupy"}""")
        }

        var successCalled = false
        var error: String? = null
        viewModel.recordSettlements(
            items = listOf(GroupSettlementItem(groupId = "g1", amountCents = 2500L)),
            toUserId = "u1",
            onSuccess = { successCalled = true },
            onError = { error = it }
        )
        advanceUntilIdle()

        assertFalse(successCalled)
        assertEquals("Odbiorca nie jest członkiem tej grupy", error)
        assertFalse(viewModel.uiState.value.isSubmittingSettlement)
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

    @Test
    fun loadRecipientPaymentDetails_readsPhoneAndIbanFromSupabase() = runTest(dispatcher) {
        profileApi.paymentDetailsResult = {
            Response.success(listOf(PaymentDetailsDto(phoneNumber = "+48 501 234 567", iban = "PL61109010140000071219812874")))
        }

        viewModel.loadRecipientPaymentDetails("u2")
        advanceUntilIdle()

        val details = viewModel.uiState.value.recipientPaymentDetails
        assertNotNull(details)
        assertEquals("u2", details?.userId)
        assertEquals("+48 501 234 567", details?.phoneNumber)
        assertEquals("PL61109010140000071219812874", details?.iban)
        assertFalse(details?.isLoading ?: true)
        assertEquals("u2", profileApi.paymentDetailsRequests.single().userId)
    }

    @Test
    fun loadRecipientPaymentDetails_failure_setsErrorAndClearRemovesDetails() = runTest(dispatcher) {
        profileApi.paymentDetailsResult = { jsonError(500, "{}") }

        viewModel.loadRecipientPaymentDetails("u2")
        advanceUntilIdle()

        assertNotNull(viewModel.uiState.value.recipientPaymentDetails?.errorMessage)

        viewModel.clearRecipientPaymentDetails()
        assertNull(viewModel.uiState.value.recipientPaymentDetails)
    }
}
