package com.example.settlr.data.repository

import com.example.settlr.data.remote.JoinGroupByCodeRpcResponse
import com.example.settlr.data.remote.ManageInviteCodeRpcResponse
import com.example.settlr.data.remote.SessionManager
import com.example.settlr.fakes.FakeGroupApiService
import com.example.settlr.fakes.groupDto
import com.example.settlr.fakes.jsonError
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import retrofit2.Response

class GroupRepositoryJoinTest {

    private lateinit var api: FakeGroupApiService
    private lateinit var repository: GroupRepository

    @Before
    fun setUp() {
        SessionManager.setSession(token = "test-token", userId = "user-123")
        api = FakeGroupApiService()
        repository = GroupRepository(apiService = api)
    }

    @After
    fun tearDown() {
        SessionManager.clear()
    }

    @Test
    fun joinGroup_withRandomInviteCode_usesJoinGroupByCodeRpcAndReturnsGroup() = runTest {
        val fullGroupId = "3f82a1bc-78d1-4bb2-80de-6785123490ab"
        var capturedCode: String? = null

        api.joinGroupByCode = { req ->
            capturedCode = req.code
            Response.success(
                JoinGroupByCodeRpcResponse(
                    status = "joined",
                    groupId = fullGroupId,
                    groupName = "Wyjazd w Tatry"
                )
            )
        }
        api.groupById = { filter ->
            if (filter == "eq.$fullGroupId") {
                Response.success(
                    listOf(groupDto(id = fullGroupId, name = "🏔️ Wyjazd w Tatry", memberIds = listOf("user-1", "user-123")))
                )
            } else {
                Response.success(emptyList())
            }
        }

        val result = repository.joinGroup("k9m2p4q7x8z3")

        assertTrue(result.isSuccess)
        assertEquals("K9M2P4Q7X8Z3", capturedCode)
        val group = result.getOrThrow()
        assertEquals(fullGroupId, group.id)
        assertEquals("Wyjazd w Tatry", group.groupName)
    }

    @Test
    fun joinGroup_withCode_propagatesRateLimitOrRevokedErrorWithoutPrefixFallback() = runTest {
        var groupByIdCalled = false
        api.joinGroupByCode = {
            jsonError(400, """{"message":"Zbyt wiele nieudanych prób dołączenia. Spróbuj ponownie za 15 minut."}""")
        }
        api.groupById = {
            groupByIdCalled = true
            Response.success(emptyList())
        }

        val result = repository.joinGroup("ABCDEF12")

        assertTrue(result.isFailure)
        assertFalse(groupByIdCalled)
        assertEquals("Zbyt wiele nieudanych prób dołączenia. Spróbuj ponownie za 15 minut.", result.exceptionOrNull()?.message)
    }

    @Test
    fun joinGroup_withInvalidStatusFromRpc_returnsFailureWithServerMessage() = runTest {
        var groupByIdCalled = false
        api.joinGroupByCode = {
            Response.success(
                JoinGroupByCodeRpcResponse(
                    status = "invalid",
                    message = "Nieprawidłowy lub unieważniony kod zaproszenia."
                )
            )
        }
        api.groupById = {
            groupByIdCalled = true
            Response.success(emptyList())
        }

        val result = repository.joinGroup("BADCODE1")

        assertTrue(result.isFailure)
        assertFalse(groupByIdCalled)
        assertEquals("Nieprawidłowy lub unieważniony kod zaproszenia.", result.exceptionOrNull()?.message)
    }

    @Test
    fun joinGroup_withInvalidStatusWithoutMessage_returnsDefaultInvalidMessage() = runTest {
        api.joinGroupByCode = {
            Response.success(JoinGroupByCodeRpcResponse(status = "invalid"))
        }

        val result = repository.joinGroup("BADCODE1")

        assertTrue(result.isFailure)
        assertEquals("Nieprawidłowy lub unieważniony kod zaproszenia.", result.exceptionOrNull()?.message)
    }

    @Test
    fun joinGroup_withGroupUuidOrUuidLink_failsWithoutCallingAnyJoinEndpoint() = runTest {
        var joinByCodeCalled = false
        var groupByIdCalled = false
        api.joinGroupByCode = {
            joinByCodeCalled = true
            Response.success(JoinGroupByCodeRpcResponse(status = "invalid"))
        }
        api.groupById = {
            groupByIdCalled = true
            Response.success(emptyList())
        }

        val inputs = listOf(
            "3f82a1bc-78d1-4bb2-80de-6785123490ab",
            "https://settlr.app/join/3f82a1bc-78d1-4bb2-80de-6785123490ab",
            "settlr://join/3f82a1bc78d14bb280de6785123490ab",
            "3f82a1bc78d14bb280de6785123490ab"
        )

        for (input in inputs) {
            val result = repository.joinGroup(input)
            assertTrue("Expected failure for UUID input: $input", result.isFailure)
        }

        assertFalse(joinByCodeCalled)
        assertFalse(groupByIdCalled)
    }

    @Test
    fun joinGroup_withInviteUrl_stripsPrefixAndCallsJoinGroupByCodeRpc() = runTest {
        val fullGroupId = "3f82a1bc-78d1-4bb2-80de-6785123490ab"
        var capturedCode: String? = null
        api.joinGroupByCode = { req ->
            capturedCode = req.code
            Response.success(
                JoinGroupByCodeRpcResponse(
                    status = "joined",
                    groupId = fullGroupId,
                    groupName = "Tatry"
                )
            )
        }

        val result = repository.joinGroup("https://settlr.app/join/k9m2p4q7x8z3")

        assertTrue(result.isSuccess)
        assertEquals("K9M2P4Q7X8Z3", capturedCode)
    }

    @Test
    fun regenerateInviteCode_returnsNewUppercaseCode() = runTest {
        api.onRegenerateInviteCode = { req ->
            assertEquals("g1", req.groupId)
            Response.success(ManageInviteCodeRpcResponse(groupId = "g1", inviteCode = "x7y8z9a2b3c4"))
        }

        val result = repository.regenerateInviteCode("g1")

        assertTrue(result.isSuccess)
        assertEquals("X7Y8Z9A2B3C4", result.getOrThrow())
    }

    @Test
    fun revokeInviteCode_succeedsOnValidResponse() = runTest {
        api.onRevokeInviteCode = { req ->
            assertEquals("g1", req.groupId)
            Response.success(ManageInviteCodeRpcResponse(groupId = "g1", inviteCode = null))
        }

        val result = repository.revokeInviteCode("g1")

        assertTrue(result.isSuccess)
    }
}

