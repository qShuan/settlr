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

    /** Replaces an expense's amount, payers and split atomically (author or group owner only). */
    @POST("rest/v1/rpc/update_expense")
    suspend fun updateExpense(@Body request: UpdateExpenseRpcRequest): Response<String>

    /** Deletes an expense with its splits (author or group owner only). */
    @POST("rest/v1/rpc/delete_expense")
    suspend fun deleteExpense(@Body request: DeleteExpenseRpcRequest): Response<Boolean>

    /** Expenses (newest first) with their splits for the groups matched by [groupIdFilter], e.g. in.(id1,id2). */
    @GET("rest/v1/expenses?select=*,expense_splits(*),expense_payers(*)&order=created_at.desc")
    suspend fun getExpenses(
        @Query(value = "group_id", encoded = true) groupIdFilter: String
    ): Response<List<ExpenseDto>>

    /** Completed settlements (see [isCompleted]: status other than pending) for the groups matched by [groupIdFilter], e.g. in.(id1,id2). */
    @GET("rest/v1/settlements?select=*&status=neq.pending")
    suspend fun getSettledSettlements(
        @Query(value = "group_id", encoded = true) groupIdFilter: String
    ): Response<List<SettlementDto>>

    /** All settlements (settled and pending) for the groups matched by [groupIdFilter], e.g. in.(id1,id2). */
    @GET("rest/v1/settlements?select=*&order=created_at.desc")
    suspend fun getAllSettlements(
        @Query(value = "group_id", encoded = true) groupIdFilter: String
    ): Response<List<SettlementDto>>

    /** Records pending settlements from the current user in several groups atomically (see supabase/settlements.sql). */
    @POST("rest/v1/rpc/record_settlements")
    suspend fun recordSettlementsRpc(
        @Body request: RecordSettlementsRpcRequest
    ): Response<List<SettlementDto>>

    /** Approves a pending settlement via RPC. */
    @POST("rest/v1/rpc/approve_settlement")
    suspend fun approveSettlementRpc(
        @Body request: SettlementActionRpcRequest
    ): Response<SettlementDto>

    /** Rejects a pending settlement via RPC. */
    @POST("rest/v1/rpc/reject_settlement")
    suspend fun rejectSettlementRpc(
        @Body request: SettlementActionRpcRequest
    ): Response<Boolean>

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
