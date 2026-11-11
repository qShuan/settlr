package com.example.settlr.data.repository

import com.example.settlr.data.model.GroupSplitRule
import com.example.settlr.data.model.NewExpense
import com.example.settlr.data.model.SplitMethod
import com.example.settlr.data.model.centsToDecimal
import com.example.settlr.data.remote.ApiClient
import com.example.settlr.data.remote.CreateExpenseRpcRequest
import com.example.settlr.data.remote.CreateExpenseItemParam
import com.example.settlr.data.remote.CreateExpensePayerParam
import com.example.settlr.data.remote.CreateExpenseSplitParam
import com.example.settlr.data.remote.ExpenseApiService
import com.example.settlr.data.remote.ExpenseDto
import com.example.settlr.data.remote.GroupSplitRuleDto
import com.example.settlr.data.remote.SettlementDto
import com.google.gson.JsonParser
import retrofit2.Response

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
        if (expense.shares.isEmpty() || expense.shares.sumOf { it.amountCents } != expense.amountCents) {
            return Result.failure(IllegalArgumentException("Podział wydatku nie sumuje się do kwoty wydatku"))
        }
        if (expense.payers.isNotEmpty() && (
                expense.payers.sumOf { it.amountCents } != expense.amountCents ||
                    expense.payers.any { it.amountCents <= 0 } ||
                    expense.payers.none { it.userId == expense.paidBy }
                )
        ) {
            return Result.failure(IllegalArgumentException("Wpłaty płacących nie sumują się do kwoty wydatku"))
        }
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
        if (code == "PGRST202" || (response.code() == 404 && raw.contains("create_expense"))) {
            return "Brak funkcji create_expense w Supabase. Uruchom skrypt 'supabase/expenses.sql' w panelu Supabase."
        }
        return json?.get("message")?.takeIf { it.isJsonPrimitive }?.asString
            ?: "$fallback (kod ${response.code()})"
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
    items = items.takeIf { it.isNotEmpty() }?.map { CreateExpenseItemParam(it.name, centsToDecimal(it.amountCents), it.userIds) }
)
