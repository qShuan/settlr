package com.example.settlr.data.repository

import com.example.settlr.data.remote.GroupMemberDto
import com.example.settlr.data.remote.SessionManager
import com.example.settlr.data.remote.UserSearchResultDto
import com.example.settlr.fakes.FakeGroupApiService
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import retrofit2.Response

class GroupRepositoryMemberTest {

    private lateinit var api: FakeGroupApiService
    private lateinit var repository: GroupRepository

    @Before
    fun setUp() {
        SessionManager.setSession(token = "test-token", userId = "owner-1")
        api = FakeGroupApiService()
        repository = GroupRepository(apiService = api)
    }

    @After
    fun tearDown() {
        SessionManager.clear()
    }

    @Test
    fun updateMemberRole_updatesToViewerWhenAuthorized() = runTest {
        var capturedRole: String? = null
        api.updateMemberRole = { groupFilter, userFilter, req ->
            assertEquals("eq.g1", groupFilter)
            assertEquals("eq.u2", userFilter)
            capturedRole = req.role
            Response.success(
                listOf(GroupMemberDto(groupId = "g1", userId = "u2", role = req.role, joinedAt = "2026-11-12T10:00:00Z"))
            )
        }

        val result = repository.updateMemberRole("g1", "u2", "viewer")

        assertTrue(result.isSuccess)
        assertEquals("viewer", capturedRole)
    }

    @Test
    fun updateMemberRole_updatesToOwnerWhenAuthorized() = runTest {
        var capturedRole: String? = null
        api.onUpdateGroupMemberRoleRpc = { req ->
            assertEquals("g1", req.groupId)
            assertEquals("u2", req.userId)
            capturedRole = req.role
            Response.success(null)
        }

        val result = repository.updateMemberRole("g1", "u2", "owner")

        assertTrue(result.isSuccess)
        assertEquals("owner", capturedRole)
    }

    @Test
    fun updateMemberRole_rejectsInvalidRole() = runTest {
        val result = repository.updateMemberRole("g1", "u2", "superadmin")
        assertTrue(result.isFailure)
    }

    @Test
    fun searchUsers_usesRpcWhenAvailable() = runTest {
        api.onSearchUsersRpc = { req ->
            assertEquals("kasia", req.query)
            assertEquals(10, req.limit)
            Response.success(
                listOf(
                    UserSearchResultDto(
                        id = "u-kasia",
                        username = "kasia",
                        email = "kasia@example.com",
                        displayName = "Kasia M."
                    )
                )
            )
        }

        val result = repository.searchUsers("  kasia  ")
        assertTrue(result.isSuccess)
        assertEquals(1, result.getOrThrow().size)
        assertEquals("u-kasia", result.getOrThrow().first().id)
    }

    @Test
    fun addMemberToGroup_usesRpcWhenAvailable() = runTest {
        var called = false
        api.onAddGroupMemberRpc = { req ->
            called = true
            assertEquals("g1", req.groupId)
            assertEquals("u2", req.userId)
            assertEquals("member", req.role)
            Response.success(null)
        }

        val result = repository.addMemberToGroup("g1", "u2", "member")
        assertTrue(result.isSuccess)
        assertTrue(called)
    }

    @Test
    fun getUsersByIdsMap_usesRpcWhenAvailable() = runTest {
        api.onGetUsersByIdsRpc = { req ->
            assertEquals(listOf("u1", "u2"), req.userIds)
            Response.success(
                listOf(
                    UserSearchResultDto("u1", "kasia", "kasia@test.pl", "Kasia M."),
                    UserSearchResultDto("u2", "tomek", "tomek@test.pl", "Tomek K.")
                )
            )
        }

        val map = repository.getUsersByIdsMap(listOf("u1", "u2", "u1"))
        assertEquals(2, map.size)
        assertEquals("Kasia M.", map["u1"]?.bestName)
        assertEquals("tomek@test.pl", map["u2"]?.email)
    }
}

