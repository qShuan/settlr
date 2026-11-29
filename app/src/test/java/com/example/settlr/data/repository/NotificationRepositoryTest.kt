package com.example.settlr.data.repository

import com.example.settlr.data.remote.MarkNotificationReadRequest
import com.example.settlr.data.remote.NotificationApiService
import com.example.settlr.data.remote.NotificationDto
import com.example.settlr.data.remote.SendBulkReminderItem
import com.example.settlr.data.remote.SendBulkRemindersRpcRequest
import com.example.settlr.data.remote.SendReminderRpcRequest
import com.example.settlr.data.remote.SessionManager
import com.example.settlr.fakes.jsonError
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import retrofit2.Response

class NotificationRepositoryTest {

    private lateinit var api: FakeNotificationApiService
    private lateinit var repository: NotificationRepository

    @Before
    fun setUp() {
        SessionManager.setSession(token = "test-token", userId = "user-1")
        api = FakeNotificationApiService()
        repository = NotificationRepository(apiService = api)
    }

    @After
    fun tearDown() {
        SessionManager.clear()
    }

    @Test
    fun getNotifications_queriesCurrentUserAndReturnsList() = runTest {
        var capturedFilter: String? = null
        api.onGetNotifications = { filter ->
            capturedFilter = filter
            Response.success(
                listOf(
                    NotificationDto(
                        id = "n1",
                        recipientId = "user-1",
                        senderId = "user-2",
                        title = "Przypomnienie o rozliczeniu",
                        body = "Kasia przypomina o rozliczeniu (50,00 zł)."
                    )
                )
            )
        }

        val result = repository.getNotifications()

        assertTrue(result.isSuccess)
        assertEquals("eq.user-1", capturedFilter)
        assertEquals(1, result.getOrThrow().size)
    }

    @Test
    fun sendReminder_callsRpcAndPropagatesErrorMessage() = runTest {
        var capturedReq: SendReminderRpcRequest? = null
        api.onSendReminder = { req ->
            capturedReq = req
            Response.success("notif-id-1")
        }

        val ok = repository.sendReminder(recipientId = "u2", groupId = "g1", amountText = "120,00 zł")
        assertTrue(ok.isSuccess)
        assertEquals("u2", capturedReq?.recipientId)
        assertEquals("g1", capturedReq?.groupId)
        assertEquals("120,00 zł", capturedReq?.amountText)

        api.onSendReminder = {
            jsonError(400, """{"message":"Możesz wysyłać przypomnienia tylko członkom wspólnej grupy."}""")
        }
        val err = repository.sendReminder(recipientId = "u99")
        assertTrue(err.isFailure)
        assertEquals("Możesz wysyłać przypomnienia tylko członkom wspólnej grupy.", err.exceptionOrNull()?.message)
    }

    @Test
    fun sendBulkReminders_returnsOnlyActuallySentRecipientIds() = runTest {
        var capturedItems: List<SendBulkReminderItem>? = null
        api.onSendBulk = { req ->
            capturedItems = req.items
            Response.success(listOf("u2"))
        }

        val res = repository.sendBulkReminders(
            listOf(
                SendBulkReminderItem(recipientId = "u2", amountText = "50,00 zł"),
                SendBulkReminderItem(recipientId = "u3", amountText = "30,00 zł")
            )
        )

        assertTrue(res.isSuccess)
        assertEquals(listOf("u2"), res.getOrThrow())
        assertEquals(2, capturedItems?.size)
    }

    @Test
    fun markAsRead_and_markAllAsRead_succeed() = runTest {
        var markedId: String? = null
        var markedAllRecipient: String? = null
        api.onMarkRead = { filter ->
            markedId = filter
            Response.success(null)
        }
        api.onMarkAllRead = { filter ->
            markedAllRecipient = filter
            Response.success(null)
        }

        assertTrue(repository.markAsRead("n1").isSuccess)
        assertEquals("eq.n1", markedId)

        assertTrue(repository.markAllAsRead().isSuccess)
        assertEquals("eq.user-1", markedAllRecipient)
    }

    @Test
    fun sendReminder_and_sendBulkReminders_rethrowCancellationException() = runTest {
        api.onSendReminder = { throw CancellationException("cancelled") }
        try {
            repository.sendReminder(recipientId = "u2", groupId = "g1", amountText = "10,00 zł")
            fail("Expected CancellationException to be rethrown")
        } catch (_: CancellationException) {
            // expected
        }

        api.onSendBulk = { throw CancellationException("cancelled") }
        try {
            repository.sendBulkReminders(listOf(SendBulkReminderItem(recipientId = "u2", groupId = "g1", amountText = "10,00 zł")))
            fail("Expected CancellationException to be rethrown")
        } catch (_: CancellationException) {
            // expected
        }
    }

    private class FakeNotificationApiService : NotificationApiService {
        var onGetNotifications: (String) -> Response<List<NotificationDto>> = { Response.success(emptyList()) }
        var onMarkRead: (String) -> Response<Void> = { Response.success(null) }
        var onMarkAllRead: (String) -> Response<Void> = { Response.success(null) }
        var onSendReminder: (SendReminderRpcRequest) -> Response<String> = { Response.success("id") }
        var onSendBulk: (SendBulkRemindersRpcRequest) -> Response<List<String>> = { Response.success(emptyList()) }

        override suspend fun getNotifications(
            recipientFilter: String,
            select: String,
            order: String,
            limit: Int
        ): Response<List<NotificationDto>> = onGetNotifications(recipientFilter)

        override suspend fun markAsRead(
            idFilter: String,
            request: MarkNotificationReadRequest
        ): Response<Void> = onMarkRead(idFilter)

        override suspend fun markAllAsRead(
            recipientFilter: String,
            isReadFilter: String,
            request: MarkNotificationReadRequest
        ): Response<Void> = onMarkAllRead(recipientFilter)

        override suspend fun sendPaymentReminderRpc(request: SendReminderRpcRequest): Response<String> =
            onSendReminder(request)

        override suspend fun sendBulkPaymentRemindersRpc(request: SendBulkRemindersRpcRequest): Response<List<String>> =
            onSendBulk(request)
    }
}
