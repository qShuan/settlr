package com.example.settlr.data.model

/**
 * Model representing a group settlement balance or summary.
 */
data class GroupDashboardState(
    val id: String = "1",
    val groupName: String = "Wyjazd w Tatry",
    val description: String = "",
    val emoji: String = "🏔️",
    val currency: String = "PLN",
    val memberCount: Int = 4,
    val isActive: Boolean = true,
    val userBalance: Double = 340.50,
    val totalGroupExpenses: Double = 2480.00,
    val userContributions: Double = 960.00,
    val balances: List<MemberBalanceItem> = emptyList(),
    val expenses: List<GroupExpenseItem> = emptyList(),
    /** Completed settlements; pending ones only set [hasPendingSettlements]. */
    val settlements: List<GroupSettlementItem> = emptyList(),
    val hasPendingSettlements: Boolean = false,
    val memberUserIds: List<String> = emptyList(),
    val createdBy: String? = null,
    val rawInviteCode: String? = null,
    val currentUserRole: String = "member",
    val members: List<GroupMemberItem> = emptyList(),
    val simplifyDebts: Boolean = false,
    /** True when [simplifyDebts] is enabled but temporarily fell back to pairwise because a former member has an open balance. */
    val simplificationPausedForFormerMembers: Boolean = false,
    /** True when active simplification produces different transfers than direct pairwise balances (even if count is equal). */
    val simplificationChangesTransfers: Boolean = false,
    val simplifiedTransfers: List<SimplifiedTransferItem> = emptyList(),
    val rawTransfersCount: Int = 0,
    val savedVolumeCents: Long = 0L
)

/** Active members who can legally participate in `record_settlement` (matches `public.is_user_in_group`). */
val GroupDashboardState.activeMemberIds: Set<String>
    get() = (memberUserIds + members.map { it.userId } + listOfNotNull(createdBy))
        .filter { it.isNotBlank() }
        .toSet()

val GroupDashboardState.isSimplificationActive: Boolean
    get() = simplifyDebts && !simplificationPausedForFormerMembers

val GroupDashboardState.savedTransfersCount: Int
    get() = if (isSimplificationActive) (rawTransfersCount - simplifiedTransfers.size).coerceAtLeast(0) else 0

val GroupDashboardState.isCurrentUserOwner: Boolean
    get() = currentUserRole.equals("owner", ignoreCase = true)

/**
 * Balances add amounts without converting currencies, so the group's currency is fixed once money
 * was recorded in it (enforced by supabase/group_currency_guard.sql).
 */
val GroupDashboardState.isCurrencyLocked: Boolean
    get() = expenses.isNotEmpty() || settlements.isNotEmpty() || hasPendingSettlements

/**
 * Whether [currentUserId] may edit or delete [expense]: an owner of this group, or its author unless
 * they were switched to viewer since (matches public.can_manage_expense).
 */
fun GroupDashboardState.canManageExpense(expense: GroupExpenseItem, currentUserId: String?): Boolean =
    currentUserId != null &&
        (isCurrentUserOwner || (expense.createdBy == currentUserId && !isCurrentUserViewer))

val GroupDashboardState.isCurrentUserViewer: Boolean
    get() = currentUserRole.equals("viewer", ignoreCase = true)

val GroupDashboardState.canAddExpenses: Boolean
    get() = !isCurrentUserViewer

val GroupDashboardState.canAddParticipants: Boolean
    get() = !isCurrentUserViewer

val GroupDashboardState.canManageGroup: Boolean
    get() = isCurrentUserOwner

/**
 * Model representing a member of a group with display info, role, and join metadata.
 */
data class GroupMemberItem(
    val userId: String,
    val name: String,
    val detail: String,
    val initials: String,
    val role: String = "member",
    val isCurrentUser: Boolean = false,
    val canRemove: Boolean = false,
    val canEditRole: Boolean = false,
    val joinedAt: String? = null
)

/**
 * Aggregated balance and expense activity statistics for a single participant within a group.
 */
data class ParticipantGroupStats(
    val balanceCents: Long = 0L,
    val expensesPaidCount: Int = 0,
    val expensesParticipatedCount: Int = 0,
    val totalPaidCents: Long = 0L,
    val totalShareCents: Long = 0L
)

/**
 * Formats an ISO-8601 timestamp (e.g. `2026-11-12T10:00:00Z`) to `dd.MM.yyyy` for display.
 */
fun formatMemberJoinedDate(isoTimestamp: String?): String {
    val datePart = isoTimestamp?.trim()?.takeIf { it.length >= 10 }?.substring(0, 10)
        ?: return "Brak danych"
    val parts = datePart.split("-")
    if (parts.size != 3 || parts[0].length != 4 || parts[1].length != 2 || parts[2].length != 2) {
        return "Brak danych"
    }
    return "${parts[2]}.${parts[1]}.${parts[0]}"
}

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

data class ExpensePayerDetail(
    val userId: String,
    val name: String,
    val initials: String,
    val amountCents: Long,
    val isCurrentUser: Boolean = false
)

data class ExpenseShareDetail(
    val userId: String,
    val name: String,
    val initials: String,
    val amountCents: Long,
    val isCurrentUser: Boolean = false,
    val sharePercent: java.math.BigDecimal? = null,
    val shareWeight: java.math.BigDecimal? = null,
    val shareAdjustmentCents: Long? = null
)

data class ExpenseDebtTransfer(
    val fromUserId: String,
    val fromName: String,
    val fromInitials: String,
    val toUserId: String,
    val toName: String,
    val toInitials: String,
    val amountCents: Long,
    val isFromCurrentUser: Boolean = false,
    val isToCurrentUser: Boolean = false
)

data class ExpenseReceiptItemDetail(
    val name: String,
    val amountCents: Long,
    val participantNames: List<String>,
    val userIds: List<String> = emptyList()
)

data class GroupExpenseItem(
    val id: String,
    val title: String,
    val paidBy: String,
    val amount: String,
    val date: String,
    val category: String = "Inne",
    /** When the expense happened: the add timestamp, or just the chosen day when it was back-dated. */
    val createdAt: String? = null,
    val isPaidByUser: Boolean = false,
    val userNetCents: Long? = null,
    val userPaidCents: Long? = null,
    val userShareCents: Long? = null,
    val isUserInvolved: Boolean = true,
    val currency: String? = null,
    val description: String = "",
    val splitMethod: SplitMethod? = null,
    val payers: List<ExpensePayerDetail> = emptyList(),
    val shares: List<ExpenseShareDetail> = emptyList(),
    val debts: List<ExpenseDebtTransfer> = emptyList(),
    val receiptItems: List<ExpenseReceiptItemDetail> = emptyList(),
    /** User id of the (main) payer; [paidBy] is its display label. */
    val paidById: String? = null,
    /** Who added the expense; they (and group owners) may edit or delete it. */
    val createdBy: String? = null,
    val amountCents: Long = 0L,
    /** Calendar day the expense happened ("yyyy-MM-dd"), set in the form; null for old rows. */
    val expenseDate: String? = null
)

/**
 * Model representing a completed settlement between group members.
 */
data class GroupSettlementItem(
    val id: String,
    val fromUserId: String,
    val toUserId: String,
    val fromName: String,
    val toName: String,
    val amount: String,
    val rawAmountCents: Long,
    val date: String,
    val createdAt: String? = null,
    val currency: String = "PLN",
    val isPaidByMe: Boolean = false,
    val isReceivedByMe: Boolean = false,
    val note: String = ""
)

/**
 * Resolves a unified display name for a group member across all screens.
 */
fun resolveMemberName(
    userId: String,
    currentUserId: String?,
    knownName: String? = null,
    displayNames: Map<String, String> = emptyMap()
): String {
    if (currentUserId != null && userId == currentUserId) return "Ty"
    val fromMap = displayNames[userId]?.trim()
    if (!fromMap.isNullOrEmpty()) return fromMap
    val trimmedKnown = knownName?.trim()
    if (!trimmedKnown.isNullOrEmpty()) return trimmedKnown
    val fallbackId = userId.trim().take(6)
    return if (fallbackId.isNotEmpty()) "Użytkownik $fallbackId" else "Użytkownik"
}

/**
 * Supported currency in the application.
 * Currently limited strictly to 3 currencies: PLN, USD, EUR.
 */
data class CurrencyOption(
    val code: String,
    val symbol: String
)

val SUPPORTED_CURRENCIES: List<CurrencyOption> = listOf(
    CurrencyOption("PLN", "zł"),
    CurrencyOption("USD", "$"),
    CurrencyOption("EUR", "€")
)

val CURRENCY_CODES: List<String> = SUPPORTED_CURRENCIES.map { it.code }

/**
 * Formats a currency code (PLN, USD, EUR) to its display symbol.
 */
fun formatCurrencySymbol(currency: String): String {
    return when (currency.trim().uppercase()) {
        "PLN" -> "zł"
        "USD" -> "$"
        "EUR" -> "€"
        else -> currency.trim()
    }
}

/**
 * Global list of available emojis for groups in the application.
 */
val GROUP_EMOJI_OPTIONS: List<String> = listOf(
    "🏔️", "🏠", "🍕", "✈️", "🛒", "🍻",
    "🚗", "🎉", "🎬", "💼", "⚽", "☕"
)

/**
 * Dedicated random group invitation code copied, shared, and encoded in QR codes
 * for joining this group directly in-app. Empty when revoked or not yet issued.
 */
val GroupDashboardState.inviteCode: String
    get() = rawInviteCode?.trim()?.uppercase().orEmpty()

/**
 * Invite URL for joining this group, or empty when no active invite code is issued.
 */
val GroupDashboardState.inviteUrl: String
    get() = if (inviteCode.isBlank()) "" else "settlr.app/join/$inviteCode"

/**
 * Full invite URL with https protocol for joining this group, or empty when no active invite code is issued.
 */
val GroupDashboardState.fullInviteUrl: String
    get() = if (inviteUrl.isBlank()) "" else "https://$inviteUrl"

/** Whether the user is owed money, owes money, or is settled (compared in whole cents). */
enum class BalanceState { POSITIVE, NEGATIVE, SETTLED }

fun balanceState(balance: Double): BalanceState {
    val cents = Math.round(balance * 100)
    return when {
        cents > 0 -> BalanceState.POSITIVE
        cents < 0 -> BalanceState.NEGATIVE
        else -> BalanceState.SETTLED
    }
}

/** "+20,00", "-5,00" or "0,00" (never "+0,00" or "-0,00"). */
fun formatSignedBalance(balance: Double): String = formatSignedCents(Math.round(balance * 100))

/** Like [formatSignedBalance] but exact: takes the amount in cents, e.g. -500 -> "-5,00". */
fun formatSignedCents(cents: Long): String {
    val abs = Math.abs(cents)
    val text = "${abs / 100},${(abs % 100).toString().padStart(2, '0')}"
    return when {
        cents > 0 -> "+$text"
        cents < 0 -> "-$text"
        else -> text
    }
}

/** Formats a monetary amount with space thousands grouping and comma decimal separator (e.g. "2 480,00"). */
fun formatAmount(amount: Double): String {
    return String.format(java.util.Locale.US, "%,.2f", amount)
        .replace(',', ' ')
        .replace('.', ',')
}
