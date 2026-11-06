package com.example.settlr.data.repository

import com.example.settlr.data.model.DEFAULT_EXPENSE_CATEGORY
import com.example.settlr.data.model.GroupDashboardState
import com.example.settlr.data.model.GroupExpenseItem
import com.example.settlr.data.model.decimalToCents
import com.example.settlr.data.model.formatExpenseDate
import com.example.settlr.data.model.formatMoney
import com.example.settlr.data.remote.ExpenseDto

/**
 * Fills the dashboard totals and expense list of a group from its [expenses].
 * Balance = what the current user paid minus the user's own shares (settlements are not included yet).
 * Amounts are summed in cents to avoid floating-point drift.
 *
 * @param userNames display names of payers other than the current user, keyed by user id.
 */
fun GroupDashboardState.withExpenses(
    expenses: List<ExpenseDto>,
    currentUserId: String?,
    userNames: Map<String, String>,
    todayEpochDay: Long
): GroupDashboardState {
    val total = expenses.sumOf { decimalToCents(it.amount) }
    val paidByMe = expenses.filter { currentUserId != null && it.paidBy == currentUserId }
        .sumOf { decimalToCents(it.amount) }
    val myShares = expenses.sumOf { expense ->
        expense.splits.orEmpty()
            .filter { currentUserId != null && it.userId == currentUserId }
            .sumOf { decimalToCents(it.shareAmount) }
    }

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
        userBalance = (paidByMe - myShares) / 100.0,
        expenses = items
    )
}
