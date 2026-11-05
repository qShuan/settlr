package com.example.settlr.data.remote

import com.google.gson.Gson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class GroupDtosTest {

    private val gson = Gson()

    @Test
    fun userSearchResultDto_bestName_checksPriority() {
        // Priority 1: displayName
        val u1 = UserSearchResultDto(
            id = "u1",
            displayName = "Kasia Kowalska",
            username = "kasiak",
            email = "kasia@settlr.app"
        )
        assertEquals("Kasia Kowalska", u1.bestName)

        // Priority 2: username
        val u2 = UserSearchResultDto(
            id = "u2",
            displayName = "",
            username = "kasiak",
            email = "kasia@settlr.app"
        )
        assertEquals("kasiak", u2.bestName)

        // Priority 3: email prefix
        val u3 = UserSearchResultDto(
            id = "u3",
            displayName = null,
            username = null,
            email = "piotr@settlr.app"
        )
        assertEquals("piotr", u3.bestName)

        // Fallback
        val u4 = UserSearchResultDto(id = "u4")
        assertEquals("Użytkownik", u4.bestName)
    }

    @Test
    fun userSearchResultDto_detail_prefersEmailOverUsername() {
        val u1 = UserSearchResultDto(id = "u1", email = "kasia@settlr.app", username = "kasiak")
        assertEquals("kasia@settlr.app", u1.detail)

        val u2 = UserSearchResultDto(id = "u2", email = null, username = "kasiak")
        assertEquals("@kasiak", u2.detail)

        val u3 = UserSearchResultDto(id = "1234567890abcdef")
        assertEquals("12345678", u3.detail)
    }

    @Test
    fun userSearchResultDto_initials_usesBestNameInitials() {
        val u1 = UserSearchResultDto(id = "u1", displayName = "Jan Nowak")
        assertEquals("JN", u1.initials)

        val u2 = UserSearchResultDto(id = "u2", username = "tomek")
        assertEquals("TO", u2.initials)
    }

    @Test
    fun createGroupRequest_serializationUsesSnakeCaseForCreatedBy() {
        val req = CreateGroupRequest(
            name = "Wakacje",
            description = "Letni wyjazd",
            currency = "EUR",
            createdBy = "user-123"
        )
        val json = gson.toJson(req)
        val fromJson = gson.fromJson(json, CreateGroupRequest::class.java)
        assertEquals("Wakacje", fromJson.name)
        assertEquals("Letni wyjazd", fromJson.description)
        assertEquals("EUR", fromJson.currency)
        assertEquals("user-123", fromJson.createdBy)
    }

    @Test
    fun updateGroupRequest_allowsPartialUpdates() {
        val req = UpdateGroupRequest(name = "Nowa nazwa", currency = "USD")
        assertNull(req.description)
        assertEquals("Nowa nazwa", req.name)
        assertEquals("USD", req.currency)
    }

    @Test
    fun addGroupMemberRequest_and_deleteGroupRpcRequest_serialization() {
        val addMember = AddGroupMemberRequest(groupId = "g1", userId = "u1", role = "member")
        val addJson = gson.toJson(addMember)
        val addFromJson = gson.fromJson(addJson, AddGroupMemberRequest::class.java)
        assertEquals("g1", addFromJson.groupId)
        assertEquals("u1", addFromJson.userId)
        assertEquals("member", addFromJson.role)

        val delReq = DeleteGroupRpcRequest(groupId = "g-to-delete")
        val delJson = gson.toJson(delReq)
        val delFromJson = gson.fromJson(delJson, DeleteGroupRpcRequest::class.java)
        assertEquals("g-to-delete", delFromJson.groupId)

        val joinReq = JoinGroupRpcRequest(groupId = "g-to-join")
        val joinJson = gson.toJson(joinReq)
        val joinFromJson = gson.fromJson(joinJson, JoinGroupRpcRequest::class.java)
        assertEquals("g-to-join", joinFromJson.groupId)

        val removeReq = RemoveGroupMemberRpcRequest(groupId = "g-1", userId = "u-2")
        val removeJson = gson.toJson(removeReq)
        val removeFromJson = gson.fromJson(removeJson, RemoveGroupMemberRpcRequest::class.java)
        assertEquals("g-1", removeFromJson.groupId)
        assertEquals("u-2", removeFromJson.userId)
    }
}

