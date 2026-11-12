package com.example.settlr.data.repository

import com.example.settlr.data.remote.JoinGroupByCodeRpcResponse
import com.example.settlr.data.remote.SessionManager
import com.example.settlr.fakes.FakeGroupApiService
import com.example.settlr.fakes.groupDto
import com.example.settlr.fakes.jsonError
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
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
    fun joinGroup_with8CharCode_usesJoinGroupByCodeRpcAndReturnsGroup() = runTest {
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

        val result = repository.joinGroup("3F82A1BC")

        assertTrue(result.isSuccess)
        assertEquals("3F82A1BC", capturedCode)
        val group = result.getOrThrow()
        assertEquals(fullGroupId, group.id)
        assertEquals("Wyjazd w Tatry", group.groupName)
    }

    @Test
    fun joinGroup_with8CharCode_propagatesRpcBusinessError() = runTest {
        api.joinGroupByCode = {
            jsonError(400, """{"message":"Nie znaleziono grupy dla podanego kodu."}""")
        }

        val result = repository.joinGroup("ABCDEF12")

        assertTrue(result.isFailure)
        assertEquals("Nie znaleziono grupy dla podanego kodu.", result.exceptionOrNull()?.message)
    }
}

