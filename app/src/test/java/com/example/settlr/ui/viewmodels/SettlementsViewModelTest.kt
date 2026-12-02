package com.example.settlr.ui.viewmodels

import com.example.settlr.data.model.payableGroups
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
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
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
        assertEquals(1, person.pendingSettlements.size)
        assertEquals("s_pending", person.pendingSettlements.first().id)
    }

    @Test
    fun approveSettlement_invokesApprovalRpcAndReloads() = runTest(dispatcher) {
        var success = false
        viewModel.approveSettlement(
            settlementId = "s_to_approve",
            onSuccess = { success = true },
            onError = {}
        )
        advanceUntilIdle()

        assertTrue(success)
        assertEquals(listOf("s_to_approve"), expenseApi.approveSettlementRpcRequests.map { it.settlementId })
    }

    @Test
    fun rejectSettlement_invokesRejectRpcAndReloads() = runTest(dispatcher) {
        var success = false
        viewModel.rejectSettlement(
            settlementId = "s_to_reject",
            onSuccess = { success = true },
            onError = {}
        )
        advanceUntilIdle()

        assertTrue(success)
        assertEquals(listOf("s_to_reject"), expenseApi.rejectSettlementRpcRequests.map { it.settlementId })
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

    @Test
    fun approveSettlement_rpcFails_reportsError() = runTest(dispatcher) {
        expenseApi.approveSettlementRpcResult = {
            jsonError(400, """{"message":"Tylko odbiorca może zatwierdzić to rozliczenie"}""")
        }

        var error: String? = null
        viewModel.approveSettlement(settlementId = "s1", onSuccess = {}, onError = { error = it })
        advanceUntilIdle()

        assertEquals("Tylko odbiorca może zatwierdzić to rozliczenie", error)
    }

    @Test
    fun loadSettlements_severalPendingFromSamePerson_allAreListed() = runTest(dispatcher) {
        val trip = groupDto("g1", currency = "PLN", memberIds = listOf("me", "u2"))
        val flat = groupDto("g2", currency = "PLN", memberIds = listOf("me", "u2"))
        groupApi.groups = { Response.success(listOf(trip, flat)) }
        expenseApi.allSettlementsResult = {
            Response.success(
                listOf(
                    pendingFrom("u2", "s1", "g1", "20.00"),
                    pendingFrom("u2", "s2", "g2", "15.50")
                )
            )
        }

        viewModel.loadSettlements()
        advanceUntilIdle()

        val person = viewModel.uiState.value.waitingForReturnList.single()
        assertEquals(listOf("s1", "s2"), person.pendingSettlements.map { it.id })
    }

    @Test
    fun loadSettlements_pendingPaymentsDoNotChangeBalance_completedOnesDo() = runTest(dispatcher) {
        val group = groupDto("g1", currency = "PLN", memberIds = listOf("me", "u1"))
        groupApi.groups = { Response.success(listOf(group)) }
        // u1 paid 100,00 split in half: I owe 50,00
        expenseApi.getResult = { Response.success(listOf(expense("e1", "g1", paidBy = "u1", "me" to "50.00", "u1" to "50.00"))) }
        expenseApi.allSettlementsResult = {
            Response.success(
                listOf(
                    SettlementDto(id = "done", groupId = "g1", fromUserId = "me", toUserId = "u1", amount = BigDecimal("20.00"), status = "settled"),
                    SettlementDto(id = "waiting", groupId = "g1", fromUserId = "me", toUserId = "u1", amount = BigDecimal("10.00"), status = "pending")
                )
            )
        }

        viewModel.loadSettlements()
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertEquals(-3000L, state.mustPayList.single().totalBalanceCents)
        assertEquals(3000L, state.totalToPayCents)
    }

    @Test
    fun loadSettlements_splitsPeopleIntoMustPayAndWaitingWithTotals_whenSimplificationDisabled() = runTest(dispatcher) {
        val group = groupDto("g1", currency = "PLN", memberIds = listOf("me", "u1", "u2"), simplifyDebts = false)
        groupApi.groups = { Response.success(listOf(group)) }
        expenseApi.getResult = {
            Response.success(
                listOf(
                    // I paid 90,00 split equally: u1 and u2 owe me 30,00 each
                    expense("e1", "g1", paidBy = "me", "me" to "30.00", "u1" to "30.00", "u2" to "30.00"),
                    // u2 paid 200,00 split with me: I owe u2 100,00
                    expense("e2", "g1", paidBy = "u2", "me" to "100.00", "u2" to "100.00")
                )
            )
        }

        viewModel.loadSettlements()
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertEquals(listOf("u2"), state.mustPayList.map { it.userId })
        assertEquals(-7000L, state.mustPayList.single().totalBalanceCents)
        assertEquals(listOf("u1"), state.waitingForReturnList.map { it.userId })
        assertEquals(3000L, state.waitingForReturnList.single().totalBalanceCents)
        assertEquals(7000L, state.totalToPayCents)
        assertEquals(3000L, state.totalToReceiveCents)
        assertEquals(-4000L, state.totalBalanceCents)
        assertEquals(1, state.creditorsCount)
        assertEquals(1, state.debtorsCount)
    }

    @Test
    fun loadSettlements_balanceAcrossGroupsIsSummedPerPersonWithBreakdown() = runTest(dispatcher) {
        val trip = groupDto("g1", name = "Wyjazd", currency = "PLN", memberIds = listOf("me", "u1"))
        val flat = groupDto("g2", name = "Mieszkanie", currency = "PLN", memberIds = listOf("me", "u1"))
        groupApi.groups = { Response.success(listOf(trip, flat)) }
        expenseApi.getResult = {
            Response.success(
                listOf(
                    expense("e1", "g1", paidBy = "u1", "me" to "40.00", "u1" to "40.00"),
                    expense("e2", "g2", paidBy = "me", "me" to "15.00", "u1" to "15.00")
                )
            )
        }

        viewModel.loadSettlements()
        advanceUntilIdle()

        val person = viewModel.uiState.value.mustPayList.single()
        assertEquals(-2500L, person.totalBalanceCents)
        assertEquals(mapOf("g1" to -4000L, "g2" to 1500L), person.groupBreakdowns.associate { it.groupId to it.amountCents })
    }

    @Test
    fun loadSettlements_paymentFromPersonIOweOverall_isStillShownForApproval() = runTest(dispatcher) {
        val trip = groupDto("g1", currency = "PLN", memberIds = listOf("me", "u2"))
        val flat = groupDto("g2", currency = "PLN", memberIds = listOf("me", "u2"))
        groupApi.groups = { Response.success(listOf(trip, flat)) }
        expenseApi.getResult = {
            Response.success(
                listOf(
                    // u2 owes me 30,00 in g1 ...
                    expense("e1", "g1", paidBy = "me", "me" to "30.00", "u2" to "30.00"),
                    // ... but I owe u2 100,00 in g2, so overall I owe u2 70,00
                    expense("e2", "g2", paidBy = "u2", "me" to "100.00", "u2" to "100.00")
                )
            )
        }
        expenseApi.allSettlementsResult = { Response.success(listOf(pendingFrom("u2", "s_g1", "g1", "30.00"))) }

        viewModel.loadSettlements()
        advanceUntilIdle()

        val person = viewModel.uiState.value.mustPayList.single()
        assertEquals(-7000L, person.totalBalanceCents)
        assertEquals(listOf("s_g1"), person.pendingSettlements.map { it.id })
    }

    @Test
    fun loadSettlements_myPendingPaymentsAreAttachedAndReducePayableDebt() = runTest(dispatcher) {
        val group = groupDto("g1", currency = "PLN", memberIds = listOf("me", "u1"))
        groupApi.groups = { Response.success(listOf(group)) }
        expenseApi.getResult = { Response.success(listOf(expense("e1", "g1", paidBy = "u1", "me" to "50.00", "u1" to "50.00"))) }
        expenseApi.allSettlementsResult = {
            Response.success(
                listOf(
                    SettlementDto(id = "mine", groupId = "g1", fromUserId = "me", toUserId = "u1", amount = BigDecimal("20.00"), status = "pending")
                )
            )
        }

        viewModel.loadSettlements()
        advanceUntilIdle()

        val person = viewModel.uiState.value.mustPayList.single()
        // The balance changes only after approval, but the sheet must not let me pay the same 20,00 again
        assertEquals(-5000L, person.totalBalanceCents)
        assertEquals(listOf("mine"), person.outgoingPendingSettlements.map { it.id })
        assertEquals(-3000L, person.payableGroups().single().amountCents)
        assertTrue(person.pendingSettlements.isEmpty())
    }

    @Test
    fun approveSettlement_secondTapWhileRunning_isIgnored() = runTest(dispatcher) {
        viewModel.approveSettlement(settlementId = "s1", onSuccess = {}, onError = {})
        viewModel.approveSettlement(settlementId = "s1", onSuccess = {}, onError = {})
        assertEquals(setOf("s1"), viewModel.uiState.value.processingSettlementIds)

        advanceUntilIdle()

        assertEquals(1, expenseApi.approveSettlementRpcRequests.size)
        assertTrue(viewModel.uiState.value.processingSettlementIds.isEmpty())
    }

    @Test
    fun rejectSettlement_failure_releasesProcessingState() = runTest(dispatcher) {
        expenseApi.rejectSettlementRpcResult = { jsonError(400, """{"message":"Można odrzucić tylko oczekujące rozliczenie"}""") }

        var error: String? = null
        viewModel.rejectSettlement(settlementId = "s1", onSuccess = {}, onError = { error = it })
        advanceUntilIdle()

        assertEquals("Można odrzucić tylko oczekujące rozliczenie", error)
        assertTrue(viewModel.uiState.value.processingSettlementIds.isEmpty())
    }

    @Test
    fun loadSettlements_newerLoadCancelsOlderOne() = runTest(dispatcher) {
        groupApi.groups = { Response.success(listOf(groupDto("g1", currency = "PLN", memberIds = listOf("me", "u1")))) }
        val results = mutableListOf<String>()

        viewModel.loadSettlements(silent = true) { results += "first:$it" }
        viewModel.loadSettlements(silent = true) { results += "second:$it" }
        advanceUntilIdle()

        assertEquals(listOf("second:true"), results)
    }

    @Test
    fun loadSettlements_cancelledWhileFetching_doesNotReportErrorOrCallBack() = runTest(dispatcher) {
        groupApi.groups = { Response.success(listOf(groupDto("g1", currency = "PLN", memberIds = listOf("me", "u1")))) }
        val results = mutableListOf<String>()

        // The first load stops inside the expenses request ...
        expenseApi.getGate = CompletableDeferred()
        viewModel.loadSettlements(silent = true) { results += "first:$it" }
        runCurrent()

        // ... and is cancelled by a newer one while waiting for the response
        expenseApi.getGate = null
        viewModel.loadSettlements(silent = true) { results += "second:$it" }
        advanceUntilIdle()

        assertEquals(listOf("second:true"), results)
        assertNull(viewModel.uiState.value.errorMessage)
    }

    @Test
    fun loadSettlements_reportsFailureToCallback() = runTest(dispatcher) {
        groupApi.groups = { Response.success(listOf(groupDto("g1", currency = "PLN", memberIds = listOf("me", "u1")))) }
        expenseApi.getResult = { jsonError(500, "{}") }
        var loaded: Boolean? = null

        viewModel.loadSettlements(silent = true) { loaded = it }
        advanceUntilIdle()

        assertEquals(false, loaded)
    }

    @Test
    fun loadSettlements_silentFailureBeforeFirstLoad_showsErrorInsteadOfEndlessSkeleton() = runTest(dispatcher) {
        groupApi.groups = { Response.success(listOf(groupDto("g1", currency = "PLN", memberIds = listOf("me", "u1")))) }
        expenseApi.getResult = { jsonError(500, "{}") }

        viewModel.loadSettlements(silent = true, showRefreshing = false, force = true)
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertFalse(state.hasLoadedOnce)
        assertNotNull(state.errorMessage)
    }

    @Test
    fun loadSettlements_silentSuccessAfterError_clearsStaleError() = runTest(dispatcher) {
        groupApi.groups = { Response.success(listOf(groupDto("g1", currency = "PLN", memberIds = listOf("me", "u1")))) }
        viewModel.loadSettlements()
        advanceUntilIdle()
        expenseApi.getResult = { jsonError(500, "{}") }
        viewModel.loadSettlements(silent = true, showRefreshing = true)
        advanceUntilIdle()
        assertNotNull(viewModel.uiState.value.errorMessage)

        expenseApi.getResult = { Response.success(emptyList()) }
        viewModel.loadSettlements(silent = true, showRefreshing = false)
        advanceUntilIdle()

        assertNull(viewModel.uiState.value.errorMessage)
    }

    @Test
    fun resolvePayableCreditorsForGroup_returnsCreditorsAndFiltersFullyPendingDebts() = runTest(dispatcher) {
        val group = com.example.settlr.data.model.GroupDashboardState(
            id = "g1",
            groupName = "Tatry",
            currency = "EUR"
        )
        groupApi.users = {
            Response.success(
                listOf(
                    UserSearchResultDto(id = "u1", displayName = "Ania"),
                    UserSearchResultDto(id = "u2", displayName = "Bartek")
                )
            )
        }
        expenseApi.getResult = {
            Response.success(
                listOf(
                    expense("e1", "g1", paidBy = "u1", "me" to "40.00", "u1" to "40.00"),
                    expense("e2", "g1", paidBy = "u2", "me" to "25.00", "u2" to "25.00")
                )
            )
        }
        // Full 25 EUR to Bartek already sent & pending approval; 10 EUR of 40 EUR to Ania pending
        expenseApi.allSettlementsResult = {
            Response.success(
                listOf(
                    SettlementDto(id = "s1", groupId = "g1", fromUserId = "me", toUserId = "u2", amount = BigDecimal("25.00"), currency = "EUR", status = "pending"),
                    SettlementDto(id = "s2", groupId = "g1", fromUserId = "me", toUserId = "u1", amount = BigDecimal("10.00"), currency = "EUR", status = "pending")
                )
            )
        }

        var lookup: GroupSettleUpLookup? = null
        viewModel.resolvePayableCreditorsForGroup(group) { lookup = it }
        advanceUntilIdle()

        val ready = lookup as GroupSettleUpLookup.Ready
        assertEquals(1, ready.creditors.size)
        val ania = ready.creditors.single()
        assertEquals("u1", ania.userId)
        assertEquals("EUR", ania.currency)
        assertEquals(3000L, kotlin.math.abs(ania.payableGroups().single().amountCents))
    }

    @Test
    fun resolvePayableCreditorsForGroup_returnsNoDebtsWhenUserOwesNobody() = runTest(dispatcher) {
        val group = com.example.settlr.data.model.GroupDashboardState(id = "g1", groupName = "Tatry", currency = "PLN")
        expenseApi.getResult = {
            Response.success(listOf(expense("e1", "g1", paidBy = "me", "me" to "20.00", "u1" to "20.00")))
        }
        expenseApi.allSettlementsResult = { Response.success(emptyList()) }

        var lookup: GroupSettleUpLookup? = null
        viewModel.resolvePayableCreditorsForGroup(group) { lookup = it }
        advanceUntilIdle()

        assertEquals(GroupSettleUpLookup.NoDebts, lookup)
    }

    @Test
    fun loadSettlements_simplifiesDebtCycleInGroup_jaAdrianZosiaExample() = runTest(dispatcher) {
        val group = groupDto("g1", name = "🏔️ Ekipa", currency = "PLN", memberIds = listOf("ja", "adrian", "zosia"), simplifyDebts = true)
        groupApi.groups = { Response.success(listOf(group)) }
        groupApi.users = {
            Response.success(
                listOf(
                    UserSearchResultDto(id = "ja", displayName = "Ja"),
                    UserSearchResultDto(id = "adrian", displayName = "Adrian"),
                    UserSearchResultDto(id = "zosia", displayName = "Zosia")
                )
            )
        }
        // Ja owes Adrian 30 zł, Adrian owes Zosia 20 zł, Zosia owes Ja 30 zł
        expenseApi.getResult = {
            Response.success(
                listOf(
                    expense("e1", "g1", paidBy = "adrian", "ja" to "30.00"),
                    expense("e2", "g1", paidBy = "zosia", "adrian" to "20.00"),
                    expense("e3", "g1", paidBy = "ja", "zosia" to "30.00")
                )
            )
        }

        // 1. Ja's perspective: net 0, no debts to pay or collect, 1 simplified transfer in group
        SessionManager.setSession("token", "ja")
        viewModel.loadSettlements()
        advanceUntilIdle()

        val jaState = viewModel.uiState.value
        assertTrue(jaState.mustPayList.isEmpty())
        assertTrue(jaState.waitingForReturnList.isEmpty())
        assertEquals(0L, jaState.totalBalanceCents)
        assertEquals(3, jaState.totalRawTransfersCount)
        assertEquals(1, jaState.totalSimplifiedTransfersCount)
        assertEquals(2, jaState.savedTransfersCount)
        assertEquals(7000L, jaState.simplifiedPlans.single().savedVolumeCents)
        val transfer = jaState.simplifiedPlans.single().transfers.single()
        assertEquals("zosia", transfer.fromUserId)
        assertEquals("adrian", transfer.toUserId)
        assertEquals(1000L, transfer.amountCents)

        // 2. Zosia's perspective: owes only Adrian 10,00 zł
        SessionManager.setSession("token", "zosia")
        viewModel.loadSettlements()
        advanceUntilIdle()

        val zosiaState = viewModel.uiState.value
        assertEquals(listOf("adrian"), zosiaState.mustPayList.map { it.userId })
        assertEquals(-1000L, zosiaState.mustPayList.single().totalBalanceCents)
        assertTrue(zosiaState.waitingForReturnList.isEmpty())
        val zosiaTransfer = zosiaState.simplifiedPlans.single().transfers.single()
        val settleTarget = viewModel.buildSettlePersonForTransfer(zosiaTransfer)
        assertNotNull(settleTarget)
        assertEquals("adrian", settleTarget?.userId)
        assertEquals(-1000L, settleTarget?.totalBalanceCents)

        // 3. Adrian's perspective: waits only for Zosia 10,00 zł
        SessionManager.setSession("token", "adrian")
        viewModel.loadSettlements()
        advanceUntilIdle()

        val adrianState = viewModel.uiState.value
        assertTrue(adrianState.mustPayList.isEmpty())
        assertEquals(listOf("zosia"), adrianState.waitingForReturnList.map { it.userId })
        assertEquals(1000L, adrianState.waitingForReturnList.single().totalBalanceCents)

        // 4. After Zosia pays Adrian 10 zł and Adrian approves, counters reset to 0
        expenseApi.allSettlementsResult = {
            Response.success(
                listOf(
                    SettlementDto(
                        id = "s_done", groupId = "g1", fromUserId = "zosia", toUserId = "adrian",
                        amount = BigDecimal("10.00"), currency = "PLN", status = "settled"
                    )
                )
            )
        }
        viewModel.loadSettlements()
        advanceUntilIdle()

        val settledState = viewModel.uiState.value
        assertTrue(settledState.mustPayList.isEmpty())
        assertTrue(settledState.waitingForReturnList.isEmpty())
        assertTrue(settledState.simplifiedPlans.isEmpty())
        assertEquals(0, settledState.totalRawTransfersCount)
        assertEquals(0, settledState.totalSimplifiedTransfersCount)
        assertEquals(0, settledState.savedTransfersCount)
    }

    @Test
    fun resolvePayableCreditorsForGroup_usesSimplifiedDebts() = runTest(dispatcher) {
        val group = com.example.settlr.data.model.GroupDashboardState(
            id = "g1",
            groupName = "Ekipa",
            currency = "PLN",
            simplifyDebts = true
        )
        groupApi.users = {
            Response.success(
                listOf(
                    UserSearchResultDto(id = "adrian", displayName = "Adrian"),
                    UserSearchResultDto(id = "zosia", displayName = "Zosia")
                )
            )
        }
        expenseApi.getResult = {
            Response.success(
                listOf(
                    expense("e1", "g1", paidBy = "adrian", "ja" to "30.00"),
                    expense("e2", "g1", paidBy = "zosia", "adrian" to "20.00"),
                    expense("e3", "g1", paidBy = "ja", "zosia" to "30.00")
                )
            )
        }

        SessionManager.setSession("token", "ja")
        var jaLookup: GroupSettleUpLookup? = null
        viewModel.resolvePayableCreditorsForGroup(group) { jaLookup = it }
        advanceUntilIdle()
        assertEquals(GroupSettleUpLookup.NoDebts, jaLookup)

        SessionManager.setSession("token", "zosia")
        var zosiaLookup: GroupSettleUpLookup? = null
        viewModel.resolvePayableCreditorsForGroup(group) { zosiaLookup = it }
        advanceUntilIdle()
        val ready = zosiaLookup as GroupSettleUpLookup.Ready
        assertEquals(1, ready.creditors.size)
        assertEquals("adrian", ready.creditors.single().userId)
        assertEquals(-1000L, ready.creditors.single().totalBalanceCents)
    }

    @Test
    fun buildSettlePersonForTransfer_tracksOutgoingPendingEvenWhenCrossGroupNetBalanceIsZero() = runTest(dispatcher) {
        // g1: I owe u1 30 zł; g2: u1 owes me 30 zł -> overall cross-group net with u1 is 0
        // (u1 appears in neither mustPayList nor waitingForReturnList)
        val g1 = groupDto("g1", name = "🏔️ Tatry", currency = "PLN", memberIds = listOf("me", "u1"))
        val g2 = groupDto("g2", name = "🍕 Obiady", currency = "PLN", memberIds = listOf("me", "u1"))
        groupApi.groups = { Response.success(listOf(g1, g2)) }
        groupApi.users = { Response.success(listOf(UserSearchResultDto(id = "u1", displayName = "Kasia"))) }
        expenseApi.getResult = {
            Response.success(
                listOf(
                    expense("e1", "g1", paidBy = "u1", "me" to "30.00", "u1" to "30.00"),
                    expense("e2", "g2", paidBy = "me", "me" to "30.00", "u1" to "30.00")
                )
            )
        }

        // Case 1: Full 30 zł already sent and pending in g1 -> must NOT be payable again
        expenseApi.allSettlementsResult = {
            Response.success(
                listOf(
                    SettlementDto(
                        id = "s_full", groupId = "g1", fromUserId = "me", toUserId = "u1",
                        amount = BigDecimal("30.00"), currency = "PLN", status = "pending"
                    )
                )
            )
        }
        viewModel.loadSettlements()
        advanceUntilIdle()

        val stateFull = viewModel.uiState.value
        // Outgoing pending payment stays visible on u1 even when cross-group balance is 0
        assertEquals(listOf("u1"), stateFull.mustPayList.map { it.userId })
        assertEquals(0L, stateFull.mustPayList.single().totalBalanceCents)
        assertEquals(listOf("s_full"), stateFull.mustPayList.single().outgoingPendingSettlements.map { it.id })
        assertTrue(stateFull.mustPayList.single().payableGroups().isEmpty())
        assertTrue(stateFull.waitingForReturnList.isEmpty())
        assertEquals(0L, stateFull.totalToPayCents)
        val g1Transfer = stateFull.simplifiedPlans.first { it.groupId == "g1" }.transfers.single()
        assertNull(viewModel.buildSettlePersonForTransfer(g1Transfer))

        // Case 2: Only 10 zł pending in g1 -> remaining payable amount must be 20 zł
        expenseApi.allSettlementsResult = {
            Response.success(
                listOf(
                    SettlementDto(
                        id = "s_part", groupId = "g1", fromUserId = "me", toUserId = "u1",
                        amount = BigDecimal("10.00"), currency = "PLN", status = "pending"
                    )
                )
            )
        }
        viewModel.loadSettlements()
        advanceUntilIdle()

        val g1TransferPartial = viewModel.uiState.value.simplifiedPlans.first { it.groupId == "g1" }.transfers.single()
        val settleTarget = viewModel.buildSettlePersonForTransfer(g1TransferPartial)
        assertNotNull(settleTarget)
        assertEquals(-2000L, settleTarget!!.payableGroups().single().amountCents)
    }

    @Test
    fun pendingToB_whenNewExpenseShiftsPlanToC_blocksDoublePayEverywhereAndKeepsBVisible() = runTest(dispatcher) {
        // A owes B 30 zł and submits pending 30 zł to B; then C pays 30 zł for B -> simplified plan shifts to A -> C 30 zł.
        val group = groupDto("g1", name = "🏔️ Ekipa", currency = "PLN", memberIds = listOf("a", "b", "c"), simplifyDebts = true)
        groupApi.groups = { Response.success(listOf(group)) }
        groupApi.users = {
            Response.success(
                listOf(
                    UserSearchResultDto(id = "a", displayName = "Ala"),
                    UserSearchResultDto(id = "b", displayName = "Bartek"),
                    UserSearchResultDto(id = "c", displayName = "Celina")
                )
            )
        }
        expenseApi.getResult = {
            Response.success(
                listOf(
                    expense("e1", "g1", paidBy = "b", "a" to "30.00"),
                    expense("e2", "g1", paidBy = "c", "b" to "30.00")
                )
            )
        }
        expenseApi.allSettlementsResult = {
            Response.success(
                listOf(
                    SettlementDto(
                        id = "s_ab", groupId = "g1", fromUserId = "a", toUserId = "b",
                        amount = BigDecimal("30.00"), currency = "PLN", status = "pending"
                    )
                )
            )
        }

        SessionManager.setSession("token", "a")
        viewModel.loadSettlements()
        advanceUntilIdle()

        val state = viewModel.uiState.value
        // 1. Settlements tab: C is shown with -30 zł official balance, but cannot be paid; B stays visible with pending 30 zł
        assertEquals(listOf("c", "b"), state.mustPayList.map { it.userId })
        val cItem = state.mustPayList.first { it.userId == "c" }
        val bItem = state.mustPayList.first { it.userId == "b" }
        assertEquals(-3000L, cItem.totalBalanceCents)
        assertTrue("A must not be able to pay C while 30 zł to B is pending", cItem.payableGroups().isEmpty())
        assertEquals(0L, bItem.totalBalanceCents)
        assertEquals(listOf("s_ab"), bItem.outgoingPendingSettlements.map { it.id })
        assertEquals(1, state.creditorsCount)
        assertEquals(3000L, state.totalToPayCents)

        // 2. Optimal settlement plan: transfer A -> C is NOT payable
        val transferAC = state.simplifiedPlans.single().transfers.single()
        assertEquals("c", transferAC.toUserId)
        assertNull(viewModel.buildSettlePersonForTransfer(transferAC))

        // 3. Group settle-up lookup: reports AllPendingApproval instead of letting A pay C
        val dashboardGroup = com.example.settlr.data.model.GroupDashboardState(
            id = "g1", groupName = "Ekipa", currency = "PLN", simplifyDebts = true
        )
        var lookupFull: GroupSettleUpLookup? = null
        viewModel.resolvePayableCreditorsForGroup(dashboardGroup) { lookupFull = it }
        advanceUntilIdle()
        assertEquals(GroupSettleUpLookup.AllPendingApproval, lookupFull)

        // 4. Partial pending (10 zł to B): A can pay C only the remaining 20 zł across all 3 surfaces
        expenseApi.allSettlementsResult = {
            Response.success(
                listOf(
                    SettlementDto(
                        id = "s_ab_part", groupId = "g1", fromUserId = "a", toUserId = "b",
                        amount = BigDecimal("10.00"), currency = "PLN", status = "pending"
                    )
                )
            )
        }
        viewModel.loadSettlements()
        advanceUntilIdle()

        val partialState = viewModel.uiState.value
        val cPartial = partialState.mustPayList.first { it.userId == "c" }
        assertEquals(-2000L, cPartial.payableGroups().single().amountCents)
        val planTarget = viewModel.buildSettlePersonForTransfer(partialState.simplifiedPlans.single().transfers.single())
        assertNotNull(planTarget)
        assertEquals(-2000L, planTarget!!.payableGroups().single().amountCents)

        var lookupPartial: GroupSettleUpLookup? = null
        viewModel.resolvePayableCreditorsForGroup(dashboardGroup) { lookupPartial = it }
        advanceUntilIdle()
        val ready = lookupPartial as GroupSettleUpLookup.Ready
        assertEquals(listOf("c"), ready.creditors.map { it.userId })
        assertEquals(-2000L, ready.creditors.single().payableGroups().single().amountCents)
    }

    @Test
    fun formerMemberWithOpenBalance_fallsBackToPairwiseInLoadSettlementsAndGroupSettleUp() = runTest(dispatcher) {
        // A owes B 30 zł, B owes C 30 zł, and C left the group (active members: a, b).
        val group = groupDto("g1", name = "🏔️ Ekipa", currency = "PLN", memberIds = listOf("a", "b"), simplifyDebts = true)
        groupApi.groups = { Response.success(listOf(group)) }
        groupApi.users = {
            Response.success(
                listOf(
                    UserSearchResultDto(id = "a", displayName = "Ala"),
                    UserSearchResultDto(id = "b", displayName = "Bartek"),
                    UserSearchResultDto(id = "c", displayName = "Celina")
                )
            )
        }
        expenseApi.getResult = {
            Response.success(
                listOf(
                    expense("e1", "g1", paidBy = "b", "a" to "30.00"),
                    expense("e2", "g1", paidBy = "c", "b" to "30.00")
                )
            )
        }

        SessionManager.setSession("token", "a")
        viewModel.loadSettlements()
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertEquals(listOf("b"), state.mustPayList.map { it.userId })
        assertEquals(-3000L, state.mustPayList.single().totalBalanceCents)
        assertTrue(state.simplifiedPlans.single().simplificationPausedForFormerMembers)
        assertFalse(state.simplifiedPlans.single().isSimplificationActive)

        val dashboardGroup = com.example.settlr.data.model.GroupDashboardState(
            id = "g1",
            groupName = "Ekipa",
            currency = "PLN",
            simplifyDebts = true,
            memberUserIds = listOf("a", "b")
        )
        var lookup: GroupSettleUpLookup? = null
        viewModel.resolvePayableCreditorsForGroup(dashboardGroup) { lookup = it }
        advanceUntilIdle()
        val ready = lookup as GroupSettleUpLookup.Ready
        assertEquals(listOf("b"), ready.creditors.map { it.userId })
        assertEquals(-3000L, ready.creditors.single().payableGroups().single().amountCents)
    }

    @Test
    fun loadSettlements_silentWithoutRefresh_skipsUnlessForcedAfterSettingsChange() = runTest(dispatcher) {
        var simplifyEnabled = false
        groupApi.groups = {
            Response.success(
                listOf(groupDto("g1", name = "🏔️ Ekipa", currency = "PLN", memberIds = listOf("me", "u1"), simplifyDebts = simplifyEnabled))
            )
        }
        expenseApi.getResult = {
            Response.success(listOf(expense("e1", "g1", paidBy = "u1", "me" to "30.00")))
        }

        // First load starts with simplifyDebts = false and pauses waiting for expenses
        val gate = CompletableDeferred<Unit>()
        expenseApi.getGate = gate
        viewModel.loadSettlements(silent = true, showRefreshing = false)
        runCurrent()

        // Backend now has simplifyDebts = true
        simplifyEnabled = true

        // Without force = true, a silent non-refresh call while a load is active is ignored
        viewModel.loadSettlements(silent = true, showRefreshing = false)
        gate.complete(Unit)
        advanceUntilIdle()
        assertFalse(viewModel.uiState.value.simplifiedPlans.single().simplifyDebtsEnabled)

        // Start another slow load with stale simplifyDebts = false, then force reload after saving true
        simplifyEnabled = false
        val secondGate = CompletableDeferred<Unit>()
        expenseApi.getGate = secondGate
        viewModel.loadSettlements(silent = true, showRefreshing = false)
        runCurrent()

        simplifyEnabled = true
        expenseApi.getGate = null
        viewModel.loadSettlements(silent = true, showRefreshing = false, force = true)
        advanceUntilIdle()

        assertTrue(viewModel.uiState.value.simplifiedPlans.single().simplifyDebtsEnabled)
        assertNull(viewModel.uiState.value.errorMessage)
    }

    @Test
    fun resolvePayableCreditorsForGroup_usesFreshGroupStateWhenMemberLeft() = runTest(dispatcher) {
        // Server already reflects that C left the group (active members: a, b),
        // while the caller still holds a stale GroupDashboardState that includes C.
        val freshServerGroup = groupDto("g1", name = "🏔️ Ekipa", currency = "PLN", memberIds = listOf("a", "b"), simplifyDebts = true)
        groupApi.groups = { Response.success(listOf(freshServerGroup)) }
        groupApi.users = {
            Response.success(
                listOf(
                    UserSearchResultDto(id = "a", displayName = "Ala"),
                    UserSearchResultDto(id = "b", displayName = "Bartek"),
                    UserSearchResultDto(id = "c", displayName = "Celina")
                )
            )
        }
        expenseApi.getResult = {
            Response.success(
                listOf(
                    expense("e1", "g1", paidBy = "b", "a" to "30.00"),
                    expense("e2", "g1", paidBy = "c", "b" to "30.00")
                )
            )
        }

        SessionManager.setSession("token", "a")
        val staleUiGroup = com.example.settlr.data.model.GroupDashboardState(
            id = "g1",
            groupName = "Ekipa",
            currency = "PLN",
            simplifyDebts = true,
            memberUserIds = listOf("a", "b", "c")
        )
        var lookup: GroupSettleUpLookup? = null
        viewModel.resolvePayableCreditorsForGroup(staleUiGroup) { lookup = it }
        advanceUntilIdle()

        val ready = lookup as GroupSettleUpLookup.Ready
        assertEquals(listOf("b"), ready.creditors.map { it.userId })
        assertEquals(-3000L, ready.creditors.single().payableGroups().single().amountCents)
    }

    private fun expense(id: String, groupId: String, paidBy: String, vararg shares: Pair<String, String>): ExpenseDto {
        val splits = shares.map { (userId, amount) -> ExpenseSplitDto(expenseId = id, userId = userId, shareAmount = BigDecimal(amount)) }
        return ExpenseDto(
            id = id, groupId = groupId, paidBy = paidBy, title = id,
            amount = splits.fold(BigDecimal.ZERO) { sum, split -> sum + split.shareAmount },
            currency = "PLN", splits = splits
        )
    }

    private fun pendingFrom(fromUserId: String, id: String, groupId: String, amount: String) = SettlementDto(
        id = id, groupId = groupId, fromUserId = fromUserId, toUserId = "me",
        amount = BigDecimal(amount), currency = "PLN", status = "pending"
    )
}
