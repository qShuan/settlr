package com.example.settlr.data.remote

import com.google.gson.annotations.SerializedName

/**
 * Row returned from `public.notifications`.
 */
data class NotificationDto(
    val id: String,
    @SerializedName("recipient_id")
    val recipientId: String,
    @SerializedName("sender_id")
    val senderId: String? = null,
    @SerializedName("group_id")
    val groupId: String? = null,
    val type: String = "reminder",
    val title: String = "",
    val body: String = "",
    @SerializedName("is_read")
    val isRead: Boolean = false,
    @SerializedName("created_at")
    val createdAt: String? = null
)

data class SendReminderRpcRequest(
    @SerializedName("p_recipient_id")
    val recipientId: String,
    @SerializedName("p_group_id")
    val groupId: String? = null,
    @SerializedName("p_amount_text")
    val amountText: String? = null
)

data class SendBulkReminderItem(
    @SerializedName("recipient_id")
    val recipientId: String,
    @SerializedName("group_id")
    val groupId: String? = null,
    @SerializedName("amount_text")
    val amountText: String? = null
)

data class SendBulkRemindersRpcRequest(
    @SerializedName("p_items")
    val items: List<SendBulkReminderItem>
)

data class MarkNotificationReadRequest(
    @SerializedName("is_read")
    val isRead: Boolean = true
)
