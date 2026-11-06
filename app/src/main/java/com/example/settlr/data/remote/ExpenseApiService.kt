package com.example.settlr.data.remote

import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.Query

interface ExpenseApiService {

    /** Creates an expense with its splits atomically; returns the new expense id. */
    @POST("rest/v1/rpc/create_expense")
    suspend fun createExpense(@Body request: CreateExpenseRpcRequest): Response<String>

    /** Expenses (newest first) with their splits for the groups matched by [groupIdFilter], e.g. in.(id1,id2). */
    @GET("rest/v1/expenses?select=*,expense_splits(*)&order=created_at.desc")
    suspend fun getExpenses(
        @Query(value = "group_id", encoded = true) groupIdFilter: String
    ): Response<List<ExpenseDto>>

    /** Completed settlements (settled_at set) for the groups matched by [groupIdFilter], e.g. in.(id1,id2). */
    @GET("rest/v1/settlements?select=*&settled_at=not.is.null")
    suspend fun getSettledSettlements(
        @Query(value = "group_id", encoded = true) groupIdFilter: String
    ): Response<List<SettlementDto>>
}
