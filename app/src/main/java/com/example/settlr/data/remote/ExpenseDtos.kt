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
    @SerializedName("p_splits") val splits: List<CreateExpenseSplitParam>
)

data class CreateExpenseSplitParam(
    @SerializedName("user_id") val userId: String,
    @SerializedName("share_amount") val shareAmount: BigDecimal,
    @SerializedName("share_percent") val sharePercent: BigDecimal? = null,
    @SerializedName("share_weight") val shareWeight: BigDecimal? = null
)

/** Row of public.expense_splits. */
data class ExpenseSplitDto(
    @SerializedName("expense_id") val expenseId: String,
    @SerializedName("user_id") val userId: String,
    @SerializedName("share_amount") val shareAmount: BigDecimal,
    @SerializedName("share_percent") val sharePercent: BigDecimal? = null,
    @SerializedName("share_weight") val shareWeight: BigDecimal? = null
)

/** Row of public.expenses with embedded expense_splits. */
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
    @SerializedName("expense_splits") val splits: List<ExpenseSplitDto>? = null
)

/** Row of public.settlements: a payment of [amount] from [fromUserId] to [toUserId] within a group. */
data class SettlementDto(
    val id: String,
    @SerializedName("group_id") val groupId: String,
    @SerializedName("from_user_id") val fromUserId: String,
    @SerializedName("to_user_id") val toUserId: String,
    val amount: BigDecimal,
    val currency: String? = null,
    val note: String? = null,
    @SerializedName("created_at") val createdAt: String? = null,
    @SerializedName("settled_at") val settledAt: String? = null
)
