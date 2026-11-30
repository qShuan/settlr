package com.example.settlr.data.remote

import com.google.gson.annotations.SerializedName
import java.math.BigDecimal

/**
 * Body of RPC POST /rest/v1/rpc/create_expense (see supabase/expenses.sql).
 * The function inserts the expense and its splits in one transaction and returns the new id.
 */
data class CreateExpenseRpcRequest(
    @SerializedName("p_group_id") val groupId: String,
    @SerializedName("p_title") val title: String,
    @SerializedName("p_description") val description: String,
    @SerializedName("p_amount") val amount: BigDecimal,
    @SerializedName("p_currency") val currency: String,
    @SerializedName("p_paid_by") val paidBy: String,
    @SerializedName("p_split_method") val splitMethod: String,
    @SerializedName("p_category") val category: String,
    @SerializedName("p_splits") val splits: List<CreateExpenseSplitParam>,
    /** Every payer with the amount they paid; null when [paidBy] paid everything. */
    @SerializedName("p_payers") val payers: List<CreateExpensePayerParam>? = null,
    /** Receipt positions of an itemized split; null for other methods. */
    @SerializedName("p_items") val items: List<CreateExpenseItemParam>? = null,
    /** "yyyy-MM-dd" when the expense happened; null means today (omitted from the JSON). */
    @SerializedName("p_expense_date") val expenseDate: String? = null
)

/**
 * Body of RPC POST /rest/v1/rpc/update_expense (see supabase/expense_edit_delete.sql).
 * Same rules as create_expense; the group and currency of the expense never change.
 */
data class UpdateExpenseRpcRequest(
    @SerializedName("p_expense_id") val expenseId: String,
    @SerializedName("p_title") val title: String,
    @SerializedName("p_description") val description: String,
    @SerializedName("p_amount") val amount: BigDecimal,
    @SerializedName("p_paid_by") val paidBy: String,
    @SerializedName("p_split_method") val splitMethod: String,
    @SerializedName("p_category") val category: String,
    @SerializedName("p_splits") val splits: List<CreateExpenseSplitParam>,
    @SerializedName("p_payers") val payers: List<CreateExpensePayerParam>? = null,
    @SerializedName("p_items") val items: List<CreateExpenseItemParam>? = null,
    /** New "yyyy-MM-dd" date of the expense; null keeps the current one. */
    @SerializedName("p_expense_date") val expenseDate: String? = null
)

/** Body of RPC POST /rest/v1/rpc/delete_expense. */
data class DeleteExpenseRpcRequest(
    @SerializedName("p_expense_id") val expenseId: String
)

data class CreateExpensePayerParam(
    @SerializedName("user_id") val userId: String,
    val amount: BigDecimal
)

data class CreateExpenseItemParam(
    val name: String,
    val amount: BigDecimal,
    @SerializedName("user_ids") val userIds: List<String>
)

data class CreateExpenseSplitParam(
    @SerializedName("user_id") val userId: String,
    @SerializedName("share_amount") val shareAmount: BigDecimal,
    @SerializedName("share_percent") val sharePercent: BigDecimal? = null,
    @SerializedName("share_weight") val shareWeight: BigDecimal? = null,
    @SerializedName("share_adjustment") val shareAdjustment: BigDecimal? = null
)

/** Row of public.expense_splits. */
data class ExpenseSplitDto(
    @SerializedName("expense_id") val expenseId: String,
    @SerializedName("user_id") val userId: String,
    @SerializedName("share_amount") val shareAmount: BigDecimal,
    @SerializedName("share_percent") val sharePercent: BigDecimal? = null,
    @SerializedName("share_weight") val shareWeight: BigDecimal? = null,
    @SerializedName("share_adjustment") val shareAdjustment: BigDecimal? = null
)

/** Row of public.expense_payers (only for expenses paid by several people). */
data class ExpensePayerDto(
    @SerializedName("expense_id") val expenseId: String,
    @SerializedName("user_id") val userId: String,
    val amount: BigDecimal
)

/** Element of the expenses.items JSON column. */
data class ExpenseItemDto(
    val name: String,
    val amount: BigDecimal,
    @SerializedName("user_ids") val userIds: List<String>
)

/** Row of public.group_split_rules: the default split of a group. */
data class GroupSplitRuleDto(
    @SerializedName("group_id") val groupId: String,
    @SerializedName("split_method") val splitMethod: String,
    val shares: Map<String, BigDecimal>,
    @SerializedName("updated_at") val updatedAt: String? = null
)

/** Row of public.expenses with embedded expense_splits and expense_payers. */
data class ExpenseDto(
    val id: String,
    @SerializedName("group_id") val groupId: String,
    @SerializedName("paid_by") val paidBy: String,
    val title: String,
    val amount: BigDecimal,
    @SerializedName("created_by") val createdBy: String? = null,
    val description: String? = null,
    val currency: String? = null,
    @SerializedName("split_method") val splitMethod: String? = null,
    val category: String? = null,
    @SerializedName("created_at") val createdAt: String? = null,
    @SerializedName("updated_at") val updatedAt: String? = null,
    /** Calendar day the expense happened ("yyyy-MM-dd"); can be earlier than [createdAt]. */
    @SerializedName("expense_date") val expenseDate: String? = null,
    @SerializedName("expense_splits") val splits: List<ExpenseSplitDto>? = null,
    @SerializedName("expense_payers") val payers: List<ExpensePayerDto>? = null,
    val items: List<ExpenseItemDto>? = null
)

/** Row of public.settlements: a payment of [amount] from [fromUserId] to [toUserId] within a group. */
data class SettlementDto(
    val id: String,
    @SerializedName("group_id") val groupId: String,
    @SerializedName("from_user_id") val fromUserId: String,
    @SerializedName("to_user_id") val toUserId: String,
    val amount: BigDecimal,
    val currency: String? = null,
    val status: String? = null,
    val note: String? = null,
    @SerializedName("created_at") val createdAt: String? = null,
    @SerializedName("settled_at") val settledAt: String? = null
)

/** Value of settlements.status while the recipient has not approved the payment yet. */
const val SETTLEMENT_STATUS_PENDING = "pending"

/** Waiting for the recipient's approval; does not change balances yet. */
val SettlementDto.isPending: Boolean
    get() = status == SETTLEMENT_STATUS_PENDING

/** Approved settlement that counts towards balances (every status other than pending). */
val SettlementDto.isCompleted: Boolean
    get() = !isPending

/**
 * Request body for RPC POST /rest/v1/rpc/record_settlements.
 * The payer is always the authenticated user, every row is created as pending in its group's
 * currency, and either all [items] are saved or none.
 */
data class RecordSettlementsRpcRequest(
    @SerializedName("p_to_user_id") val toUserId: String,
    @SerializedName("p_items") val items: List<RecordSettlementItemParam>,
    @SerializedName("p_note") val note: String? = null
)

data class RecordSettlementItemParam(
    @SerializedName("group_id") val groupId: String,
    val amount: BigDecimal
)

/** Request body for settlement action RPCs (/rest/v1/rpc/approve_settlement, /rest/v1/rpc/reject_settlement). */
data class SettlementActionRpcRequest(
    @SerializedName("p_settlement_id") val settlementId: String
)
