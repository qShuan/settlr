package com.example.settlr.ui.viewmodels

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.settlr.data.model.GroupDashboardState
import com.example.settlr.data.model.GroupDebtBreakdown
import com.example.settlr.data.model.RecipientPaymentDetails
import com.example.settlr.data.model.SettlementPersonItem
import com.example.settlr.data.model.SettlementsDashboardState
import com.example.settlr.data.model.centsToDecimal
import com.example.settlr.data.remote.SessionManager
import com.example.settlr.data.remote.extractInitials
import com.example.settlr.data.repository.ExpenseRepository
import com.example.settlr.data.repository.GroupRepository
import com.example.settlr.data.repository.ProfileRepository
import com.example.settlr.data.repository.netBalanceCents
import com.example.settlr.data.repository.paidCents
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Single group settlement entry for multi-group debt settlements; [amountCents] is in the group's currency. */
data class GroupSettlementItem(
    val groupId: String,
    val amountCents: Long
)

/**
 * ViewModel managing the Settlements tab.
 * Aggregates group expenses, settlements and balances directly from Supabase.
 */
class SettlementsViewModel(
    private val expenseRepository: ExpenseRepository = ExpenseRepository(),
    private val groupRepository: GroupRepository = GroupRepository(),
    private val profileRepository: ProfileRepository = ProfileRepository()
) : ViewModel() {

    private val _uiState = MutableStateFlow(SettlementsDashboardState())
    val uiState: StateFlow<SettlementsDashboardState> = _uiState.asStateFlow()

    private val remindedUserIds = mutableSetOf<String>()
    private var _userSelectedCurrency: String? = null

    /**
     * Allows user to explicitly select which currency to view and settle.
     */
    fun selectCurrency(currency: String) {
        val normalized = currency.trim().uppercase()
        if (_userSelectedCurrency != normalized) {
            _userSelectedCurrency = normalized
            loadSettlements(silent = true)
        }
    }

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
                                allGroups = emptyList(),
                                selectedCurrency = "PLN",
                                availableCurrencies = listOf("PLN")
                            )
                        }
                        return@fold
                    }

                    // Available currencies across all groups
                    val allCurrencies = groups.map { it.currency.trim().uppercase() }.filter { it.isNotBlank() }.distinct()
                    val availableCurrencies = if (allCurrencies.isEmpty()) listOf("PLN") else allCurrencies
                    val selected = _userSelectedCurrency
                    val effectiveCurrency = when {
                        selected != null && availableCurrencies.contains(selected) -> selected
                        availableCurrencies.contains("PLN") -> "PLN"
                        else -> availableCurrencies.first()
                    }

                    val groupIds = groups.map { it.id }
                    // A failed fetch must not look like "everyone is settled": report it instead
                    val expensesResult = expenseRepository.getExpenses(groupIds)
                    val settlementsResult = expenseRepository.getAllSettlements(groupIds)
                    val fetchError = expensesResult.exceptionOrNull() ?: settlementsResult.exceptionOrNull()
                    if (fetchError != null) {
                        _uiState.update {
                            it.copy(
                                isLoading = false,
                                isRefreshing = false,
                                errorMessage = "Błąd pobierania danych rozliczeń: ${fetchError.localizedMessage ?: "nieznany błąd"}"
                            )
                        }
                        return@fold
                    }
                    val expenses = expensesResult.getOrThrow()
                    val settlements = settlementsResult.getOrThrow()

                    // Collect all other users involved in expenses or settlements
                    val otherUserIds = (
                        expenses.flatMap { exp -> exp.paidCents().keys + exp.splits.orEmpty().map { it.userId } } +
                            settlements.flatMap { listOf(it.fromUserId, it.toUserId) }
                        ).filter { it != currentUserId }.distinct()

                    val profilesMap = groupRepository.getUsersByIdsMap(otherUserIds)

                    // Map expenses and settlements by group ID
                    val expensesByGroup = expenses.groupBy { it.groupId }
                    val settlementsByGroup = settlements.groupBy { it.groupId }

                    // Per user, collect group breakdowns strictly for groups in effectiveCurrency
                    val activeGroups = groups.filter { it.currency.trim().equals(effectiveCurrency, ignoreCase = true) }
                    val activeGroupIds = activeGroups.map { it.id }.toSet()
                    val breakdownsByUser = mutableMapOf<String, MutableList<GroupDebtBreakdown>>()

                    activeGroups.forEach { group ->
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

                    // Check for pending settlements directed to current user for active groups
                    val pendingSettlementsByFromUser = settlements
                        .filter { it.status == "pending" && it.toUserId == currentUserId && activeGroupIds.contains(it.groupId) }
                        .groupBy { it.fromUserId }

                    val allCandidateUserIds = (breakdownsByUser.keys + pendingSettlementsByFromUser.keys).distinct()

                    val mustPay = mutableListOf<SettlementPersonItem>()
                    val waitingForReturn = mutableListOf<SettlementPersonItem>()

                    allCandidateUserIds.forEach { userId ->
                        val breakdowns = breakdownsByUser[userId].orEmpty()
                        val totalCents = breakdowns.sumOf { it.amountCents }
                        val userPendingList = pendingSettlementsByFromUser[userId].orEmpty()
                        val pending = userPendingList.firstOrNull()

                        val profile = profilesMap[userId]
                        val name = profile?.bestName ?: "Użytkownik"
                        val initials = extractInitials(name)
                        val avatarUrl = profile?.avatarUrl

                        val item = SettlementPersonItem(
                            userId = userId,
                            name = name,
                            initials = initials,
                            avatarUrl = avatarUrl,
                            totalBalanceCents = totalCents,
                            currency = effectiveCurrency,
                            groupBreakdowns = breakdowns,
                            pendingSettlement = pending,
                            pendingSettlements = userPendingList,
                            isReminded = remindedUserIds.contains(userId)
                        )

                        if (totalCents < 0L) {
                            mustPay.add(item)
                        } else if (totalCents > 0L || userPendingList.isNotEmpty()) {
                            waitingForReturn.add(item)
                        }
                    }

                    // Sort mustPay: largest debt first (most negative)
                    mustPay.sortBy { it.totalBalanceCents }
                    // Sort waitingForReturn: pending confirmations first, then largest credit first
                    waitingForReturn.sortWith(
                        compareByDescending<SettlementPersonItem> { it.pendingSettlements.isNotEmpty() }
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
                            allGroups = groups,
                            selectedCurrency = effectiveCurrency,
                            availableCurrencies = availableCurrencies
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
     * Records pending settlements across different groups (splits debt across groups) in one
     * all-or-nothing call, so a failure never leaves part of the payment saved.
     * Each one waits for [toUserId] to approve it; the debtor cannot mark a debt as paid alone.
     * The currency of every settlement is taken from its group on the server.
     */
    fun recordSettlements(
        items: List<GroupSettlementItem>,
        toUserId: String,
        note: String? = null,
        onSuccess: () -> Unit,
        onError: (String) -> Unit
    ) {
        if (SessionManager.currentUserId == null) {
            onError("Brak aktywnej sesji użytkownika")
            return
        }

        val validItems = items.filter { it.amountCents > 0L }
        if (validItems.isEmpty()) {
            onError("Kwota spłaty musi być większa od zera")
            return
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isSubmittingSettlement = true) }
            val amountsByGroupId = validItems
                .groupBy { it.groupId }
                .mapValues { (_, groupItems) -> centsToDecimal(groupItems.sumOf { it.amountCents }) }

            val result = expenseRepository.recordSettlements(
                toUserId = toUserId,
                amountsByGroupId = amountsByGroupId,
                note = note
            )

            _uiState.update { it.copy(isSubmittingSettlement = false) }
            loadSettlements(silent = true)
            result.fold(
                onSuccess = { onSuccess() },
                onFailure = { error -> onError(error.localizedMessage ?: "Błąd zapisu rozliczenia") }
            )
        }
    }

    /**
     * Loads the BLIK phone number and IBAN of [userId] (the person being paid) from Supabase.
     */
    fun loadRecipientPaymentDetails(userId: String) {
        _uiState.update { it.copy(recipientPaymentDetails = RecipientPaymentDetails(userId = userId)) }
        viewModelScope.launch {
            val result = profileRepository.fetchPaymentDetails(userId)
            _uiState.update { state ->
                // The sheet may have been closed or opened for someone else in the meantime
                if (state.recipientPaymentDetails?.userId != userId) return@update state
                val details = result.fold(
                    onSuccess = { dto ->
                        RecipientPaymentDetails(
                            userId = userId,
                            isLoading = false,
                            phoneNumber = dto?.phoneNumber.orEmpty().trim(),
                            iban = dto?.iban.orEmpty().trim()
                        )
                    },
                    onFailure = {
                        RecipientPaymentDetails(
                            userId = userId,
                            isLoading = false,
                            errorMessage = "Nie udało się pobrać danych do spłaty"
                        )
                    }
                )
                state.copy(recipientPaymentDetails = details)
            }
        }
    }

    /** Forgets the recipient's payment details when the settle-up sheet closes. */
    fun clearRecipientPaymentDetails() {
        _uiState.update { it.copy(recipientPaymentDetails = null) }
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
