package com.example.settlr.data.remote

import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.Headers
import retrofit2.http.POST
import retrofit2.http.Query

interface ExpenseApiService {

    /** Creates an expense with its splits atomically; returns the new expense id. */
    @POST("rest/v1/rpc/create_expense")
    suspend fun createExpense(@Body request: CreateExpenseRpcRequest): Response<String>

    /** Expenses (newest first) with their splits for the groups matched by [groupIdFilter], e.g. in.(id1,id2). */
    @GET("rest/v1/expenses?select=*,expense_splits(*),expense_payers(*)&order=created_at.desc")
    suspend fun getExpenses(
        @Query(value = "group_id", encoded = true) groupIdFilter: String
    ): Response<List<ExpenseDto>>

    /** Completed settlements (settled_at set) for the groups matched by [groupIdFilter], e.g. in.(id1,id2). */
    @GET("rest/v1/settlements?select=*&settled_at=not.is.null")
    suspend fun getSettledSettlements(
        @Query(value = "group_id", encoded = true) groupIdFilter: String
    ): Response<List<SettlementDto>>

    /** The default split rule of the group matched by [groupIdFilter] (eq.id); empty when none is set. */
    @GET("rest/v1/group_split_rules?select=*")
    suspend fun getGroupSplitRules(
        @Query(value = "group_id", encoded = true) groupIdFilter: String
    ): Response<List<GroupSplitRuleDto>>

    /** Creates or replaces the default split rule of a group (one row per group). */
    @POST("rest/v1/group_split_rules?on_conflict=group_id")
    @Headers("Prefer: resolution=merge-duplicates,return=minimal")
    suspend fun saveGroupSplitRule(@Body rule: GroupSplitRuleDto): Response<Void>
}
