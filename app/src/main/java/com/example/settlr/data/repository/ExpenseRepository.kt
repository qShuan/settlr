package com.example.settlr.data.repository

import android.util.Log
import com.example.settlr.data.model.GroupSplitRule
import com.example.settlr.data.model.NewExpense
import com.example.settlr.data.model.SplitMethod
import com.example.settlr.data.model.centsToDecimal
import com.example.settlr.data.remote.ApiClient
import com.example.settlr.data.remote.CreateExpenseRpcRequest
import com.example.settlr.data.remote.CreateExpenseItemParam
import com.example.settlr.data.remote.CreateExpensePayerParam
import com.example.settlr.data.remote.CreateExpenseSplitParam
import com.example.settlr.data.remote.DeleteExpenseRpcRequest
import com.example.settlr.data.remote.UpdateExpenseRpcRequest
import com.example.settlr.data.remote.ExpenseApiService
import com.example.settlr.data.remote.ExpenseDto
import com.example.settlr.data.remote.GroupSplitRuleDto
import com.example.settlr.data.remote.RecordSettlementItemParam
import com.example.settlr.data.remote.RecordSettlementsRpcRequest
import com.example.settlr.data.remote.SettlementActionRpcRequest
import com.example.settlr.data.remote.SettlementDto
import com.google.gson.JsonParser
import retrofit2.Response
import java.math.BigDecimal
import java.math.RoundingMode

/**
 * Saves and reads group expenses in Supabase.
 */
class ExpenseRepository(
    private val apiService: ExpenseApiService = ApiClient.expenseApiService
) {

    /**
     * Saves [expense] with its splits via the create_expense RPC.
     * @return the id of the created expense.
     */
    suspend fun createExpense(expense: NewExpense): Result<String> {
        validate(expense)?.let { return Result.failure(it) }
        return try {
            val response = apiService.createExpense(expense.toRpcRequest())
            if (response.isSuccessful) {
                val id = response.body()
                if (id.isNullOrBlank()) {
                    Result.failure(Exception("Serwer nie zwrócił identyfikatora wydatku"))
                } else {
                    Result.success(id)
                }
            } else {
                Result.failure(Exception(errorMessage(response, "Błąd zapisu wydatku")))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Replaces expense [expenseId] with [expense] (amount, payers, split, title, category, note)
     * via the update_expense RPC. The group and currency of the expense stay unchanged.
     */
    suspend fun updateExpense(expenseId: String, expense: NewExpense): Result<Unit> {
        validate(expense)?.let { return Result.failure(it) }
        return try {
            val response = apiService.updateExpense(expense.toUpdateRpcRequest(expenseId))
            if (response.isSuccessful) {
                Result.success(Unit)
            } else {
                Result.failure(Exception(errorMessage(response, "Błąd zapisu zmian w wydatku")))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /** Deletes expense [expenseId] with its splits via the delete_expense RPC. */
    suspend fun deleteExpense(expenseId: String): Result<Unit> {
        return try {
            val response = apiService.deleteExpense(DeleteExpenseRpcRequest(expenseId))
            if (response.isSuccessful) {
                Result.success(Unit)
            } else {
                Result.failure(Exception(errorMessage(response, "Błąd usuwania wydatku")))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /** Client-side guard mirroring the RPC rules: shares and payments must add up to the amount. */
    private fun validate(expense: NewExpense): IllegalArgumentException? {
        if (expense.shares.isEmpty() || expense.shares.sumOf { it.amountCents } != expense.amountCents) {
            return IllegalArgumentException("Podział wydatku nie sumuje się do kwoty wydatku")
        }
        if (expense.payers.isNotEmpty() && (
                expense.payers.sumOf { it.amountCents } != expense.amountCents ||
                    expense.payers.any { it.amountCents <= 0 } ||
                    expense.payers.none { it.userId == expense.paidBy }
                )
        ) {
            return IllegalArgumentException("Wpłaty płacących nie sumują się do kwoty wydatku")
        }
        return null
    }

    /** Fetches expenses with splits for the given groups (newest first). */
    suspend fun getExpenses(groupIds: List<String>): Result<List<ExpenseDto>> {
        if (groupIds.isEmpty()) return Result.success(emptyList())
        return try {
            val response = apiService.getExpenses("in.(${groupIds.joinToString(",")})")
            if (response.isSuccessful) {
                Result.success(response.body() ?: emptyList())
            } else {
                Result.failure(Exception(errorMessage(response, "Błąd pobierania wydatków")))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /** Fetches completed settlements (repayments between members) for the given groups. */
    suspend fun getSettlements(groupIds: List<String>): Result<List<SettlementDto>> {
        if (groupIds.isEmpty()) return Result.success(emptyList())
        return try {
            val response = apiService.getSettledSettlements("in.(${groupIds.joinToString(",")})")
            if (response.isSuccessful) {
                Result.success(response.body() ?: emptyList())
            } else {
                Result.failure(Exception(errorMessage(response, "Błąd pobierania rozliczeń")))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /** Fetches all settlements (both pending and completed) for the given groups. */
    suspend fun getAllSettlements(groupIds: List<String>): Result<List<SettlementDto>> {
        if (groupIds.isEmpty()) return Result.success(emptyList())
        return try {
            val response = apiService.getAllSettlements("in.(${groupIds.joinToString(",")})")
            if (response.isSuccessful) {
                Result.success(response.body() ?: emptyList())
            } else {
                Result.failure(Exception(errorMessage(response, "Błąd pobierania rozliczeń")))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Records payments from the current user to [toUserId] (amount per group id) via the
     * record_settlements RPC in a single transaction: either every settlement is saved or none.
     * The server always stores them as pending; only [toUserId] can approve or reject them.
     */
    suspend fun recordSettlements(
        toUserId: String,
        amountsByGroupId: Map<String, BigDecimal>,
        note: String? = null
    ): Result<List<SettlementDto>> {
        return try {
            val request = RecordSettlementsRpcRequest(
                toUserId = toUserId,
                items = amountsByGroupId.map { (groupId, amount) ->
                    RecordSettlementItemParam(groupId, amount.setScale(2, RoundingMode.HALF_UP))
                },
                note = note
            )
            val response = apiService.recordSettlementsRpc(request)
            val created = response.body()
            if (response.isSuccessful && !created.isNullOrEmpty()) {
                Result.success(created)
            } else if (response.isSuccessful) {
                Result.failure(Exception("Brak danych rozliczenia w odpowiedzi serwera"))
            } else {
                Result.failure(Exception(errorMessage(response, "Błąd rejestracji rozliczenia")))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /** Approves a pending settlement addressed to the current user. */
    suspend fun approveSettlement(settlementId: String): Result<Unit> {
        return try {
            val response = apiService.approveSettlementRpc(SettlementActionRpcRequest(settlementId))
            if (response.isSuccessful) {
                Result.success(Unit)
            } else {
                Result.failure(Exception(errorMessage(response, "Błąd zatwierdzania rozliczenia")))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /** Rejects (deletes) a pending settlement addressed to the current user. */
    suspend fun rejectSettlement(settlementId: String): Result<Unit> {
        return try {
            val response = apiService.rejectSettlementRpc(SettlementActionRpcRequest(settlementId))
            if (response.isSuccessful) {
                Result.success(Unit)
            } else {
                Result.failure(Exception(errorMessage(response, "Błąd odrzucania rozliczenia")))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /** The group's default split, or null when none is stored (or it uses a method that cannot be a default). */
    suspend fun getGroupSplitRule(groupId: String): Result<GroupSplitRule?> {
        return try {
            val response = apiService.getGroupSplitRules("eq.$groupId")
            if (response.isSuccessful) {
                val row = response.body()?.firstOrNull()
                val method = SplitMethod.fromApi(row?.splitMethod)?.takeIf { it.canBeGroupDefault }
                Result.success(if (row != null && method != null) GroupSplitRule(row.groupId, method, row.shares) else null)
            } else {
                Result.failure(Exception(errorMessage(response, "Błąd pobierania domyślnego podziału")))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /** Stores [rule] as the group's default split, replacing the previous one. */
    suspend fun saveGroupSplitRule(rule: GroupSplitRule): Result<Unit> {
        if (!rule.method.canBeGroupDefault) {
            return Result.failure(IllegalArgumentException("Tego sposobu podziału nie można zapisać jako domyślnego"))
        }
        return try {
            val response = apiService.saveGroupSplitRule(GroupSplitRuleDto(rule.groupId, rule.method.apiValue, rule.values))
            if (response.isSuccessful) {
                Result.success(Unit)
            } else {
                Result.failure(Exception(errorMessage(response, "Błąd zapisu domyślnego podziału")))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun errorMessage(response: Response<*>, fallback: String): String {
        val raw = response.errorBody()?.string().orEmpty()
        val json = try {
            JsonParser.parseString(raw).takeIf { it.isJsonObject }?.asJsonObject
        } catch (_: Exception) {
            null
        }
        val code = json?.get("code")?.takeIf { it.isJsonPrimitive }?.asString
        // Backend setup problems: the fix is for the developer (log), the user only sees a generic message
        val developerHint = when {
            code == "PGRST202" ->
                "Missing RPC function in Supabase, run the matching script from supabase/: $raw"
            raw.contains("Could not choose the best candidate function") || code == "PGRST203" || raw.contains("42725") ->
                "Ambiguous RPC overloads in Supabase, run supabase/fix_create_expense_overloads.sql: $raw"
            else -> null
        }
        if (developerHint != null) {
            logDeveloperHint(developerHint)
            return "$fallback. Spróbuj ponownie później."
        }
        return json?.get("message")?.takeIf { it.isJsonPrimitive }?.asString
            ?: "$fallback (kod ${response.code()})"
    }

    private fun logDeveloperHint(message: String) {
        // android.util.Log is not available in plain JVM unit tests
        runCatching { Log.w(TAG, message) }
    }

    private companion object {
        const val TAG = "ExpenseRepository"
    }
}

private fun NewExpense.toRpcRequest() = CreateExpenseRpcRequest(
    groupId = groupId,
    title = title,
    description = description,
    amount = centsToDecimal(amountCents),
    currency = currency,
    paidBy = paidBy,
    splitMethod = splitMethod.apiValue,
    category = category,
    splits = shares.map {
        CreateExpenseSplitParam(
            userId = it.userId,
            shareAmount = centsToDecimal(it.amountCents),
            sharePercent = it.percent,
            shareWeight = it.weight,
            shareAdjustment = it.adjustment?.let(::centsToDecimal)
        )
    },
    payers = payers.takeIf { it.isNotEmpty() }?.map { CreateExpensePayerParam(it.userId, centsToDecimal(it.amountCents)) },
    items = items.takeIf { it.isNotEmpty() }?.map { CreateExpenseItemParam(it.name, centsToDecimal(it.amountCents), it.userIds) },
    expenseDate = expenseDate
)

private fun NewExpense.toUpdateRpcRequest(expenseId: String) = toRpcRequest().let {
    UpdateExpenseRpcRequest(
        expenseId = expenseId,
        title = it.title,
        description = it.description,
        amount = it.amount,
        paidBy = it.paidBy,
        splitMethod = it.splitMethod,
        category = it.category,
        splits = it.splits,
        payers = it.payers,
        items = it.items,
        expenseDate = it.expenseDate
    )
}
