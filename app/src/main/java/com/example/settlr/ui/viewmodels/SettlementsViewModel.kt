package com.example.settlr.ui.viewmodels

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.settlr.data.model.GroupDashboardState
import com.example.settlr.data.model.GroupDebtBreakdown
import com.example.settlr.data.model.SettlementPersonItem
import com.example.settlr.data.model.SettlementsDashboardState
import com.example.settlr.data.remote.SessionManager
import com.example.settlr.data.remote.extractInitials
import com.example.settlr.data.repository.ExpenseRepository
import com.example.settlr.data.repository.GroupRepository
import com.example.settlr.data.repository.netBalanceCents
import com.example.settlr.data.repository.paidCents
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Single group settlement entry for multi-group debt settlements. */
data class GroupSettlementItem(
    val groupId: String,
    val amount: Double
)

/**
 * ViewModel managing the Settlements tab.
 * Aggregates group expenses, settlements and balances directly from Supabase.
 */
class SettlementsViewModel(
    private val expenseRepository: ExpenseRepository = ExpenseRepository(),
    private val groupRepository: GroupRepository = GroupRepository()
) : ViewModel() {

    private val _uiState = MutableStateFlow(SettlementsDashboardState())
    val uiState: StateFlow<SettlementsDashboardState> = _uiState.asStateFlow()

    private val remindedUserIds = mutableSetOf<String>()

    /**
     * Loads all groups, expenses, and settlements for the current user and calculates cross-group balances.
     */
    fun loadSettlements(silent: Boolean = false) {
        viewModelScope.launch {
            if (!silent) {
                _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            } else {
                _uiState.update { it.copy(isRefreshing = true, errorMessage = null) }
            }

            val currentUserId = SessionManager.currentUserId
            if (currentUserId == null) {
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        isRefreshing = false,
                        errorMessage = "Brak aktywnej sesji użytkownika"
                    )
                }
                return@launch
            }

            val groupsResult = groupRepository.getGroups()
            groupsResult.fold(
                onSuccess = { groups ->
                    if (groups.isEmpty()) {
                        _uiState.update {
                            it.copy(
                                isLoading = false,
                                isRefreshing = false,
                                totalBalanceCents = 0L,
                                totalToReceiveCents = 0L,
                                totalToPayCents = 0L,
                                debtorsCount = 0,
                                creditorsCount = 0,
                                mustPayList = emptyList(),
                                waitingForReturnList = emptyList(),
                                allGroups = emptyList()
                            )
                        }
                        return@fold
                    }

                    val groupIds = groups.map { it.id }
                    val expenses = expenseRepository.getExpenses(groupIds).getOrDefault(emptyList())
                    val settlements = expenseRepository.getAllSettlements(groupIds).getOrDefault(emptyList())

                    // Collect all other users involved in expenses or settlements
                    val otherUserIds = (
                        expenses.flatMap { exp -> exp.paidCents().keys + exp.splits.orEmpty().map { it.userId } } +
                            settlements.flatMap { listOf(it.fromUserId, it.toUserId) }
                        ).filter { it != currentUserId }.distinct()

                    val profilesMap = groupRepository.getUsersByIdsMap(otherUserIds)

                    // Map expenses and settlements by group ID
                    val expensesByGroup = expenses.groupBy { it.groupId }
                    val settlementsByGroup = settlements.groupBy { it.groupId }

                    // Per user, collect group breakdowns:
                    val breakdownsByUser = mutableMapOf<String, MutableList<GroupDebtBreakdown>>()

                    groups.forEach { group ->
                        val groupExpenses = expensesByGroup[group.id].orEmpty()
                        val groupSettled = settlementsByGroup[group.id].orEmpty()
                            .filter { it.settledAt != null || it.status == "settled" }

                        val netMap = netBalanceCents(groupExpenses, groupSettled, currentUserId)
                        netMap.forEach { (otherId, cents) ->
                            if (cents != 0L) {
                                val list = breakdownsByUser.getOrPut(otherId) { mutableListOf() }
                                list.add(
                                    GroupDebtBreakdown(
                                        groupId = group.id,
                                        groupName = group.groupName,
                                        emoji = group.emoji,
                                        currency = group.currency,
                                        amountCents = cents
                                    )
                                )
                            }
                        }
                    }

                    // Check for pending settlements directed to current user
                    val pendingByFromUser = settlements
                        .filter { it.status == "pending" && it.toUserId == currentUserId }
                        .associateBy { it.fromUserId }

                    val allCandidateUserIds = (breakdownsByUser.keys + pendingByFromUser.keys).distinct()

                    val mustPay = mutableListOf<SettlementPersonItem>()
                    val waitingForReturn = mutableListOf<SettlementPersonItem>()

                    allCandidateUserIds.forEach { userId ->
                        val breakdowns = breakdownsByUser[userId].orEmpty()
                        val totalCents = breakdowns.sumOf { it.amountCents }
                        val pending = pendingByFromUser[userId]

                        val profile = profilesMap[userId]
                        val name = profile?.bestName ?: "Użytkownik"
                        val initials = extractInitials(name)
                        val avatarUrl = profile?.avatarUrl
                        val preferredCurrency = breakdowns.firstOrNull()?.currency ?: "PLN"

                        val item = SettlementPersonItem(
                            userId = userId,
                            name = name,
                            initials = initials,
                            avatarUrl = avatarUrl,
                            totalBalanceCents = totalCents,
                            currency = preferredCurrency,
                            groupBreakdowns = breakdowns,
                            pendingSettlement = pending,
                            isReminded = remindedUserIds.contains(userId)
                        )

                        if (totalCents < 0L) {
                            mustPay.add(item)
                        } else if (totalCents > 0L || pending != null) {
                            waitingForReturn.add(item)
                        }
                    }

                    // Sort mustPay: largest debt first (most negative)
                    mustPay.sortBy { it.totalBalanceCents }
                    // Sort waitingForReturn: pending confirmations first, then largest credit first
                    waitingForReturn.sortWith(
                        compareByDescending<SettlementPersonItem> { it.pendingSettlement != null }
                            .thenByDescending { it.totalBalanceCents }
                    )

                    val totalToPay = mustPay.sumOf { Math.abs(it.totalBalanceCents) }
                    val totalToReceive = waitingForReturn.sumOf { if (it.totalBalanceCents > 0L) it.totalBalanceCents else 0L }
                    val totalBalance = totalToReceive - totalToPay

                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            isRefreshing = false,
                            totalBalanceCents = totalBalance,
                            totalToReceiveCents = totalToReceive,
                            totalToPayCents = totalToPay,
                            debtorsCount = waitingForReturn.size,
                            creditorsCount = mustPay.size,
                            mustPayList = mustPay,
                            waitingForReturnList = waitingForReturn,
                            allGroups = groups
                        )
                    }
                },
                onFailure = { error ->
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            isRefreshing = false,
                            errorMessage = "Błąd pobierania danych rozliczeń: ${error.localizedMessage ?: "nieznany błąd"}"
                        )
                    }
                }
            )
        }
    }

    /**
     * Records multiple settlements across different groups (splits debt across groups).
     */
    fun recordSettlements(
        items: List<GroupSettlementItem>,
        toUserId: String,
        currency: String = "PLN",
        note: String? = null,
        onSuccess: () -> Unit,
        onError: (String) -> Unit
    ) {
        val currentUserId = SessionManager.currentUserId
        if (currentUserId == null) {
            onError("Brak aktywnej sesji użytkownika")
            return
        }

        val validItems = items.filter { it.amount > 0.009 }
        if (validItems.isEmpty()) {
            onError("Kwota spłaty musi być większa od zera")
            return
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isSubmittingSettlement = true) }
            var firstError: String? = null

            for (item in validItems) {
                val result = expenseRepository.recordSettlement(
                    groupId = item.groupId,
                    fromUserId = currentUserId,
                    toUserId = toUserId,
                    amount = item.amount,
                    currency = currency,
                    note = note,
                    isSettled = true
                )
                if (result.isFailure) {
                    firstError = result.exceptionOrNull()?.localizedMessage ?: "Błąd zapisu rozliczenia"
                    break
                }
            }

            _uiState.update { it.copy(isSubmittingSettlement = false) }
            loadSettlements(silent = true)
            if (firstError != null) {
                onError(firstError)
            } else {
                onSuccess()
            }
        }
    }

    /**
     * Approves a pending cash/transfer settlement.
     */
    fun approveSettlement(
        settlementId: String,
        onSuccess: () -> Unit,
        onError: (String) -> Unit
    ) {
        viewModelScope.launch {
            val result = expenseRepository.approveSettlement(settlementId)
            result.fold(
                onSuccess = {
                    loadSettlements(silent = true)
                    onSuccess()
                },
                onFailure = { error ->
                    onError(error.localizedMessage ?: "Błąd zatwierdzenia rozliczenia")
                }
            )
        }
    }

    /**
     * Rejects/cancels a pending settlement.
     */
    fun rejectSettlement(
        settlementId: String,
        onSuccess: () -> Unit,
        onError: (String) -> Unit
    ) {
        viewModelScope.launch {
            val result = expenseRepository.rejectSettlement(settlementId)
            result.fold(
                onSuccess = {
                    loadSettlements(silent = true)
                    onSuccess()
                },
                onFailure = { error ->
                    onError(error.localizedMessage ?: "Błąd odrzucenia rozliczenia")
                }
            )
        }
    }

    /**
     * Marks a person as reminded.
     */
    fun remindPerson(userId: String) {
        remindedUserIds.add(userId)
        _uiState.update { state ->
            state.copy(
                waitingForReturnList = state.waitingForReturnList.map {
                    if (it.userId == userId) it.copy(isReminded = true) else it
                }
            )
        }
    }

    /**
     * Marks all waiting debtors as reminded.
     */
    fun remindAll() {
        _uiState.value.waitingForReturnList.forEach {
            remindedUserIds.add(it.userId)
        }
        _uiState.update { state ->
            state.copy(
                waitingForReturnList = state.waitingForReturnList.map {
                    it.copy(isReminded = true)
                }
            )
        }
    }
}
