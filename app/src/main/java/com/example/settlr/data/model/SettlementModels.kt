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
    /** Negative if current user owes them, positive if they owe current user. */
    val amountCents: Long = 0L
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
    val isReminded: Boolean = false
)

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
    val recipientPaymentDetails: RecipientPaymentDetails? = null
) {
    val totalMattersCount: Int
        get() = debtorsCount + creditorsCount
}
