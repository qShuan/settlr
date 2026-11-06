package com.example.settlr.data.repository

import com.example.settlr.data.model.DEFAULT_EXPENSE_CATEGORY
import com.example.settlr.data.model.GroupDashboardState
import com.example.settlr.data.model.GroupExpenseItem
import com.example.settlr.data.model.MemberBalanceItem
import com.example.settlr.data.model.decimalToCents
import com.example.settlr.data.model.formatExpenseDate
import com.example.settlr.data.model.formatMoney
import com.example.settlr.data.remote.ExpenseDto
import com.example.settlr.data.remote.SettlementDto
import com.example.settlr.data.remote.extractInitials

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
    val paidByMe = expenses.filter { currentUserId != null && it.paidBy == currentUserId }
        .sumOf { decimalToCents(it.amount) }
    val myShares = expenses.sumOf { expense ->
        expense.splits.orEmpty()
            .filter { currentUserId != null && it.userId == currentUserId }
            .sumOf { decimalToCents(it.shareAmount) }
    }
    val settledByMe = settlements.filter { currentUserId != null && it.fromUserId == currentUserId }
        .sumOf { decimalToCents(it.amount) }
    val settledToMe = settlements.filter { currentUserId != null && it.toUserId == currentUserId }
        .sumOf { decimalToCents(it.amount) }

    val items = expenses.sortedByDescending { it.createdAt.orEmpty() }.map { expense ->
        GroupExpenseItem(
            id = expense.id,
            title = expense.title,
            paidBy = when (expense.paidBy) {
                currentUserId -> "Ty"
                else -> userNames[expense.paidBy] ?: "Użytkownik"
            },
            amount = formatMoney(decimalToCents(expense.amount), expense.currency ?: currency),
            date = formatExpenseDate(expense.createdAt, todayEpochDay),
            category = expense.category ?: DEFAULT_EXPENSE_CATEGORY
        )
    }

    return copy(
        totalGroupExpenses = total / 100.0,
        userContributions = paidByMe / 100.0,
        userBalance = (paidByMe - myShares + settledByMe - settledToMe) / 100.0,
        balances = memberBalances(netBalanceCents(expenses, settlements, currentUserId), userNames, currency),
        expenses = items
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
        for (split in expense.splits.orEmpty()) {
            val cents = decimalToCents(split.shareAmount)
            when {
                expense.paidBy == currentUserId && split.userId != currentUserId -> add(split.userId, cents)
                split.userId == currentUserId && expense.paidBy != currentUserId -> add(expense.paidBy, -cents)
            }
        }
    }
    for (settlement in settlements) {
        val cents = decimalToCents(settlement.amount)
        when {
            settlement.fromUserId == currentUserId && settlement.toUserId != currentUserId -> add(settlement.toUserId, cents)
            settlement.toUserId == currentUserId && settlement.fromUserId != currentUserId -> add(settlement.fromUserId, -cents)
        }
    }
    return net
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
