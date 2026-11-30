package com.example.settlr.data.repository

import com.example.settlr.data.model.DEFAULT_EXPENSE_CATEGORY
import com.example.settlr.data.model.DebtSimplifier
import com.example.settlr.data.model.ExpenseDebtTransfer
import com.example.settlr.data.model.ExpensePayerDetail
import com.example.settlr.data.model.ExpenseReceiptItemDetail
import com.example.settlr.data.model.ExpenseShareDetail
import com.example.settlr.data.model.GroupDashboardState
import com.example.settlr.data.model.GroupDebtSimplification
import com.example.settlr.data.model.GroupExpenseItem
import com.example.settlr.data.model.GroupSettlementItem
import com.example.settlr.data.model.MemberBalanceItem
import com.example.settlr.data.model.ParticipantGroupStats
import com.example.settlr.data.model.SimplifiedTransfer
import com.example.settlr.data.model.SimplifiedTransferItem
import com.example.settlr.data.model.SplitMethod
import com.example.settlr.data.model.activeMemberIds
import com.example.settlr.data.model.decimalToCents
import com.example.settlr.data.model.formatExpenseDate
import com.example.settlr.data.model.formatMoney
import com.example.settlr.data.model.resolveMemberName
import com.example.settlr.data.remote.ExpenseDto
import com.example.settlr.data.remote.SettlementDto
import com.example.settlr.data.remote.extractInitials
import com.example.settlr.data.remote.isCompleted
import com.example.settlr.data.remote.isPending

/**
 * Fills the dashboard totals, expense list and per-member balances of a group from its [expenses]
 * and completed [settlements].
 * Balance = what the current user paid minus the user's own shares, plus repayments the user made
 * minus repayments the user received. Amounts are summed in cents to avoid floating-point drift.
 *
 * @param userNames display names of other users (payers and split participants), keyed by user id.
 */
fun GroupDashboardState.withExpenses(
    expenses: List<ExpenseDto>,
    currentUserId: String?,
    userNames: Map<String, String>,
    todayEpochDay: Long,
    settlements: List<SettlementDto> = emptyList()
): GroupDashboardState {
    val total = expenses.sumOf { decimalToCents(it.amount) }
    val paidByMe = if (currentUserId == null) 0L else expenses.sumOf { it.paidCents()[currentUserId] ?: 0L }
    val splitExpenses = expenses.filter { !it.splits.isNullOrEmpty() }
    val paidByMeInSplitExpenses = if (currentUserId == null) 0L else splitExpenses.sumOf { it.paidCents()[currentUserId] ?: 0L }
    val myShares = splitExpenses.sumOf { expense ->
        expense.splits.orEmpty()
            .filter { currentUserId != null && it.userId == currentUserId }
            .sumOf { decimalToCents(it.shareAmount) }
    }
    val settledByMe = settlements.filter { currentUserId != null && it.fromUserId == currentUserId && it.isCompleted }
        .sumOf { decimalToCents(it.amount) }
    val settledToMe = settlements.filter { currentUserId != null && it.toUserId == currentUserId && it.isCompleted }
        .sumOf { decimalToCents(it.amount) }

    val items = expenses.sortedWith(
        compareByDescending<ExpenseDto> { it.occurredAt.take(10) }.thenByDescending { it.createdAt.orEmpty() }
    ).map { expense ->
        val userPaidCents = if (currentUserId == null) 0L else (expense.paidCents()[currentUserId] ?: 0L)
        val userSplits = expense.splits.orEmpty().filter { currentUserId != null && it.userId == currentUserId }
        val hasUserSplit = userSplits.isNotEmpty()
        val userShareCents = userSplits.sumOf { decimalToCents(it.shareAmount) }

        val hasUserInvolvement = currentUserId != null && (userPaidCents > 0L || hasUserSplit)
        val userNet = when {
            currentUserId == null -> null
            hasUserInvolvement -> userPaidCents - userShareCents
            else -> 0L
        }

        val isPaidByUser = userPaidCents > 0L || (currentUserId != null && expense.paidBy == currentUserId)
        val expenseCurrency = expense.currency ?: currency
        val paidMap = expense.paidCents()
        val rawAmountCents = decimalToCents(expense.amount)
        val payersList = paidMap.entries
            .sortedByDescending { it.value }
            .map { (userId, cents) ->
                val name = resolveExpenseParticipantName(userId, currentUserId, userNames)
                ExpensePayerDetail(
                    userId = userId,
                    name = name,
                    initials = extractInitials(name),
                    amountCents = cents,
                    isCurrentUser = currentUserId != null && userId == currentUserId
                )
            }
        val splitsList = expense.splits.orEmpty()
        val sharesList = splitsList.map { split ->
            val name = resolveExpenseParticipantName(split.userId, currentUserId, userNames)
            ExpenseShareDetail(
                userId = split.userId,
                name = name,
                initials = extractInitials(name),
                amountCents = decimalToCents(split.shareAmount),
                isCurrentUser = currentUserId != null && split.userId == currentUserId,
                sharePercent = split.sharePercent,
                shareWeight = split.shareWeight,
                shareAdjustmentCents = split.shareAdjustment?.let(::decimalToCents)
            )
        }
        val debtsList = computeExpenseDebts(
            expense = expense,
            currentUserId = currentUserId,
            userNames = userNames
        )
        val receiptItemsList = expense.items.orEmpty().map { item ->
            ExpenseReceiptItemDetail(
                name = item.name,
                amountCents = decimalToCents(item.amount),
                participantNames = item.userIds.map { resolveExpenseParticipantName(it, currentUserId, userNames) },
                userIds = item.userIds
            )
        }

        GroupExpenseItem(
            id = expense.id,
            title = expense.title,
            paidBy = payerLabel(expense, currentUserId, userNames),
            paidById = expense.paidBy,
            createdBy = expense.createdBy,
            amountCents = rawAmountCents,
            amount = formatMoney(rawAmountCents, expenseCurrency),
            date = formatExpenseDate(expense.occurredAt, todayEpochDay),
            category = expense.category ?: DEFAULT_EXPENSE_CATEGORY,
            createdAt = expense.occurredAt,
            expenseDate = expense.expenseDate,
            isPaidByUser = isPaidByUser,
            userNetCents = userNet,
            userPaidCents = if (currentUserId != null) userPaidCents else null,
            userShareCents = if (currentUserId != null) userShareCents else null,
            isUserInvolved = if (currentUserId != null) hasUserInvolvement else true,
            currency = expenseCurrency,
            description = expense.description?.trim().orEmpty(),
            splitMethod = SplitMethod.fromApi(expense.splitMethod),
            payers = payersList,
            shares = sharesList,
            debts = debtsList,
            receiptItems = receiptItemsList
        )
    }

    val settlementItems = settlements.map { s ->
        val fromName = resolveMemberName(s.fromUserId, currentUserId, null, userNames)
        val toName = resolveMemberName(s.toUserId, currentUserId, null, userNames)
        val sCurrency = s.currency ?: currency
        GroupSettlementItem(
            id = s.id,
            fromUserId = s.fromUserId,
            toUserId = s.toUserId,
            fromName = fromName,
            toName = toName,
            amount = formatMoney(decimalToCents(s.amount), sCurrency),
            rawAmountCents = decimalToCents(s.amount),
            date = formatExpenseDate(s.settledAt ?: s.createdAt, todayEpochDay),
            createdAt = s.settledAt ?: s.createdAt,
            currency = sCurrency,
            isPaidByMe = currentUserId != null && s.fromUserId == currentUserId,
            isReceivedByMe = currentUserId != null && s.toUserId == currentUserId,
            note = s.note?.trim().orEmpty()
        )
    }

    val resolved = resolveGroupTransfers(
        expenses = expenses,
        completedSettlements = settlements,
        currentUserId = currentUserId,
        userNames = userNames
    )
    val memberNet = effectiveNetBalanceCents(
        expenses = expenses,
        settlements = settlements,
        currentUserId = currentUserId,
        simplifyDebts = resolved.effectiveSimplify,
        precomputedSimplifiedTransfers = resolved.simplifiedTransfers
    )

    return copy(
        totalGroupExpenses = total / 100.0,
        userContributions = paidByMe / 100.0,
        userBalance = (paidByMeInSplitExpenses - myShares + settledByMe - settledToMe) / 100.0,
        balances = memberBalances(memberNet, userNames, currency),
        expenses = items,
        settlements = settlementItems,
        simplificationPausedForFormerMembers = resolved.pausedForFormerMembers,
        simplificationChangesTransfers = resolved.changesTransfers,
        simplifiedTransfers = resolved.transferItems,
        rawTransfersCount = resolved.rawTransfersCount,
        savedVolumeCents = resolved.savedVolumeCents
    )
}

/**
 * Computes net balance and expense activity statistics for [userId] inside a single group.
 */
fun calculateParticipantGroupStats(
    userId: String,
    expenses: List<ExpenseDto>,
    settlements: List<SettlementDto> = emptyList()
): ParticipantGroupStats {
    var totalPaidCents = 0L
    var totalShareCents = 0L
    var expensesPaidCount = 0
    var expensesParticipatedCount = 0

    for (expense in expenses) {
        val paid = expense.paidCents()[userId] ?: 0L
        if (paid > 0L) {
            totalPaidCents += paid
            expensesPaidCount++
        }
        val userSplits = expense.splits.orEmpty().filter { it.userId == userId }
        if (userSplits.isNotEmpty()) {
            expensesParticipatedCount++
            totalShareCents += userSplits.sumOf { decimalToCents(it.shareAmount) }
        }
    }

    val settledByUser = settlements.filter { it.fromUserId == userId && it.isCompleted }
        .sumOf { decimalToCents(it.amount) }
    val settledToUser = settlements.filter { it.toUserId == userId && it.isCompleted }
        .sumOf { decimalToCents(it.amount) }

    return ParticipantGroupStats(
        balanceCents = totalPaidCents - totalShareCents + settledByUser - settledToUser,
        expensesPaidCount = expensesPaidCount,
        expensesParticipatedCount = expensesParticipatedCount,
        totalPaidCents = totalPaidCents,
        totalShareCents = totalShareCents
    )
}

/**
 * Net balance in cents between [currentUserId] and every user they share an expense or settlement with:
 * positive = that user owes the current user, negative = the current user owes them, 0 = settled.
 * Each split share is owed to the expense's payer; a settlement moves the balance towards zero.
 */
fun netBalanceCents(
    expenses: List<ExpenseDto>,
    settlements: List<SettlementDto>,
    currentUserId: String?
): Map<String, Long> {
    if (currentUserId == null) return emptyMap()
    val net = linkedMapOf<String, Long>()
    fun add(userId: String, cents: Long) {
        net[userId] = (net[userId] ?: 0L) + cents
    }

    for (expense in expenses) {
        for ((pair, amountCents) in expensePairwiseDebtsCents(expense)) {
            val (fromUserId, toUserId) = pair
            when {
                toUserId == currentUserId -> add(fromUserId, amountCents)
                fromUserId == currentUserId -> add(toUserId, -amountCents)
            }
        }
    }
    for (settlement in settlements) {
        if (!settlement.isCompleted) continue
        val cents = decimalToCents(settlement.amount)
        when {
            settlement.fromUserId == currentUserId && settlement.toUserId != currentUserId -> add(settlement.toUserId, cents)
            settlement.toUserId == currentUserId && settlement.fromUserId != currentUserId -> add(settlement.fromUserId, -cents)
        }
    }
    return net
}

/**
 * Computes every group member's overall net balance in cents (`paid - shares + settledBy - settledTo`).
 * Positive = the member is owed money by the group; negative = the member owes money to the group.
 */
fun groupNetBalancesCents(
    expenses: List<ExpenseDto>,
    settlements: List<SettlementDto>
): Map<String, Long> {
    val net = linkedMapOf<String, Long>()
    fun add(userId: String, cents: Long) {
        net[userId] = (net[userId] ?: 0L) + cents
    }

    for (expense in expenses) {
        val total = decimalToCents(expense.amount)
        val splits = expense.splits.orEmpty()
        if (total <= 0L || splits.isEmpty()) continue
        for ((payerId, paidCents) in expense.paidCents()) {
            add(payerId, paidCents)
        }
        for (split in splits) {
            add(split.userId, -decimalToCents(split.shareAmount))
        }
    }
    for (settlement in settlements) {
        if (!settlement.isCompleted) continue
        val cents = decimalToCents(settlement.amount)
        if (cents <= 0L || settlement.fromUserId == settlement.toUserId) continue
        add(settlement.fromUserId, cents)
        add(settlement.toUserId, -cents)
    }
    return net
}

/**
 * Computes all direct pairwise debts between every pair of members in a group (without simplification).
 */
fun rawPairwiseTransfers(
    expenses: List<ExpenseDto>,
    settlements: List<SettlementDto>
): List<SimplifiedTransfer> {
    // Key is ordered pair (a, b) with a < b; value > 0 means b owes a, value < 0 means a owes b.
    val edges = linkedMapOf<Pair<String, String>, Long>()
    fun addOwed(debtor: String, creditor: String, cents: Long) {
        if (debtor == creditor || cents == 0L) return
        if (creditor < debtor) {
            val key = creditor to debtor
            edges[key] = (edges[key] ?: 0L) + cents
        } else {
            val key = debtor to creditor
            edges[key] = (edges[key] ?: 0L) - cents
        }
    }

    for (expense in expenses) {
        for ((debtor, payer, owed) in expensePairwiseObligations(expense)) {
            addOwed(debtor = debtor, creditor = payer, cents = owed)
        }
    }
    for (settlement in settlements) {
        if (!settlement.isCompleted) continue
        val cents = decimalToCents(settlement.amount)
        // Repaying creditor reduces debtor's debt to creditor (same as crediting debtor against creditor)
        addOwed(debtor = settlement.toUserId, creditor = settlement.fromUserId, cents = cents)
    }

    return edges.entries
        .mapNotNull { (pair, balance) ->
            when {
                balance > 0L -> SimplifiedTransfer(fromUserId = pair.second, toUserId = pair.first, amountCents = balance)
                balance < 0L -> SimplifiedTransfer(fromUserId = pair.first, toUserId = pair.second, amountCents = -balance)
                else -> null
            }
        }
        .sortedWith(
            compareByDescending<SimplifiedTransfer> { it.amountCents }
                .thenBy { it.fromUserId }
                .thenBy { it.toUserId }
        )
}

/**
 * Resolved transfer plan for a single group, shared by [GroupDashboardState.withExpenses]
 * and [com.example.settlr.ui.viewmodels.SettlementsViewModel].
 */
data class ResolvedGroupTransfers(
    val effectiveSimplify: Boolean,
    val pausedForFormerMembers: Boolean,
    val changesTransfers: Boolean,
    val rawTransfersCount: Int,
    val savedVolumeCents: Long,
    val simplifiedTransfers: List<SimplifiedTransfer>?,
    val transferItems: List<SimplifiedTransferItem>
)

/**
 * Selects between simplified and direct pairwise transfers for this group (falling back to pairwise
 * when a former member has a non-zero balance) and maps them to UI-ready [SimplifiedTransferItem]s.
 */
fun GroupDashboardState.resolveGroupTransfers(
    expenses: List<ExpenseDto>,
    completedSettlements: List<SettlementDto>,
    currentUserId: String?,
    userNames: Map<String, String>
): ResolvedGroupTransfers {
    val groupNet = if (simplifyDebts) groupNetBalancesCents(expenses, completedSettlements) else null
    val effectiveSimplify = canSimplifyGroupDebts(
        expenses = expenses,
        settlements = completedSettlements,
        simplifyDebts = simplifyDebts,
        activeMemberIds = activeMemberIds,
        precomputedGroupNet = groupNet
    )
    val pausedForFormerMembers = simplifyDebts && !effectiveSimplify
    val simplification = if (effectiveSimplify) {
        simplifyGroupDebts(expenses, completedSettlements, precomputedGroupNet = groupNet)
    } else {
        null
    }
    val rawTransfers = simplification?.rawTransfers ?: rawPairwiseTransfers(expenses, completedSettlements)
    val effectiveTransfers = simplification?.transfers ?: rawTransfers
    val transferItems = effectiveTransfers.map { transfer ->
        SimplifiedTransferItem(
            groupId = id,
            groupName = groupName,
            groupEmoji = emoji,
            fromUserId = transfer.fromUserId,
            toUserId = transfer.toUserId,
            fromName = resolveMemberName(transfer.fromUserId, currentUserId, null, userNames),
            toName = resolveMemberName(transfer.toUserId, currentUserId, null, userNames),
            amountCents = transfer.amountCents,
            currency = currency,
            isFromCurrentUser = currentUserId != null && transfer.fromUserId == currentUserId,
            isToCurrentUser = currentUserId != null && transfer.toUserId == currentUserId
        )
    }
    return ResolvedGroupTransfers(
        effectiveSimplify = effectiveSimplify,
        pausedForFormerMembers = pausedForFormerMembers,
        changesTransfers = simplification != null && simplification.transfers != rawTransfers,
        rawTransfersCount = rawTransfers.size,
        savedVolumeCents = simplification?.savedVolumeCents ?: 0L,
        simplifiedTransfers = simplification?.transfers,
        transferItems = transferItems
    )
}

/**
 * Returns true when debt simplification can safely run for a group: [simplifyDebts] is enabled
 * and every participant with a non-zero net balance is still in [activeMemberIds] (when provided).
 * If a former member still has an unsettled balance, falls back to pairwise balances so
 * simplification never redirects a debt between active members onto a former member whom
 * `record_settlement` would reject.
 */
fun canSimplifyGroupDebts(
    expenses: List<ExpenseDto>,
    settlements: List<SettlementDto>,
    simplifyDebts: Boolean,
    activeMemberIds: Set<String> = emptySet(),
    precomputedGroupNet: Map<String, Long>? = null
): Boolean {
    if (!simplifyDebts) return false
    if (activeMemberIds.isEmpty()) return true
    val net = precomputedGroupNet ?: groupNetBalancesCents(expenses, settlements)
    return net.none { (userId, balance) -> balance != 0L && userId !in activeMemberIds }
}

/**
 * Simplifies all debts inside a group into the minimal list of transfers and compares with raw pairwise edges.
 */
fun simplifyGroupDebts(
    expenses: List<ExpenseDto>,
    settlements: List<SettlementDto>,
    precomputedGroupNet: Map<String, Long>? = null
): GroupDebtSimplification {
    val raw = rawPairwiseTransfers(expenses, settlements)
    val simplified = DebtSimplifier.simplify(precomputedGroupNet ?: groupNetBalancesCents(expenses, settlements))
    return GroupDebtSimplification(
        transfers = simplified,
        rawTransfers = raw,
        rawTransfersCount = raw.size,
        rawTotalVolumeCents = raw.sumOf { it.amountCents },
        simplifiedTotalVolumeCents = simplified.sumOf { it.amountCents }
    )
}

/**
 * Per-member balances for [currentUserId] inside a group: uses [DebtSimplifier] when [simplifyDebts]
 * is enabled (and no former member holds a non-zero balance), or direct pairwise [netBalanceCents] otherwise.
 * Keeps zero entries for direct peers who are now settled so group dashboards can show them as settled.
 */
fun effectiveNetBalanceCents(
    expenses: List<ExpenseDto>,
    settlements: List<SettlementDto>,
    currentUserId: String?,
    simplifyDebts: Boolean,
    activeMemberIds: Set<String> = emptySet(),
    precomputedSimplifiedTransfers: List<SimplifiedTransfer>? = null
): Map<String, Long> {
    if (currentUserId == null) return emptyMap()
    val rawForUser = netBalanceCents(expenses, settlements, currentUserId)
    val groupNet = if (simplifyDebts && precomputedSimplifiedTransfers == null) {
        groupNetBalancesCents(expenses, settlements)
    } else {
        null
    }
    val effectiveSimplify = if (precomputedSimplifiedTransfers != null) {
        simplifyDebts
    } else {
        canSimplifyGroupDebts(expenses, settlements, simplifyDebts, activeMemberIds, groupNet)
    }
    if (!effectiveSimplify) return rawForUser

    val simplified = precomputedSimplifiedTransfers
        ?: DebtSimplifier.simplify(groupNet ?: groupNetBalancesCents(expenses, settlements))
    val projected = DebtSimplifier.balancesForUser(simplified, currentUserId)
    val merged = linkedMapOf<String, Long>()
    projected.forEach { (userId, cents) -> merged[userId] = cents }
    rawForUser.keys.forEach { peerId ->
        if (peerId !in merged) {
            merged[peerId] = 0L
        }
    }
    return merged
}

/**
 * Computes how much [currentUserId] can still pay each creditor in a group (creditorId -> cents > 0)
 * after counting [currentUserId]'s own outgoing pending settlements in that group as already applied.
 *
 * Including outgoing pending payments in the group's net balances before running [DebtSimplifier]
 * prevents paying the same debt twice when a new expense or another member's settlement shifts the
 * simplified recipient (e.g. from B to C) while a pending payment to B is still awaiting approval.
 */
fun payableToCreditorsCents(
    expenses: List<ExpenseDto>,
    allSettlements: List<SettlementDto>,
    currentUserId: String?,
    simplifyDebts: Boolean,
    activeMemberIds: Set<String> = emptySet(),
    precomputedOfficialNet: Map<String, Long>? = null
): Map<String, Long> {
    if (currentUserId == null) return emptyMap()
    val completed = allSettlements.filter { it.isCompleted }
    val effectiveSimplify = canSimplifyGroupDebts(expenses, completed, simplifyDebts, activeMemberIds)
    val officialNet = precomputedOfficialNet
        ?: effectiveNetBalanceCents(expenses, completed, currentUserId, effectiveSimplify)
    val officialCreditors = officialNet
        .filterValues { it < 0L }
        .mapValues { (_, cents) -> -cents }
    if (officialCreditors.isEmpty()) return emptyMap()

    val myOutgoingPending = allSettlements.filter {
        it.isPending && it.fromUserId == currentUserId && it.toUserId != currentUserId
    }
    if (myOutgoingPending.isEmpty()) return officialCreditors

    val settledAndMyPending = completed + myOutgoingPending.map { it.copy(status = "settled") }

    if (!effectiveSimplify) {
        return netBalanceCents(expenses, settledAndMyPending, currentUserId)
            .filterValues { it < 0L }
            .mapValues { (_, cents) -> -cents }
    }

    val groupNetAfterPending = groupNetBalancesCents(expenses, settledAndMyPending)
    val remainingMyDebt = -(groupNetAfterPending[currentUserId] ?: 0L)
    if (remainingMyDebt <= 0L) return emptyMap()

    val simplifiedAfterPending = DebtSimplifier.simplify(groupNetAfterPending)
    val directPayable = DebtSimplifier.balancesForUser(simplifiedAfterPending, currentUserId)
        .filterValues { it < 0L }
        .mapValues { (_, cents) -> -cents }

    val result = linkedMapOf<String, Long>()
    for ((creditorId, officialDebt) in officialCreditors) {
        val afterPending = directPayable[creditorId] ?: 0L
        if (afterPending > 0L) {
            result[creditorId] = minOf(officialDebt, afterPending)
        }
    }

    // Rare tie-break fallback: if remainingMyDebt > 0 but simplification shifted part of it onto a
    // creditor not present in officialCreditors, allocate only up to remainingMyDebt across official
    // creditors (minus direct pending payments to each) so the user is never deadlocked and can never overpay.
    var leftover = remainingMyDebt - result.values.sum()
    if (leftover > 0L) {
        val directPendingByCreditor = myOutgoingPending
            .groupBy { it.toUserId }
            .mapValues { (_, list) -> list.sumOf { decimalToCents(it.amount) } }
        for (creditorId in officialCreditors.keys.sorted()) {
            if (leftover <= 0L) break
            val officialDebt = officialCreditors.getValue(creditorId)
            val alreadyDirectPending = directPendingByCreditor[creditorId] ?: 0L
            val alreadyAllocated = result[creditorId] ?: 0L
            val capacity = (officialDebt - alreadyDirectPending - alreadyAllocated).coerceAtLeast(0L)
            val add = minOf(capacity, leftover)
            if (add > 0L) {
                result[creditorId] = alreadyAllocated + add
                leftover -= add
            }
        }
    }

    return result.filterValues { it > 0L }
}

/**
 * Computes net directed obligations `(fromUserId to toUserId) -> cents` (> 0) for a single expense,
 * allocating each split share proportionally across payers via [expensePairwiseObligations] and
 * netting opposite directions per pair.
 * Shared by [netBalanceCents], [rawPairwiseTransfers], and [computeExpenseDebts] so group balances
 * and expense details stay aligned to the exact cent.
 */
internal fun expensePairwiseDebtsCents(expense: ExpenseDto): Map<Pair<String, String>, Long> {
    // Track net cents per canonical unordered pair (a < b): positive means a owes b, negative means b owes a.
    val pairNet = linkedMapOf<Pair<String, String>, Long>()
    for ((debtor, payer, owed) in expensePairwiseObligations(expense)) {
        if (debtor == payer || owed <= 0L) continue
        if (debtor < payer) {
            val key = debtor to payer
            pairNet[key] = (pairNet[key] ?: 0L) + owed
        } else {
            val key = payer to debtor
            pairNet[key] = (pairNet[key] ?: 0L) - owed
        }
    }

    val result = linkedMapOf<Pair<String, String>, Long>()
    for ((pair, net) in pairNet) {
        when {
            net > 0L -> result[pair.first to pair.second] = net
            net < 0L -> result[pair.second to pair.first] = -net
        }
    }
    return result
}

/** Cents paid by each payer: [ExpenseDto.payers] when present, otherwise [ExpenseDto.paidBy] paid everything. */
fun ExpenseDto.paidCents(): Map<String, Long> {
    val listed = payers.orEmpty()
    if (listed.isEmpty()) return mapOf(paidBy to decimalToCents(amount))
    val result = linkedMapOf<String, Long>()
    listed.forEach { result[it.userId] = (result[it.userId] ?: 0L) + decimalToCents(it.amount) }
    return result
}

private data class CellRemainder(val row: Int, val col: Int, val remainder: Long)

/**
 * Distributes [expense]'s split shares across its payers in whole cents so every debtor's shares
 * sum exactly to their split total and every payer's receipts sum exactly to what they paid
 * (whenever `sum(splits) == sum(paid)`), keeping pairwise balances aligned with [groupNetBalancesCents].
 */
private fun expensePairwiseObligations(expense: ExpenseDto): List<Triple<String, String, Long>> {
    val total = decimalToCents(expense.amount)
    val rawSplits = expense.splits.orEmpty()
    if (total <= 0L || rawSplits.isEmpty()) return emptyList()

    val paid = expense.paidCents().filterValues { it > 0L }
    if (paid.isEmpty()) return emptyList()

    val shares = linkedMapOf<String, Long>()
    for (split in rawSplits) {
        val share = decimalToCents(split.shareAmount)
        if (share > 0L) {
            shares[split.userId] = (shares[split.userId] ?: 0L) + share
        }
    }
    if (shares.isEmpty()) return emptyList()

    val debtors = shares.keys.sorted()
    val payers = paid.keys.sorted()

    if (payers.size == 1) {
        val solePayer = payers.single()
        return debtors.map { debtor -> Triple(debtor, solePayer, shares.getValue(debtor)) }
    }

    val paidTotal = paid.values.sum()
    val paidTotalBig = java.math.BigInteger.valueOf(paidTotal)
    val rowCount = debtors.size
    val colCount = payers.size

    val matrix = Array(rowCount) { LongArray(colCount) }
    val rowDeficit = LongArray(rowCount)
    val colDeficit = LongArray(colCount) { c -> paid.getValue(payers[c]) }
    val remainders = ArrayList<CellRemainder>(rowCount * colCount)

    for (r in 0 until rowCount) {
        val share = shares.getValue(debtors[r])
        val shareBig = java.math.BigInteger.valueOf(share)
        var rowSum = 0L
        for (c in 0 until colCount) {
            val prod = shareBig.multiply(java.math.BigInteger.valueOf(paid.getValue(payers[c])))
            val divRem = prod.divideAndRemainder(paidTotalBig)
            val floor = divRem[0].longValueExact()
            val rem = divRem[1].longValueExact()
            matrix[r][c] = floor
            rowSum += floor
            colDeficit[c] -= floor
            if (rem > 0L) {
                remainders += CellRemainder(r, c, rem)
            }
        }
        rowDeficit[r] = share - rowSum
    }

    remainders.sortWith(compareByDescending<CellRemainder> { it.remainder }.thenBy { it.row }.thenBy { it.col })
    for (cell in remainders) {
        if (rowDeficit[cell.row] > 0L && colDeficit[cell.col] > 0L) {
            matrix[cell.row][cell.col] += 1L
            rowDeficit[cell.row] -= 1L
            colDeficit[cell.col] -= 1L
        }
    }
    // Fallback if any row still has leftover cents (e.g. exact-multiple tie or unbalanced expense)
    for (r in 0 until rowCount) {
        while (rowDeficit[r] > 0L) {
            val preferredCol = (0 until colCount).firstOrNull { colDeficit[it] > 0L }
            if (preferredCol != null) {
                matrix[r][preferredCol] += 1L
                rowDeficit[r] -= 1L
                colDeficit[preferredCol] -= 1L
            } else {
                for (c in 0 until colCount) {
                    if (rowDeficit[r] <= 0L) break
                    matrix[r][c] += 1L
                    rowDeficit[r] -= 1L
                }
            }
        }
    }

    val result = ArrayList<Triple<String, String, Long>>(rowCount * colCount)
    for (r in 0 until rowCount) {
        for (c in 0 until colCount) {
            val owed = matrix[r][c]
            if (owed > 0L) {
                result += Triple(debtors[r], payers[c], owed)
            }
        }
    }
    return result
}

private fun resolveExpenseParticipantName(
    userId: String,
    currentUserId: String?,
    userNames: Map<String, String>
): String = when {
    currentUserId != null && userId == currentUserId -> "Ty"
    else -> userNames[userId]?.takeIf { it.isNotBlank() } ?: "Użytkownik"
}

/** Maps pairwise obligations of a single expense to display transfers, largest first. */
fun computeExpenseDebts(
    expense: ExpenseDto,
    currentUserId: String?,
    userNames: Map<String, String>
): List<ExpenseDebtTransfer> =
    expensePairwiseDebtsCents(expense).entries
        .sortedByDescending { it.value }
        .map { (pair, amountCents) ->
            val (fromUserId, toUserId) = pair
            val fromName = resolveExpenseParticipantName(fromUserId, currentUserId, userNames)
            val toName = resolveExpenseParticipantName(toUserId, currentUserId, userNames)
            ExpenseDebtTransfer(
                fromUserId = fromUserId,
                fromName = fromName,
                fromInitials = extractInitials(fromName),
                toUserId = toUserId,
                toName = toName,
                toInitials = extractInitials(toName),
                amountCents = amountCents,
                isFromCurrentUser = currentUserId != null && fromUserId == currentUserId,
                isToCurrentUser = currentUserId != null && toUserId == currentUserId
            )
        }

/** "Ty", "Kasia", "Ty i Kasia" or "Tomek +2" – payers ordered by how much they paid. */
private fun payerLabel(expense: ExpenseDto, currentUserId: String?, userNames: Map<String, String>): String {
    val names = expense.paidCents().entries.sortedByDescending { it.value }.map { (userId, _) ->
        resolveExpenseParticipantName(userId, currentUserId, userNames)
    }
    return when (names.size) {
        1 -> names.single()
        2 -> "${names[0]} i ${names[1]}"
        else -> "${names[0]} +${names.size - 1}"
    }
}

/**
 * Maps [netCents] (see [netBalanceCents]) to dashboard rows: open balances first (largest first), settled last.
 */
fun memberBalances(
    netCents: Map<String, Long>,
    userNames: Map<String, String>,
    currency: String
): List<MemberBalanceItem> =
    netCents.entries
        .sortedWith(compareBy<Map.Entry<String, Long>>({ it.value == 0L }, { -Math.abs(it.value) }))
        .map { (userId, cents) ->
            val name = userNames[userId]?.takeIf { it.isNotBlank() } ?: "Użytkownik"
            MemberBalanceItem(
                id = userId,
                name = name,
                initial = extractInitials(name),
                badgeLetter = name.trim().first().uppercase(),
                statusText = when {
                    cents > 0 -> "jest Ci winien"
                    cents < 0 -> "jesteś winien"
                    else -> "Rozliczone"
                },
                amountText = (if (cents > 0) "+" else "") + formatMoney(cents, currency),
                description = "",
                isSettled = cents == 0L,
                canRemind = cents > 0
            )
        }

/**
 * When the expense happened, for display and ordering: the add timestamp (with its time) when it was
 * added on the day it happened, otherwise only the chosen day ("yyyy-MM-dd", shown without a time).
 */
internal val ExpenseDto.occurredAt: String
    get() {
        val added = createdAt.orEmpty()
        val day = expenseDate?.takeIf { it.isNotBlank() } ?: return added
        return if (added.startsWith(day)) added else day
    }
