package com.example.settlr.ui.viewmodels

import com.example.settlr.data.model.GroupDashboardState
import com.example.settlr.data.model.SplitMethod
import com.example.settlr.data.remote.GroupSplitRuleDto
import com.example.settlr.data.remote.SessionManager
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
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import retrofit2.Response
import java.math.BigDecimal

/** Advanced split rules in the add-expense form: several payers, corrections, items and group defaults. */
@OptIn(ExperimentalCoroutinesApi::class)
class AddExpenseAdvancedRulesTest {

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
                Response.success(listOf(UserSearchResultDto(id = "a", displayName = "Kasia"), UserSearchResultDto(id = "b", displayName = "Tomek")))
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

    private fun fillBasics(amount: String = "100") {
        viewModel.onTitleChange("Kolacja")
        viewModel.onAmountChange(amount)
    }

    // ---------- several payers ----------

    @Test
    fun multiplePayers_startsWithCurrentPayerSelectedPayingEverything() = runTest(dispatcher) {
        startAndLoad()
        fillBasics()
        viewModel.onMultiplePayersToggled()

        assertTrue(state.isMultiPayer)
        assertEquals(listOf("me"), state.participants.filter { it.isPayer }.map { it.userId })
        assertEquals(mapOf("me" to 10000L), state.payerPreview.associate { it.userId to it.amountCents })
        assertNull(state.payerError)
        assertTrue(state.canSubmit)
    }

    @Test
    fun multiplePayers_amountsMustSumToTotal() = runTest(dispatcher) {
        startAndLoad()
        fillBasics()
        viewModel.onMultiplePayersToggled()
        viewModel.onPayerToggled("a")
        viewModel.onPayerAmountChange("me", "60")
        viewModel.onPayerAmountChange("a", "30")

        assertEquals("Suma wpłat (90,00 zł) różni się od kwoty wydatku (100,00 zł)", state.payerError)
        assertFalse(state.canSubmit)

        viewModel.onPayerAmountChange("a", "40")
        assertNull(state.payerError)
        assertEquals(mapOf("me" to 6000L, "a" to 4000L), state.payerPreview.associate { it.userId to it.amountCents })
    }

    @Test
    fun multiplePayers_invalidAmount_namesThePerson() = runTest(dispatcher) {
        startAndLoad()
        fillBasics()
        viewModel.onMultiplePayersToggled()
        viewModel.onPayerToggled("a")
        viewModel.onPayerAmountChange("a", "abc")

        assertEquals("Nieprawidłowa kwota wpłaty dla: Kasia", state.payerError)
    }

    @Test
    fun multiplePayers_amountsNotTypedYet_asksForAmounts() = runTest(dispatcher) {
        startAndLoad()
        fillBasics("10")
        viewModel.onMultiplePayersToggled()
        viewModel.onPayerToggled("a")

        assertEquals("Wpisz, ile zapłaciła każda osoba (razem 10,00 zł)", state.payerError)
        assertFalse(state.canSubmit)
    }

    @Test
    fun multiplePayers_noneSelected_showsError() = runTest(dispatcher) {
        startAndLoad()
        fillBasics()
        viewModel.onMultiplePayersToggled()
        viewModel.onPayerToggled("me")

        assertEquals("Wybierz co najmniej jedną osobę, która zapłaciła", state.payerError)
        assertFalse(state.canSubmit)
    }

    @Test
    fun multiplePayers_submitSendsPayersAndLargestPayerAsPrimary() = runTest(dispatcher) {
        startAndLoad()
        fillBasics()
        viewModel.onMultiplePayersToggled()
        viewModel.onPayerToggled("a")
        viewModel.onPayerAmountChange("me", "30")
        viewModel.onPayerAmountChange("a", "70")

        viewModel.submit()
        advanceUntilIdle()

        val request = expenseApi.createRequests.single()
        assertEquals("a", request.paidBy)
        assertEquals(listOf("me", "a"), request.payers!!.map { it.userId })
        assertEquals(listOf(BigDecimal("30.00"), BigDecimal("70.00")), request.payers!!.map { it.amount })
        assertTrue(state.isSaved)
    }

    @Test
    fun turningMultiplePayersOff_returnsToSinglePayer() = runTest(dispatcher) {
        startAndLoad()
        fillBasics()
        viewModel.onMultiplePayersToggled()
        viewModel.onPayerToggled("a")
        viewModel.onMultiplePayersToggled()

        assertFalse(state.isMultiPayer)
        assertNull(state.payerError)
        viewModel.submit()
        advanceUntilIdle()
        assertNull(expenseApi.createRequests.single().payers)
        assertEquals("me", expenseApi.createRequests.single().paidBy)
    }

    // ---------- corrections ----------

    @Test
    fun adjustments_addExtraOnTopOfEqualSplit() = runTest(dispatcher) {
        startAndLoad()
        fillBasics("100")
        viewModel.onSplitMethodSelected(SplitMethod.ADJUSTMENT)
        viewModel.onAdjustmentChange("b", "+10")

        assertNull(state.splitError)
        assertEquals(mapOf("me" to 3000L, "a" to 3000L, "b" to 4000L), previewOf())
    }

    @Test
    fun adjustments_negativeShare_showsError() = runTest(dispatcher) {
        startAndLoad()
        fillBasics("30")
        viewModel.onSplitMethodSelected(SplitMethod.ADJUSTMENT)
        viewModel.onAdjustmentChange("me", "-20")

        assertEquals("Korekty są zbyt duże: udział osoby Ty byłby ujemny", state.splitError)
    }

    @Test
    fun adjustments_invalidText_namesThePerson() = runTest(dispatcher) {
        startAndLoad()
        fillBasics()
        viewModel.onSplitMethodSelected(SplitMethod.ADJUSTMENT)
        viewModel.onAdjustmentChange("a", "--3")

        assertEquals("Nieprawidłowa korekta dla: Kasia", state.splitError)
    }

    @Test
    fun adjustments_areSentWithSplits() = runTest(dispatcher) {
        startAndLoad()
        fillBasics("100")
        viewModel.onSplitMethodSelected(SplitMethod.ADJUSTMENT)
        viewModel.onAdjustmentChange("b", "10")
        viewModel.submit()
        advanceUntilIdle()

        val request = expenseApi.createRequests.single()
        assertEquals("adjustment", request.splitMethod)
        assertEquals(BigDecimal("10.00"), request.splits.first { it.userId == "b" }.shareAdjustment)
    }

    // ---------- items ----------

    private fun selectItemized() {
        viewModel.onSplitMethodSelected(SplitMethod.ITEMIZED)
    }

    @Test
    fun itemized_startsWithOneItemForEveryone() = runTest(dispatcher) {
        startAndLoad()
        fillBasics("90")
        selectItemized()

        val item = state.items.single()
        assertEquals(setOf("me", "a", "b"), item.userIds)
        assertEquals("Podaj poprawną kwotę pozycji 1", state.splitError)
    }

    @Test
    fun itemized_itemsBuildPerPersonShares() = runTest(dispatcher) {
        startAndLoad()
        fillBasics("110")
        selectItemized()
        val pizza = state.items.single().key
        viewModel.onItemNameChange(pizza, "Pizza")
        viewModel.onItemAmountChange(pizza, "90")
        viewModel.onItemAdded()
        val beer = state.items.last().key
        viewModel.onItemNameChange(beer, "Piwo")
        viewModel.onItemAmountChange(beer, "20")
        viewModel.onItemParticipantToggled(beer, "me")

        assertNull(state.splitError)
        assertEquals(mapOf("me" to 3000L, "a" to 4000L, "b" to 4000L), previewOf())
    }

    @Test
    fun itemized_sumMismatch_showsRemaining() = runTest(dispatcher) {
        startAndLoad()
        fillBasics("100")
        selectItemized()
        viewModel.onItemAmountChange(state.items.single().key, "90")

        assertEquals("Suma pozycji (90,00 zł) różni się od kwoty wydatku (100,00 zł)", state.splitError)
    }

    @Test
    fun itemized_itemWithoutPeople_showsItsName() = runTest(dispatcher) {
        startAndLoad()
        fillBasics("10")
        selectItemized()
        val key = state.items.single().key
        viewModel.onItemNameChange(key, "Piwo")
        viewModel.onItemAmountChange(key, "10")
        listOf("me", "a", "b").forEach { viewModel.onItemParticipantToggled(key, it) }

        assertEquals("Pozycja „Piwo” nie ma przypisanych osób", state.splitError)
    }

    @Test
    fun itemized_removeItem() = runTest(dispatcher) {
        startAndLoad()
        fillBasics("10")
        selectItemized()
        viewModel.onItemAdded()
        viewModel.onItemRemoved(state.items.first().key)

        assertEquals(1, state.items.size)
    }

    @Test
    fun itemized_removingLastItem_showsNoItemsError() = runTest(dispatcher) {
        startAndLoad()
        fillBasics("10")
        selectItemized()
        viewModel.onItemRemoved(state.items.single().key)

        assertTrue(state.items.isEmpty())
        assertEquals("Dodaj co najmniej jedną pozycję", state.splitError)
    }

    @Test
    fun itemized_submitSendsItems() = runTest(dispatcher) {
        startAndLoad()
        fillBasics("90")
        selectItemized()
        val key = state.items.single().key
        viewModel.onItemNameChange(key, " Pizza ")
        viewModel.onItemAmountChange(key, "90")
        viewModel.submit()
        advanceUntilIdle()

        val request = expenseApi.createRequests.single()
        assertEquals("itemized", request.splitMethod)
        assertEquals("Pizza", request.items!!.single().name)
        assertEquals(listOf("me", "a", "b"), request.items!!.single().userIds)
    }

    // ---------- group default rule ----------

    @Test
    fun groupDefault_isAppliedWhenFormOpens() = runTest(dispatcher) {
        expenseApi.splitRuleResult = {
            Response.success(listOf(GroupSplitRuleDto("g1", "percent", mapOf("me" to BigDecimal("50"), "a" to BigDecimal("50")))))
        }
        startAndLoad()
        fillBasics("100")

        assertTrue(state.groupDefaultApplied)
        assertEquals(SplitMethod.PERCENT, state.splitMethod)
        assertEquals(listOf("50", "50"), state.participants.filter { it.isSelected }.map { it.percent })
        assertFalse(state.participants.first { it.userId == "b" }.isSelected)
        assertEquals(mapOf("me" to 5000L, "a" to 5000L), previewOf())
    }

    @Test
    fun groupDefault_flagFollowsTheCurrentSplit() = runTest(dispatcher) {
        expenseApi.splitRuleResult = {
            Response.success(listOf(GroupSplitRuleDto("g1", "percent", mapOf("me" to BigDecimal("50"), "a" to BigDecimal("50")))))
        }
        startAndLoad()
        fillBasics("100")

        viewModel.onSplitMethodSelected(SplitMethod.SHARES)
        assertFalse(state.groupDefaultApplied)
        viewModel.onSplitMethodSelected(SplitMethod.PERCENT)
        assertTrue(state.groupDefaultApplied)

        viewModel.onPercentChange("me", "60")
        assertFalse(state.groupDefaultApplied)
        viewModel.onPercentChange("me", "50,0")
        assertTrue(state.groupDefaultApplied)

        viewModel.onParticipantToggled("b")
        assertFalse(state.groupDefaultApplied)
    }

    @Test
    fun groupDefault_sharesWithDecimals_areFormattedWithComma() = runTest(dispatcher) {
        expenseApi.splitRuleResult = {
            Response.success(listOf(GroupSplitRuleDto("g1", "shares", mapOf("me" to BigDecimal("1.50"), "a" to BigDecimal("1"), "b" to BigDecimal("2")))))
        }
        startAndLoad()

        assertEquals(SplitMethod.SHARES, state.splitMethod)
        assertEquals(listOf("1,5", "1", "2"), state.participants.map { it.weight })
    }

    @Test
    fun groupDefault_forMembersNoLongerInGroup_isIgnored() = runTest(dispatcher) {
        expenseApi.splitRuleResult = { Response.success(listOf(GroupSplitRuleDto("g1", "equal", mapOf("gone" to BigDecimal.ONE)))) }
        startAndLoad()

        assertFalse(state.groupDefaultApplied)
        assertEquals(SplitMethod.EQUAL, state.splitMethod)
        assertTrue(state.participants.all { it.isSelected })
    }

    @Test
    fun groupDefault_loadFailure_isSilent() = runTest(dispatcher) {
        expenseApi.splitRuleResult = { jsonError(404, """{"code":"PGRST205"}""") }
        startAndLoad()

        assertNull(state.errorMessage)
        assertEquals(3, state.participants.size)
    }

    @Test
    fun saveAsGroupDefault_storesRuleAfterSavingExpense() = runTest(dispatcher) {
        startAndLoad()
        fillBasics("100")
        viewModel.onSplitMethodSelected(SplitMethod.SHARES)
        viewModel.onWeightChange("me", "2")
        viewModel.onParticipantToggled("b")
        viewModel.onSaveAsGroupDefaultToggled()

        viewModel.submit()
        advanceUntilIdle()

        assertEquals(GroupSplitRuleDto("g1", "shares", mapOf("me" to BigDecimal("2"), "a" to BigDecimal("1"))), expenseApi.savedSplitRules.single())
        assertTrue(state.isSaved)
    }

    @Test
    fun saveAsGroupDefault_notOfferedForUnsupportedMethods() = runTest(dispatcher) {
        startAndLoad()
        fillBasics("100")
        viewModel.onSplitMethodSelected(SplitMethod.EXACT)
        viewModel.onSaveAsGroupDefaultToggled()

        assertFalse(state.saveAsGroupDefault)
        assertFalse(state.canSaveAsGroupDefault)
    }

    @Test
    fun saveAsGroupDefault_failureKeepsExpenseSavedAndWarns() = runTest(dispatcher) {
        expenseApi.saveSplitRuleResult = { jsonError(403, """{"message":"brak uprawnień"}""") }
        startAndLoad()
        fillBasics("100")
        viewModel.onSaveAsGroupDefaultToggled()

        viewModel.submit()
        advanceUntilIdle()

        assertTrue(state.isSaved)
        assertEquals("Wydatek zapisany, ale nie udało się zapisać domyślnego podziału: brak uprawnień", state.errorMessage)
    }

    @Test
    fun withoutSaveAsGroupDefault_noRuleIsStored() = runTest(dispatcher) {
        startAndLoad()
        fillBasics("100")
        viewModel.submit()
        advanceUntilIdle()

        assertTrue(expenseApi.savedSplitRules.isEmpty())
    }
}
