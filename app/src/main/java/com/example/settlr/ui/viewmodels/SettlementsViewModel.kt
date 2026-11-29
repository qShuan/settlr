package com.example.settlr.ui.viewmodels

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.settlr.data.model.GroupDashboardState
import com.example.settlr.data.model.GroupDebtBreakdown
import com.example.settlr.data.model.GroupSimplifiedPlan
import com.example.settlr.data.model.RecipientPaymentDetails
import com.example.settlr.data.model.SettlementPersonItem
import com.example.settlr.data.model.SettlementsDashboardState
import com.example.settlr.data.model.SimplifiedTransferItem
import com.example.settlr.data.model.activeMemberIds
import com.example.settlr.data.model.centsToDecimal
import com.example.settlr.data.model.payableGroups
import com.example.settlr.data.model.resolveMemberName
import com.example.settlr.data.remote.SessionManager
import com.example.settlr.data.remote.extractInitials
import com.example.settlr.data.remote.isCompleted
import com.example.settlr.data.remote.isPending
import com.example.settlr.data.repository.ExpenseRepository
import com.example.settlr.data.repository.GroupRepository
import com.example.settlr.data.repository.ProfileRepository
import com.example.settlr.data.repository.canSimplifyGroupDebts
import com.example.settlr.data.repository.effectiveNetBalanceCents
import com.example.settlr.data.repository.groupNetBalancesCents
import com.example.settlr.data.repository.paidCents
import com.example.settlr.data.repository.payableToCreditorsCents
import com.example.settlr.data.repository.rawPairwiseTransfers
import com.example.settlr.data.repository.simplifyGroupDebts
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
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

/** Result of resolving whom the current user can pay right now inside a single group. */
sealed interface GroupSettleUpLookup {
    data object NoDebts : GroupSettleUpLookup
    data object AllPendingApproval : GroupSettleUpLookup
    data class Ready(val creditors: List<SettlementPersonItem>) : GroupSettleUpLookup
    data class Error(val message: String) : GroupSettleUpLookup
}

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

    /** The running load; a newer load cancels it so stale results never overwrite fresh ones. */
    private var loadJob: Job? = null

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
     * Cancels a load that is still running. [onLoaded] receives true when fresh data was shown and
     * false when loading failed; it is not called for a load cancelled by a newer one.
     */
    fun loadSettlements(
        silent: Boolean = false,
        showRefreshing: Boolean = silent,
        onLoaded: ((Boolean) -> Unit)? = null
    ) {
        if (silent && !showRefreshing && loadJob?.isActive == true) {
            return
        }
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            if (!silent) {
                _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            } else if (showRefreshing) {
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
                onLoaded?.invoke(false)
                return@launch
            }

            val groupsResult = groupRepository.getGroups()
            // Repositories turn every exception into Result.failure, including the cancellation by a
            // newer load: stop here instead of reporting it as an error or overwriting newer data.
            ensureActive()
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
                                availableCurrencies = listOf("PLN"),
                                outgoingPendingSettlements = emptyList(),
                                payableCentsByGroupAndCreditor = emptyMap(),
                                simplifiedPlans = emptyList(),
                                totalRawTransfersCount = 0,
                                totalSimplifiedTransfersCount = 0
                            )
                        }
                        onLoaded?.invoke(true)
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
                    ensureActive()
                    val fetchError = expensesResult.exceptionOrNull() ?: settlementsResult.exceptionOrNull()
                    if (fetchError != null) {
                        val suppressError = silent && !showRefreshing
                        _uiState.update {
                            it.copy(
                                isLoading = false,
                                isRefreshing = false,
                                errorMessage = if (suppressError) {
                                    it.errorMessage
                                } else {
                                    "Błąd pobierania danych rozliczeń: ${fetchError.localizedMessage ?: "nieznany błąd"}"
                                }
                            )
                        }
                        onLoaded?.invoke(false)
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
                    ensureActive()

                    // Map expenses and settlements by group ID
                    val expensesByGroup = expenses.groupBy { it.groupId }
                    val settlementsByGroup = settlements.groupBy { it.groupId }

                    // Per user, collect group breakdowns strictly for groups in effectiveCurrency
                    val activeGroups = groups.filter { it.currency.trim().equals(effectiveCurrency, ignoreCase = true) }
                    val activeGroupIds = activeGroups.map { it.id }.toSet()
                    val breakdownsByUser = mutableMapOf<String, MutableList<GroupDebtBreakdown>>()
                    val payableCentsByGroupAndCreditor = mutableMapOf<Pair<String, String>, Long>()
                    val displayNamesById = profilesMap.mapValues { it.value.bestName }
                    val simplifiedPlans = mutableListOf<GroupSimplifiedPlan>()
                    var totalRawTransfersCount = 0
                    var totalSimplifiedTransfersCount = 0

                    activeGroups.forEach { group ->
                        val groupExpenses = expensesByGroup[group.id].orEmpty()
                        val groupAllSettlements = settlementsByGroup[group.id].orEmpty()
                        val groupSettled = groupAllSettlements
                            .filter { it.isCompleted }

                        val groupNet = if (group.simplifyDebts) {
                            groupNetBalancesCents(groupExpenses, groupSettled)
                        } else {
                            null
                        }
                        val activeMembers = group.activeMemberIds
                        val effectiveSimplify = canSimplifyGroupDebts(
                            expenses = groupExpenses,
                            settlements = groupSettled,
                            simplifyDebts = group.simplifyDebts,
                            activeMemberIds = activeMembers,
                            precomputedGroupNet = groupNet
                        )
                        val pausedForFormerMembers = group.simplifyDebts && !effectiveSimplify
                        val simplification = if (effectiveSimplify) {
                            simplifyGroupDebts(groupExpenses, groupSettled, precomputedGroupNet = groupNet)
                        } else {
                            null
                        }
                        val rawTransfers = simplification?.rawTransfers ?: rawPairwiseTransfers(groupExpenses, groupSettled)
                        val effectiveTransfers = simplification?.transfers ?: rawTransfers

                        if (effectiveTransfers.isNotEmpty()) {
                            totalRawTransfersCount += rawTransfers.size
                            totalSimplifiedTransfersCount += effectiveTransfers.size
                            val memberNamesById = group.members.associate { it.userId to it.name }
                            val mergedNames = memberNamesById + displayNamesById
                            val transferItems = effectiveTransfers.map { transfer ->
                                SimplifiedTransferItem(
                                    groupId = group.id,
                                    groupName = group.groupName,
                                    groupEmoji = group.emoji,
                                    fromUserId = transfer.fromUserId,
                                    toUserId = transfer.toUserId,
                                    fromName = resolveMemberName(transfer.fromUserId, currentUserId, null, mergedNames),
                                    toName = resolveMemberName(transfer.toUserId, currentUserId, null, mergedNames),
                                    amountCents = transfer.amountCents,
                                    currency = group.currency,
                                    isFromCurrentUser = transfer.fromUserId == currentUserId,
                                    isToCurrentUser = transfer.toUserId == currentUserId
                                )
                            }
                            simplifiedPlans += GroupSimplifiedPlan(
                                groupId = group.id,
                                groupName = group.groupName,
                                groupEmoji = group.emoji,
                                currency = group.currency,
                                simplifyDebtsEnabled = group.simplifyDebts,
                                simplificationPausedForFormerMembers = pausedForFormerMembers,
                                rawTransfersCount = rawTransfers.size,
                                transfers = transferItems,
                                savedVolumeCents = simplification?.savedVolumeCents ?: 0L
                            )
                        }

                        val netMap = effectiveNetBalanceCents(
                            expenses = groupExpenses,
                            settlements = groupSettled,
                            currentUserId = currentUserId,
                            simplifyDebts = effectiveSimplify,
                            precomputedSimplifiedTransfers = simplification?.transfers
                        )
                        val payableMap = payableToCreditorsCents(
                            expenses = groupExpenses,
                            allSettlements = groupAllSettlements,
                            currentUserId = currentUserId,
                            simplifyDebts = effectiveSimplify,
                            precomputedOfficialNet = netMap
                        )
                        payableMap.forEach { (creditorId, payableCents) ->
                            payableCentsByGroupAndCreditor[group.id to creditorId] = payableCents
                        }
                        netMap.forEach { (otherId, cents) ->
                            if (cents != 0L) {
                                val list = breakdownsByUser.getOrPut(otherId) { mutableListOf() }
                                list.add(
                                    GroupDebtBreakdown(
                                        groupId = group.id,
                                        groupName = group.groupName,
                                        emoji = group.emoji,
                                        currency = group.currency,
                                        amountCents = cents,
                                        payableCents = if (cents < 0L) (payableMap[otherId] ?: 0L) else null
                                    )
                                )
                            }
                        }
                    }

                    // Pending settlements in active groups: sent to the current user (to approve)
                    // and sent by the current user (already paid, waiting for the other person)
                    val activePending = settlements.filter { it.isPending && activeGroupIds.contains(it.groupId) }
                    val pendingSettlementsByFromUser = activePending
                        .filter { it.toUserId == currentUserId }
                        .groupBy { it.fromUserId }
                    val outgoingPendingList = activePending
                        .filter { it.fromUserId == currentUserId }
                    val outgoingPendingByToUser = outgoingPendingList
                        .groupBy { it.toUserId }

                    val allCandidateUserIds = (
                        breakdownsByUser.keys +
                            pendingSettlementsByFromUser.keys +
                            outgoingPendingByToUser.keys
                        ).distinct()

                    val mustPay = mutableListOf<SettlementPersonItem>()
                    val waitingForReturn = mutableListOf<SettlementPersonItem>()

                    allCandidateUserIds.forEach { userId ->
                        val breakdowns = breakdownsByUser[userId].orEmpty()
                        val totalCents = breakdowns.sumOf { it.amountCents }
                        val userPendingList = pendingSettlementsByFromUser[userId].orEmpty()
                        val userOutgoingPendingList = outgoingPendingByToUser[userId].orEmpty()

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
                            pendingSettlements = userPendingList,
                            outgoingPendingSettlements = userOutgoingPendingList,
                            isReminded = remindedUserIds.contains(userId)
                        )

                        if (totalCents < 0L) {
                            mustPay.add(item)
                        } else if (totalCents > 0L || userPendingList.isNotEmpty()) {
                            waitingForReturn.add(item)
                        } else if (userOutgoingPendingList.isNotEmpty()) {
                            mustPay.add(item)
                        }
                    }

                    // Sort mustPay: payments to approve first, then largest debt first (most negative), then pending outgoing
                    mustPay.sortWith(
                        compareByDescending<SettlementPersonItem> { it.pendingSettlements.isNotEmpty() }
                            .thenBy { it.totalBalanceCents }
                            .thenByDescending { it.outgoingPendingSettlements.isNotEmpty() }
                    )
                    // Sort waitingForReturn: pending confirmations first, then largest credit first
                    waitingForReturn.sortWith(
                        compareByDescending<SettlementPersonItem> { it.pendingSettlements.isNotEmpty() }
                            .thenByDescending { it.totalBalanceCents }
                    )

                    val totalToPay = mustPay.sumOf { if (it.totalBalanceCents < 0L) Math.abs(it.totalBalanceCents) else 0L }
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
                            availableCurrencies = availableCurrencies,
                            outgoingPendingSettlements = outgoingPendingList,
                            payableCentsByGroupAndCreditor = payableCentsByGroupAndCreditor,
                            simplifiedPlans = simplifiedPlans,
                            totalRawTransfersCount = totalRawTransfersCount,
                            totalSimplifiedTransfersCount = totalSimplifiedTransfersCount
                        )
                    }
                    onLoaded?.invoke(true)
                },
                onFailure = { error ->
                    val suppressError = silent && !showRefreshing
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            isRefreshing = false,
                            errorMessage = if (suppressError) {
                                it.errorMessage
                            } else {
                                "Błąd pobierania danych rozliczeń: ${error.localizedMessage ?: "nieznany błąd"}"
                            }
                        )
                    }
                    onLoaded?.invoke(false)
                }
            )
        }
    }

    /**
     * Resolves people the current user owes money to inside [group], subtracting any outgoing
     * pending settlements already awaiting approval in that group.
     */
    fun resolvePayableCreditorsForGroup(
        group: GroupDashboardState,
        onResult: (GroupSettleUpLookup) -> Unit
    ) {
        val currentUserId = SessionManager.currentUserId
        if (currentUserId == null) {
            onResult(GroupSettleUpLookup.Error("Brak aktywnej sesji użytkownika"))
            return
        }

        viewModelScope.launch {
            val groupIds = listOf(group.id)
            val expensesResult = expenseRepository.getExpenses(groupIds)
            val settlementsResult = expenseRepository.getAllSettlements(groupIds)
            val fetchError = expensesResult.exceptionOrNull() ?: settlementsResult.exceptionOrNull()
            if (fetchError != null) {
                onResult(
                    GroupSettleUpLookup.Error(
                        fetchError.localizedMessage ?: "Nie udało się pobrać zaległości grupy"
                    )
                )
                return@launch
            }

            val expenses = expensesResult.getOrThrow()
            val allSettlements = settlementsResult.getOrThrow()
            val completed = allSettlements.filter { it.isCompleted }
            val effectiveSimplify = canSimplifyGroupDebts(
                expenses = expenses,
                settlements = completed,
                simplifyDebts = group.simplifyDebts,
                activeMemberIds = group.activeMemberIds
            )
            val netMap = effectiveNetBalanceCents(expenses, completed, currentUserId, effectiveSimplify)
            val creditorIds = netMap.filterValues { it < 0L }.keys.toList()
            if (creditorIds.isEmpty()) {
                onResult(GroupSettleUpLookup.NoDebts)
                return@launch
            }

            val payableMap = payableToCreditorsCents(
                expenses = expenses,
                allSettlements = allSettlements,
                currentUserId = currentUserId,
                simplifyDebts = effectiveSimplify,
                precomputedOfficialNet = netMap
            )
            val profilesMap = groupRepository.getUsersByIdsMap(creditorIds)
            val memberNamesById = group.members.associate { it.userId to it.name }
            val pendingOutgoing = allSettlements.filter { it.isPending && it.fromUserId == currentUserId }

            val items = creditorIds.map { userId ->
                val cents = netMap.getValue(userId)
                val profile = profilesMap[userId]
                val name = profile?.bestName
                    ?: memberNamesById[userId]?.takeIf { it.isNotBlank() }
                    ?: "Użytkownik"
                SettlementPersonItem(
                    userId = userId,
                    name = name,
                    initials = extractInitials(name),
                    avatarUrl = profile?.avatarUrl,
                    totalBalanceCents = cents,
                    currency = group.currency,
                    groupBreakdowns = listOf(
                        GroupDebtBreakdown(
                            groupId = group.id,
                            groupName = group.groupName,
                            emoji = group.emoji,
                            currency = group.currency,
                            amountCents = cents,
                            payableCents = payableMap[userId] ?: 0L
                        )
                    ),
                    outgoingPendingSettlements = pendingOutgoing.filter { it.toUserId == userId }
                )
            }

            val payable = items.filter { it.payableGroups().isNotEmpty() }
                .sortedBy { it.totalBalanceCents }
            if (payable.isEmpty()) {
                onResult(GroupSettleUpLookup.AllPendingApproval)
            } else {
                onResult(GroupSettleUpLookup.Ready(payable))
            }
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
        if (!startProcessing(settlementId)) return
        viewModelScope.launch {
            val result = expenseRepository.approveSettlement(settlementId)
            finishProcessing(settlementId)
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
        if (!startProcessing(settlementId)) return
        viewModelScope.launch {
            val result = expenseRepository.rejectSettlement(settlementId)
            finishProcessing(settlementId)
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

    /** Marks [settlementId] as being processed; false when an approve/reject for it is already running. */
    private fun startProcessing(settlementId: String): Boolean {
        if (_uiState.value.processingSettlementIds.contains(settlementId)) return false
        _uiState.update { it.copy(processingSettlementIds = it.processingSettlementIds + settlementId) }
        return true
    }

    private fun finishProcessing(settlementId: String) {
        _uiState.update { it.copy(processingSettlementIds = it.processingSettlementIds - settlementId) }
    }

    /**
     * Builds a single-group [SettlementPersonItem] for a transfer where the current user is the payer,
     * preserving any outgoing pending settlements in that group so the user cannot double-pay.
     */
    fun buildSettlePersonForTransfer(transfer: SimplifiedTransferItem): SettlementPersonItem? {
        if (!transfer.isFromCurrentUser || transfer.amountCents <= 0L) return null
        val state = _uiState.value
        val payableCents = state.payableCentsByGroupAndCreditor[transfer.groupId to transfer.toUserId] ?: 0L
        if (payableCents <= 0L) return null
        val existing = state.mustPayList.find { it.userId == transfer.toUserId }
            ?: state.waitingForReturnList.find { it.userId == transfer.toUserId }
        val outgoingInGroup = state.outgoingPendingSettlements
            .filter { it.groupId == transfer.groupId && it.toUserId == transfer.toUserId }
        val person = SettlementPersonItem(
            userId = transfer.toUserId,
            name = existing?.name ?: transfer.toName,
            initials = existing?.initials ?: extractInitials(transfer.toName),
            avatarUrl = existing?.avatarUrl,
            totalBalanceCents = -transfer.amountCents,
            currency = transfer.currency,
            groupBreakdowns = listOf(
                GroupDebtBreakdown(
                    groupId = transfer.groupId,
                    groupName = transfer.groupName,
                    emoji = transfer.groupEmoji,
                    currency = transfer.currency,
                    amountCents = -transfer.amountCents,
                    payableCents = payableCents
                )
            ),
            outgoingPendingSettlements = outgoingInGroup
        )
        return person.takeIf { it.payableGroups().isNotEmpty() }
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

}
