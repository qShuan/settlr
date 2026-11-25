package com.example.settlr.data.remote

import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.Headers
import retrofit2.http.PATCH
import retrofit2.http.POST
import retrofit2.http.Query

/**
 * Retrofit API service for in-app notifications and payment reminders in Supabase.
 */
interface NotificationApiService {

    @GET("rest/v1/notifications")
    suspend fun getNotifications(
        @Query(value = "recipient_id", encoded = true) recipientFilter: String,
        @Query("select") select: String = "id,recipient_id,sender_id,group_id,type,title,body,is_read,created_at",
        @Query("order") order: String = "created_at.desc",
        @Query("limit") limit: Int = 50
    ): Response<List<NotificationDto>>

    @PATCH("rest/v1/notifications")
    @Headers("Prefer: return=minimal")
    suspend fun markAsRead(
        @Query(value = "id", encoded = true) idFilter: String,
        @Body request: MarkNotificationReadRequest = MarkNotificationReadRequest(true)
    ): Response<Void>

    @PATCH("rest/v1/notifications")
    @Headers("Prefer: return=minimal")
    suspend fun markAllAsRead(
        @Query(value = "recipient_id", encoded = true) recipientFilter: String,
        @Query(value = "is_read", encoded = true) isReadFilter: String = "eq.false",
        @Body request: MarkNotificationReadRequest = MarkNotificationReadRequest(true)
    ): Response<Void>

    @POST("rest/v1/rpc/send_payment_reminder")
    suspend fun sendPaymentReminderRpc(
        @Body request: SendReminderRpcRequest
    ): Response<String>

    @POST("rest/v1/rpc/send_bulk_payment_reminders")
    suspend fun sendBulkPaymentRemindersRpc(
        @Body request: SendBulkRemindersRpcRequest
    ): Response<List<String>>
}
