package com.example.settlr.ui.viewmodels

import com.example.settlr.data.model.GroupDashboardState
import com.example.settlr.data.model.SplitMethod
import com.example.settlr.data.remote.SessionManager
import com.example.settlr.data.remote.UserSearchResultDto
import com.example.settlr.data.repository.ExpenseRepository
import com.example.settlr.data.repository.GroupRepository
import com.example.settlr.fakes.FakeExpenseApiService
import com.example.settlr.fakes.FakeGroupApiService
import com.example.settlr.fakes.groupDto
import com.example.settlr.fakes.jsonError
import kotlinx.coroutines.CompletableDeferred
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
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import retrofit2.Response
import java.io.IOException
import java.math.BigDecimal

@OptIn(ExperimentalCoroutinesApi::class)
class AddExpenseViewModelTest {

    private val dispatcher = StandardTestDispatcher()
    private lateinit var groupApi: FakeGroupApiService
    private lateinit var expenseApi: FakeExpenseApiService
    private lateinit var viewModel: AddExpenseViewModel

    private val group = GroupDashboardState(id = "g1", groupName = "Tatry", currency = "PLN")

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        SessionManager.setSession("token", "me")
        groupApi = FakeGroupApiService().apply {
            groupById = { Response.success(listOf(groupDto("g1", memberIds = listOf("me", "a", "b")))) }
            users = {
                Response.success(
                    listOf(
                        UserSearchResultDto(id = "a", displayName = "Kasia"),
                        UserSearchResultDto(id = "b", displayName = "Tomek")
                    )
                )
            }
        }
        expenseApi = FakeExpenseApiService()
        viewModel = AddExpenseViewModel(GroupRepository(groupApi), ExpenseRepository(expenseApi))
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
        SessionManager.clear()
    }

    private val state get() = viewModel.uiState.value

    private fun startAndLoad() {
        viewModel.start(group)
        dispatcher.scheduler.advanceUntilIdle()
    }

    private fun previewOf() = state.preview.associate { it.userId to it.amountCents }

    // ---------- start ----------

    @Test
    fun start_loadsMembersSelectsEveryoneAndDefaultsPayerToMe() = runTest(dispatcher) {
        startAndLoad()

        assertFalse(state.isLoadingMembers)
        assertEquals(group, state.group)
        assertEquals(listOf("me", "a", "b"), state.participants.map { it.userId })
        assertEquals(listOf("Ty", "Kasia", "Tomek"), state.participants.map { it.name })
        assertTrue(state.participants.all { it.isSelected })
        assertEquals("me", state.payerId)
        assertEquals(SplitMethod.EQUAL, state.splitMethod)
        assertEquals("Inne", state.category)
    }

    @Test
    fun start_showsLoadingWhileMembersAreFetched() = runTest(dispatcher) {
        viewModel.start(group)
        assertTrue(state.isLoadingMembers)
        advanceUntilIdle()
        assertFalse(state.isLoadingMembers)
    }

    @Test
    fun start_currentUserNotMember_defaultsPayerToFirstMember() = runTest(dispatcher) {
        SessionManager.setSession("token", "outsider")
        startAndLoad()
        assertEquals(state.participants.first().userId, state.payerId)
    }

    @Test
    fun start_membersRequestFails_reportsError() = runTest(dispatcher) {
        groupApi.groupById = { jsonError(500) }
        startAndLoad()

        assertFalse(state.isLoadingMembers)
        assertTrue(state.participants.isEmpty())
        assertEquals("Nie udało się pobrać uczestników grupy", state.errorMessage)
    }

    @Test
    fun start_resetsFormLeftFromPreviousExpense() = runTest(dispatcher) {
        startAndLoad()
        viewModel.onTitleChange("Stary")
        viewModel.onAmountChange("10")
        viewModel.onSplitMethodSelected(SplitMethod.SHARES)

        startAndLoad()

        assertEquals("", state.title)
        assertEquals("", state.amountText)
        assertEquals(SplitMethod.EQUAL, state.splitMethod)
    }

    // ---------- amount + equal preview ----------

    @Test
    fun equal_previewSplitsAmountAcrossSelectedParticipants() = runTest(dispatcher) {
        startAndLoad()
        viewModel.onAmountChange("100")

        assertEquals(mapOf("me" to 3334L, "a" to 3333L, "b" to 3333L), previewOf())
        assertNull(state.splitError)
        assertNull(state.amountError)
    }

    @Test
    fun amount_invalidText_showsErrorAndClearsPreview() = runTest(dispatcher) {
        startAndLoad()
        viewModel.onAmountChange("12,345")

        assertEquals("Podaj poprawną kwotę", state.amountError)
        assertTrue(state.preview.isEmpty())
    }

    @Test
    fun amount_blank_hasNoErrorYet() = runTest(dispatcher) {
        startAndLoad()
        viewModel.onAmountChange("")
        assertNull(state.amountError)
        assertTrue(state.preview.isEmpty())
    }

    @Test
    fun amount_tooLarge_isRejected() = runTest(dispatcher) {
        startAndLoad()
        viewModel.onAmountChange("10000000")
        assertEquals("Kwota jest zbyt duża", state.amountError)
        assertTrue(state.preview.isEmpty())
    }

    @Test
    fun toggleParticipant_recalculatesPreview() = runTest(dispatcher) {
        startAndLoad()
        viewModel.onAmountChange("90")
        viewModel.onParticipantToggled("b")

        assertFalse(state.participants.first { it.userId == "b" }.isSelected)
        assertEquals(mapOf("me" to 4500L, "a" to 4500L), previewOf())

        viewModel.onParticipantToggled("b")
        assertEquals(3, state.preview.size)
    }

    @Test
    fun deselectingEveryone_showsSplitError() = runTest(dispatcher) {
        startAndLoad()
        viewModel.onAmountChange("90")
        listOf("me", "a", "b").forEach(viewModel::onParticipantToggled)

        assertEquals("Wybierz co najmniej jedną osobę do podziału", state.splitError)
        assertTrue(state.preview.isEmpty())
        assertFalse(state.canSubmit)
    }

    // ---------- exact ----------

    @Test
    fun exact_mismatchingSum_showsBothAmounts() = runTest(dispatcher) {
        startAndLoad()
        viewModel.onAmountChange("90")
        viewModel.onSplitMethodSelected(SplitMethod.EXACT)
        viewModel.onExactAmountChange("me", "20")
        viewModel.onExactAmountChange("a", "20,00")

        assertEquals("Suma kwot (40,00 zł) różni się od kwoty wydatku (90,00 zł)", state.splitError)
    }

    @Test
    fun exact_matchingSum_buildsPreviewAndTreatsBlankAsZero() = runTest(dispatcher) {
        startAndLoad()
        viewModel.onAmountChange("90")
        viewModel.onSplitMethodSelected(SplitMethod.EXACT)
        viewModel.onExactAmountChange("me", "60")
        viewModel.onExactAmountChange("a", "30")

        assertNull(state.splitError)
        assertEquals(mapOf("me" to 6000L, "a" to 3000L), previewOf())
    }

    @Test
    fun exact_invalidPersonAmount_namesThePerson() = runTest(dispatcher) {
        startAndLoad()
        viewModel.onAmountChange("90")
        viewModel.onSplitMethodSelected(SplitMethod.EXACT)
        viewModel.onExactAmountChange("a", "dużo")

        assertEquals("Nieprawidłowa kwota dla: Kasia", state.splitError)
    }

    @Test
    fun exact_deselectedParticipantInputIsIgnored() = runTest(dispatcher) {
        startAndLoad()
        viewModel.onAmountChange("90")
        viewModel.onSplitMethodSelected(SplitMethod.EXACT)
        viewModel.onExactAmountChange("me", "90")
        viewModel.onExactAmountChange("b", "50")
        viewModel.onParticipantToggled("b")

        assertNull(state.splitError)
        assertEquals(mapOf("me" to 9000L), previewOf())
    }

    // ---------- percent ----------

    @Test
    fun percent_notSummingTo100_showsActualSum() = runTest(dispatcher) {
        startAndLoad()
        viewModel.onAmountChange("100")
        viewModel.onSplitMethodSelected(SplitMethod.PERCENT)
        viewModel.onPercentChange("me", "50")
        viewModel.onPercentChange("a", "40")

        assertEquals("Procenty sumują się do 90%, a powinny do 100%", state.splitError)
    }

    @Test
    fun percent_decimalSumShownWithComma() = runTest(dispatcher) {
        startAndLoad()
        viewModel.onAmountChange("100")
        viewModel.onSplitMethodSelected(SplitMethod.PERCENT)
        viewModel.onPercentChange("me", "33,5")

        assertEquals("Procenty sumują się do 33,5%, a powinny do 100%", state.splitError)
    }

    @Test
    fun percent_validSplit_buildsPreviewWithPercents() = runTest(dispatcher) {
        startAndLoad()
        viewModel.onAmountChange("200")
        viewModel.onSplitMethodSelected(SplitMethod.PERCENT)
        viewModel.onPercentChange("me", "75")
        viewModel.onPercentChange("a", "25")

        assertNull(state.splitError)
        assertEquals(mapOf("me" to 15000L, "a" to 5000L), previewOf())
        assertEquals(0, BigDecimal("75").compareTo(state.preview.first { it.userId == "me" }.percent))
    }

    @Test
    fun percent_invalidInput_namesThePerson() = runTest(dispatcher) {
        startAndLoad()
        viewModel.onAmountChange("100")
        viewModel.onSplitMethodSelected(SplitMethod.PERCENT)
        viewModel.onPercentChange("b", "50%")

        assertEquals("Nieprawidłowy procent dla: Tomek", state.splitError)
    }

    // ---------- shares ----------

    @Test
    fun shares_defaultWeightsSplitEqually() = runTest(dispatcher) {
        startAndLoad()
        viewModel.onAmountChange("90")
        viewModel.onSplitMethodSelected(SplitMethod.SHARES)

        assertTrue(state.participants.all { it.weight == "1" })
        assertEquals(mapOf("me" to 3000L, "a" to 3000L, "b" to 3000L), previewOf())
    }

    @Test
    fun shares_customWeights() = runTest(dispatcher) {
        startAndLoad()
        viewModel.onAmountChange("100")
        viewModel.onSplitMethodSelected(SplitMethod.SHARES)
        viewModel.onWeightChange("me", "2")
        viewModel.onWeightChange("b", "0")

        assertEquals(mapOf("me" to 6667L, "a" to 3333L), previewOf())
    }

    @Test
    fun shares_allZero_showsError() = runTest(dispatcher) {
        startAndLoad()
        viewModel.onAmountChange("100")
        viewModel.onSplitMethodSelected(SplitMethod.SHARES)
        listOf("me", "a", "b").forEach { viewModel.onWeightChange(it, "0") }

        assertEquals("Suma wag musi być większa od zera", state.splitError)
    }

    @Test
    fun shares_invalidWeight_namesThePerson() = runTest(dispatcher) {
        startAndLoad()
        viewModel.onAmountChange("100")
        viewModel.onSplitMethodSelected(SplitMethod.SHARES)
        viewModel.onWeightChange("a", "-1")

        assertEquals("Nieprawidłowa waga dla: Kasia", state.splitError)
    }

    // ---------- payer / category ----------

    @Test
    fun payer_canBeAnyMember_butUnknownIdsAreIgnored() = runTest(dispatcher) {
        startAndLoad()
        viewModel.onPayerSelected("a")
        assertEquals("a", state.payerId)

        viewModel.onPayerSelected("stranger")
        assertEquals("a", state.payerId)
    }

    @Test
    fun category_unknownValueIsIgnored() = runTest(dispatcher) {
        startAndLoad()
        viewModel.onCategorySelected("Jedzenie")
        assertEquals("Jedzenie", state.category)
        viewModel.onCategorySelected("Kosmos")
        assertEquals("Jedzenie", state.category)
    }

    // ---------- submit ----------

    private fun fillValidForm() {
        viewModel.onTitleChange("  Pizza  ")
        viewModel.onDescriptionChange("  piątek ")
        viewModel.onAmountChange("90")
        viewModel.onCategorySelected("Jedzenie")
        viewModel.onPayerSelected("a")
    }

    @Test
    fun canSubmit_onlyWhenFormIsValid() = runTest(dispatcher) {
        startAndLoad()
        assertFalse(state.canSubmit)
        fillValidForm()
        assertTrue(state.canSubmit)
    }

    @Test
    fun submit_validForm_savesExpenseWithMappedFields() = runTest(dispatcher) {
        startAndLoad()
        fillValidForm()

        viewModel.submit()
        advanceUntilIdle()

        val request = expenseApi.createRequests.single()
        assertEquals("g1", request.groupId)
        assertEquals("Pizza", request.title)
        assertEquals("piątek", request.description)
        assertEquals(BigDecimal("90.00"), request.amount)
        assertEquals("PLN", request.currency)
        assertEquals("a", request.paidBy)
        assertEquals("Jedzenie", request.category)
        assertEquals("equal", request.splitMethod)
        assertEquals(listOf("me", "a", "b"), request.splits.map { it.userId })
        assertTrue(state.isSaved)
        assertFalse(state.isSaving)
        assertNull(state.errorMessage)
    }

    @Test
    fun submit_blankTitle_isRejectedLocally() = runTest(dispatcher) {
        startAndLoad()
        fillValidForm()
        viewModel.onTitleChange("   ")

        viewModel.submit()
        advanceUntilIdle()

        assertEquals("Podaj nazwę wydatku", state.errorMessage)
        assertTrue(expenseApi.createRequests.isEmpty())
    }

    @Test
    fun submit_tooLongTitle_isRejectedLocally() = runTest(dispatcher) {
        startAndLoad()
        fillValidForm()
        viewModel.onTitleChange("x".repeat(101))

        viewModel.submit()

        assertEquals("Nazwa wydatku może mieć maksymalnie 100 znaków", state.errorMessage)
        assertTrue(expenseApi.createRequests.isEmpty())
    }

    @Test
    fun submit_zeroAmount_isRejectedLocally() = runTest(dispatcher) {
        startAndLoad()
        fillValidForm()
        viewModel.onAmountChange("0")

        viewModel.submit()

        assertEquals("Podaj kwotę większą od zera", state.errorMessage)
        assertTrue(expenseApi.createRequests.isEmpty())
    }

    @Test
    fun submit_invalidSplit_reportsSplitError() = runTest(dispatcher) {
        startAndLoad()
        fillValidForm()
        viewModel.onSplitMethodSelected(SplitMethod.PERCENT)

        viewModel.submit()

        assertEquals("Procenty sumują się do 0%, a powinny do 100%", state.errorMessage)
        assertTrue(expenseApi.createRequests.isEmpty())
    }

    @Test
    fun submit_beforeMembersLoaded_isRejected() = runTest(dispatcher) {
        viewModel.onTitleChange("Pizza")
        viewModel.onAmountChange("10")

        viewModel.submit()

        assertEquals("Nie wybrano grupy", state.errorMessage)
        assertTrue(expenseApi.createRequests.isEmpty())
    }

    @Test
    fun submit_serverError_showsMessageAndAllowsRetry() = runTest(dispatcher) {
        expenseApi.createResult = { jsonError(400, """{"message":"Płacący musi być członkiem grupy"}""") }
        startAndLoad()
        fillValidForm()

        viewModel.submit()
        advanceUntilIdle()

        assertEquals("Nie udało się zapisać wydatku: Płacący musi być członkiem grupy", state.errorMessage)
        assertFalse(state.isSaving)
        assertFalse(state.isSaved)
        assertTrue(state.canSubmit)
    }

    @Test
    fun submit_networkError_showsMessage() = runTest(dispatcher) {
        expenseApi.createResult = { throw IOException("offline") }
        startAndLoad()
        fillValidForm()

        viewModel.submit()
        advanceUntilIdle()

        assertEquals("Nie udało się zapisać wydatku: offline", state.errorMessage)
    }

    @Test
    fun submit_whileSaving_isIgnored() = runTest(dispatcher) {
        val gate = CompletableDeferred<Unit>()
        expenseApi.createGate = gate
        startAndLoad()
        fillValidForm()

        viewModel.submit()
        advanceUntilIdle()
        assertTrue(state.isSaving)
        assertFalse(state.canSubmit)

        viewModel.submit()
        advanceUntilIdle()
        gate.complete(Unit)
        advanceUntilIdle()

        assertEquals(1, expenseApi.createRequests.size)
        assertTrue(state.isSaved)
    }

    @Test
    fun consumeSaved_resetsEvent() = runTest(dispatcher) {
        startAndLoad()
        fillValidForm()
        viewModel.submit()
        advanceUntilIdle()

        viewModel.consumeSaved()
        assertFalse(state.isSaved)
    }

    @Test
    fun clearError_removesMessage() = runTest(dispatcher) {
        startAndLoad()
        viewModel.submit()
        assertTrue(state.errorMessage != null)
        viewModel.clearError()
        assertNull(state.errorMessage)
    }
}
