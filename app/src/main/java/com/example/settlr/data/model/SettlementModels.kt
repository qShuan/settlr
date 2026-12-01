package com.example.settlr.data.model

import com.example.settlr.data.remote.SettlementDto

/**
 * Breakdown of debt or credit with a specific person in a specific group.
 */
data class GroupDebtBreakdown(
    val groupId: String,
    val groupName: String,
    val emoji: String = "👥",
    val currency: String = "PLN",
    /** Negative if current user owes them, positive if they owe current user (completed settlements only). */
    val amountCents: Long = 0L,
    /**
     * Remaining payable debt in cents (>= 0) after applying all of the current user's outgoing
     * pending settlements in this group (including payments to another member before debt
     * simplification shifted recipients). Null falls back to subtracting [SettlementPersonItem.outgoingPendingSettlements] by group.
     */
    val payableCents: Long? = null
)

/**
 * A person that the current user owes money to or waits for return from .
 */
data class SettlementPersonItem(
    val userId: String,
    val name: String,
    val initials: String,
    val avatarUrl: String? = null,
    /** Overall net balance in cents across all shared groups for this currency. Negative = you owe them, positive = they owe you. */
    val totalBalanceCents: Long,
    val currency: String = "PLN",
    val groupBreakdowns: List<GroupDebtBreakdown> = emptyList(),
    /** Every payment from this person waiting for the current user's approval (possibly from several groups). */
    val pendingSettlements: List<SettlementDto> = emptyList(),
    /** Payments the current user already sent to this person that still wait for their approval. */
    val outgoingPendingSettlements: List<SettlementDto> = emptyList(),
    val isReminded: Boolean = false
)

/** Cents the current user already sent to this person that still wait for their approval. */
val SettlementPersonItem.outgoingPendingCents: Long
    get() = outgoingPendingSettlements.sumOf { decimalToCents(it.amount) }

/**
 * Groups in which the current user still has to pay this person, with the debt reduced by payments
 * already waiting for approval in that group (amountCents stays negative). Groups that are fully
 * covered by pending payments are left out, so the same debt cannot be paid twice.
 */
fun SettlementPersonItem.payableGroups(): List<GroupDebtBreakdown> {
    val pendingByGroup = outgoingPendingSettlements
        .groupBy { it.groupId }
        .mapValues { (_, settlements) -> settlements.sumOf { decimalToCents(it.amount) } }
    return groupBreakdowns
        .filter { it.amountCents < 0L }
        .mapNotNull { group ->
            val remainingCents = group.payableCents
                ?: (-group.amountCents - (pendingByGroup[group.groupId] ?: 0L))
            if (remainingCents > 0L) {
                group.copy(amountCents = -remainingCents, payableCents = remainingCents)
            } else {
                null
            }
        }
}

/**
 * BLIK phone number and IBAN of the person being paid, loaded from Supabase for the settle-up sheet.
 * Empty strings mean the person has not provided the value.
 */
data class RecipientPaymentDetails(
    val userId: String,
    val isLoading: Boolean = true,
    val phoneNumber: String = "",
    val iban: String = "",
    val errorMessage: String? = null
)

/**
 * Complete UI state for the Settlements tab.
 */
data class SettlementsDashboardState(
    val isLoading: Boolean = false,
    val isRefreshing: Boolean = false,
    val hasLoadedOnce: Boolean = false,
    val errorMessage: String? = null,
    val totalBalanceCents: Long = 0L,
    val totalToReceiveCents: Long = 0L,
    val totalToPayCents: Long = 0L,
    val debtorsCount: Int = 0,
    val creditorsCount: Int = 0,
    val mustPayList: List<SettlementPersonItem> = emptyList(),
    val waitingForReturnList: List<SettlementPersonItem> = emptyList(),
    val allGroups: List<GroupDashboardState> = emptyList(),
    val isSubmittingSettlement: Boolean = false,
    val selectedCurrency: String = "PLN",
    val availableCurrencies: List<String> = listOf("PLN"),
    val recipientPaymentDetails: RecipientPaymentDetails? = null,
    /** Ids of pending settlements being approved or rejected right now (their buttons are disabled). */
    val processingSettlementIds: Set<String> = emptySet(),
    /** Outgoing pending settlements sent by the current user in [selectedCurrency] (including zero-net peers). */
    val outgoingPendingSettlements: List<SettlementDto> = emptyList(),
    /**
     * Remaining payable cents (> 0) per (groupId, creditorUserId) after counting the current user's
     * own outgoing pending settlements in each group's net balances.
     */
    val payableCentsByGroupAndCreditor: Map<Pair<String, String>, Long> = emptyMap(),
    /** Per-group simplified transfer plans for groups in [selectedCurrency]. */
    val simplifiedPlans: List<GroupSimplifiedPlan> = emptyList(),
    /** Total number of direct pairwise transfers before simplification in [selectedCurrency]. */
    val totalRawTransfersCount: Int = 0,
    /** Total number of transfers after simplification in [selectedCurrency]. */
    val totalSimplifiedTransfersCount: Int = 0
) {
    val totalMattersCount: Int
        get() = debtorsCount + creditorsCount

    /** Number of transfers eliminated by Simplify Debts across groups in [selectedCurrency]. */
    val savedTransfersCount: Int
        get() = (totalRawTransfersCount - totalSimplifiedTransfersCount).coerceAtLeast(0)
}
