package com.example.settlr.ui.viewmodels

import com.example.settlr.data.model.ExpensePayerDetail
import com.example.settlr.data.model.ExpenseReceiptItemDetail
import com.example.settlr.data.model.ExpenseShareDetail
import com.example.settlr.data.model.GroupDashboardState
import com.example.settlr.data.model.GroupExpenseItem
import com.example.settlr.data.model.SplitMethod
import com.example.settlr.data.model.canManageExpense
import com.example.settlr.data.model.currentEpochDay
import com.example.settlr.data.model.epochDayOf
import com.example.settlr.data.model.isoDateOfEpochDay
import com.example.settlr.data.model.isCurrencyLocked
import com.example.settlr.data.remote.SessionManager
import com.example.settlr.data.remote.UserSearchResultDto
import com.example.settlr.data.repository.ExpenseRepository
import com.example.settlr.data.repository.GroupRepository
import com.example.settlr.fakes.FakeExpenseApiService
import com.example.settlr.fakes.FakeGroupApiService
import com.example.settlr.fakes.groupDto
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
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

@OptIn(ExperimentalCoroutinesApi::class)
class AddExpenseEditModeTest {

    private val dispatcher = StandardTestDispatcher()
    private lateinit var expenseApi: FakeExpenseApiService
    private lateinit var viewModel: AddExpenseViewModel

    private val group = GroupDashboardState(id = "g1", groupName = "Tatry", currency = "PLN")

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        SessionManager.setSession("token", "me")
        val groupApi = FakeGroupApiService().apply {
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

    private val percentExpense = GroupExpenseItem(
        id = "e1",
        title = "Nocleg",
        paidBy = "Kasia",
        amount = "300,00 zł",
        date = "",
        category = "Nocleg",
        description = "2 noce",
        splitMethod = SplitMethod.PERCENT,
        payers = listOf(
            ExpensePayerDetail("a", "Kasia", "KA", 20000),
            ExpensePayerDetail("me", "Ty", "TY", 10000)
        ),
        shares = listOf(
            ExpenseShareDetail("me", "Ty", "TY", 15000, sharePercent = BigDecimal("50")),
            ExpenseShareDetail("a", "Kasia", "KA", 15000, sharePercent = BigDecimal("50"))
        ),
        paidById = "a",
        createdBy = "me",
        amountCents = 30000
    )

    @Test
    fun startEdit_prefillsAmountPayersAndSplitFromExpense() = runTest(dispatcher) {
        viewModel.startEdit(group, percentExpense)
        dispatcher.scheduler.advanceUntilIdle()

        assertEquals("e1", state.editingExpenseId)
        assertEquals("Nocleg", state.title)
        assertEquals("300,00", state.amountText)
        assertEquals("2 noce", state.description)
        assertEquals("Nocleg", state.category)
        assertEquals(SplitMethod.PERCENT, state.splitMethod)
        assertTrue(state.isMultiPayer)
        assertEquals(mapOf("me" to 15000L, "a" to 15000L), state.preview.associate { it.userId to it.amountCents })
        assertFalse(state.participants.single { it.userId == "b" }.isSelected)
        assertEquals(mapOf("a" to 20000L, "me" to 10000L), state.payerPreview.associate { it.userId to it.amountCents })
        assertTrue(state.canSubmit)
    }

    @Test
    fun submitInEditMode_updatesExistingExpenseInsteadOfCreating() = runTest(dispatcher) {
        viewModel.startEdit(group, percentExpense)
        dispatcher.scheduler.advanceUntilIdle()
        viewModel.onTitleChange("Nocleg w Zakopanem")

        viewModel.submit()
        dispatcher.scheduler.advanceUntilIdle()

        assertTrue(state.isSaved)
        assertTrue(expenseApi.createRequests.isEmpty())
        val request = expenseApi.updateRequests.single()
        assertEquals("e1", request.expenseId)
        assertEquals("Nocleg w Zakopanem", request.title)
        assertEquals("a", request.paidBy)
    }

    @Test
    fun startEdit_itemizedExpense_restoresReceiptItems() = runTest(dispatcher) {
        val itemized = percentExpense.copy(
            splitMethod = SplitMethod.ITEMIZED,
            payers = listOf(ExpensePayerDetail("me", "Ty", "TY", 3000)),
            paidById = "me",
            amountCents = 3000,
            shares = listOf(ExpenseShareDetail("me", "Ty", "TY", 2000), ExpenseShareDetail("b", "Tomek", "TO", 1000)),
            receiptItems = listOf(
                ExpenseReceiptItemDetail("Pizza", 2000, listOf("Ty"), userIds = listOf("me")),
                ExpenseReceiptItemDetail("Piwo", 1000, listOf("Tomek"), userIds = listOf("b"))
            )
        )

        viewModel.startEdit(group, itemized)
        dispatcher.scheduler.advanceUntilIdle()

        assertFalse(state.isMultiPayer)
        assertEquals("me", state.payerId)
        assertEquals(listOf("Pizza" to "20,00", "Piwo" to "10,00"), state.items.map { it.name to it.amountText })
        assertEquals(mapOf("me" to 2000L, "b" to 1000L), state.preview.associate { it.userId to it.amountCents })
    }

    @Test
    fun canManageExpense_authorOrOwnerOnly() {
        val mine = percentExpense
        val theirs = percentExpense.copy(createdBy = "a")
        assertTrue(group.canManageExpense(mine, "me"))
        assertFalse(group.canManageExpense(theirs, "me"))
        assertTrue(group.copy(currentUserRole = "owner").canManageExpense(theirs, "me"))
        assertFalse(group.canManageExpense(mine, null))
    }

    @Test
    fun currencyLocked_onceGroupHasExpenses() {
        assertFalse(group.isCurrencyLocked)
        assertTrue(group.copy(expenses = listOf(percentExpense)).isCurrencyLocked)
    }

    @Test
    fun startEdit_keepsStoredDate_andSendsItOnlyWhenChanged() = runTest(dispatcher) {
        val backDated = percentExpense.copy(expenseDate = "2026-11-02", createdAt = "2026-11-02")
        viewModel.startEdit(group, backDated)
        dispatcher.scheduler.advanceUntilIdle()
        assertEquals(epochDayOf(2026, 11, 2), state.expenseEpochDay)

        viewModel.submit()
        dispatcher.scheduler.advanceUntilIdle()
        assertNull(expenseApi.updateRequests.last().expenseDate)

        viewModel.startEdit(group, backDated)
        dispatcher.scheduler.advanceUntilIdle()
        viewModel.onExpenseDateChange(epochDayOf(2026, 10, 30))
        viewModel.submit()
        dispatcher.scheduler.advanceUntilIdle()
        assertEquals("2026-10-30", expenseApi.updateRequests.last().expenseDate)
    }

    @Test
    fun newExpense_sendsDateOnlyWhenNotToday_andIgnoresFutureDays() = runTest(dispatcher) {
        val today = currentEpochDay()
        viewModel.start(group)
        dispatcher.scheduler.advanceUntilIdle()
        viewModel.onTitleChange("Bilety")
        viewModel.onAmountChange("40")

        viewModel.onExpenseDateChange(today + 1)
        assertEquals(today, state.expenseEpochDay)

        viewModel.submit()
        dispatcher.scheduler.advanceUntilIdle()
        assertNull(expenseApi.createRequests.last().expenseDate)

        viewModel.start(group)
        dispatcher.scheduler.advanceUntilIdle()
        viewModel.onTitleChange("Bilety")
        viewModel.onAmountChange("40")
        viewModel.onExpenseDateChange(today - 3)
        viewModel.submit()
        dispatcher.scheduler.advanceUntilIdle()
        assertEquals(isoDateOfEpochDay(today - 3), expenseApi.createRequests.last().expenseDate)
    }
}
