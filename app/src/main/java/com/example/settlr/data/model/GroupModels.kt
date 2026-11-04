package com.example.settlr.data.model

/**
 * Model representing a group settlement balance or summary.
 */
data class GroupDashboardState(
    val id: String = "1",
    val groupName: String = "Wyjazd w Tatry",
    val emoji: String = "🏔️",
    val currency: String = "PLN",
    val memberCount: Int = 4,
    val isActive: Boolean = true,
    val userBalance: Double = 340.50,
    val totalGroupExpenses: Double = 2480.00,
    val userContributions: Double = 960.00,
    val balances: List<MemberBalanceItem> = emptyList(),
    val expenses: List<GroupExpenseItem> = emptyList()
)

data class MemberBalanceItem(
    val id: String,
    val name: String,
    val initial: String,
    val badgeLetter: String,
    val statusText: String, // e.g. "owes you money" or "All settled"
    val amountText: String, // e.g. "+185.50 PLN"
    val description: String, // e.g. "for fuel, cottage"
    val isSettled: Boolean = false,
    val canRemind: Boolean = true
)

data class GroupExpenseItem(
    val id: String,
    val title: String,
    val paidBy: String,
    val amount: String,
    val date: String,
    val category: String = "Inne"
)
