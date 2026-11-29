package com.example.settlr.data.repository

import com.example.settlr.data.remote.ApiClient
import com.example.settlr.data.remote.MarkNotificationReadRequest
import com.example.settlr.data.remote.NotificationApiService
import com.example.settlr.data.remote.NotificationDto
import com.example.settlr.data.remote.SendBulkReminderItem
import com.example.settlr.data.remote.SendBulkRemindersRpcRequest
import com.example.settlr.data.remote.SendReminderRpcRequest
import com.example.settlr.data.remote.SessionManager
import com.google.gson.JsonParser
import kotlinx.coroutines.CancellationException

/**
 * Repository for reading notifications, marking them read, and sending debt reminders to other users.
 */
class NotificationRepository(
    private val apiService: NotificationApiService = ApiClient.notificationApiService
) {

    suspend fun getNotifications(): Result<List<NotificationDto>> {
        val userId = SessionManager.currentUserId
            ?: return Result.failure(Exception("Brak aktywnej sesji użytkownika"))

        return try {
            val response = apiService.getNotifications(recipientFilter = "eq.$userId")
            if (response.isSuccessful) {
                Result.success(response.body() ?: emptyList())
            } else {
                val raw = response.errorBody()?.string().orEmpty()
                Result.failure(Exception(extractMessage(raw, "Nie udało się pobrać powiadomień")))
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun markAsRead(notificationId: String): Result<Unit> {
        return try {
            val response = apiService.markAsRead(
                idFilter = "eq.$notificationId",
                request = MarkNotificationReadRequest(true)
            )
            if (response.isSuccessful) {
                Result.success(Unit)
            } else {
                Result.failure(Exception("Nie udało się oznaczyć powiadomienia jako przeczytane"))
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun markAllAsRead(): Result<Unit> {
        val userId = SessionManager.currentUserId
            ?: return Result.failure(Exception("Brak aktywnej sesji użytkownika"))

        return try {
            val response = apiService.markAllAsRead(
                recipientFilter = "eq.$userId",
                request = MarkNotificationReadRequest(true)
            )
            if (response.isSuccessful) {
                Result.success(Unit)
            } else {
                Result.failure(Exception("Nie udało się oznaczyć powiadomień jako przeczytane"))
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun sendReminder(
        recipientId: String,
        groupId: String? = null,
        amountText: String? = null
    ): Result<Unit> {
        return try {
            val response = apiService.sendPaymentReminderRpc(
                SendReminderRpcRequest(
                    recipientId = recipientId,
                    groupId = groupId,
                    amountText = amountText
                )
            )
            if (response.isSuccessful) {
                Result.success(Unit)
            } else {
                val raw = response.errorBody()?.string().orEmpty()
                Result.failure(Exception(extractMessage(raw, "Nie udało się wysłać przypomnienia")))
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun sendBulkReminders(items: List<SendBulkReminderItem>): Result<List<String>> {
        if (items.isEmpty()) return Result.success(emptyList())
        return try {
            val response = apiService.sendBulkPaymentRemindersRpc(
                SendBulkRemindersRpcRequest(items = items)
            )
            if (response.isSuccessful) {
                Result.success(response.body().orEmpty())
            } else {
                val raw = response.errorBody()?.string().orEmpty()
                Result.failure(Exception(extractMessage(raw, "Nie udało się wysłać przypomnień")))
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun extractMessage(raw: String, fallback: String): String {
        if (raw.isBlank()) return fallback
        return try {
            val obj = JsonParser.parseString(raw).asJsonObject
            obj.get("message")?.asString?.takeIf { it.isNotBlank() } ?: fallback
        } catch (_: Exception) {
            fallback
        }
    }
}
