package com.example.settlr.data.remote

import com.google.gson.Gson
import com.google.gson.JsonParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Wire-format and parsing tests for the group DTOs (PostgREST contract). */
class GroupDtosJsonTest {

    private val gson = Gson()

    private fun obj(value: Any) = JsonParser.parseString(gson.toJson(value)).asJsonObject

    // ---------- request wire names ----------

    @Test
    fun createGroupRequest_usesSnakeCaseCreatedBy() {
        val json = obj(CreateGroupRequest(name = "G", createdBy = "u1"))
        assertEquals("u1", json.get("created_by").asString)
        assertFalse(json.has("createdBy"))
    }

    @Test
    fun createGroupRequest_defaults() {
        val request = CreateGroupRequest(name = "G")
        assertEquals("", request.description)
        assertEquals("PLN", request.currency)
        assertNull(request.createdBy)
    }

    @Test
    fun updateGroupRequest_omitsNullFieldsSoPatchIsPartial() {
        val json = obj(UpdateGroupRequest(name = "New"))
        assertEquals(setOf("name"), json.keySet())
    }

    @Test
    fun addGroupMemberRequest_usesSnakeCaseAndDefaultsToOwner() {
        val request = AddGroupMemberRequest(groupId = "g", userId = "u")
        assertEquals("owner", request.role)
        val json = obj(request)
        assertEquals("g", json.get("group_id").asString)
        assertEquals("u", json.get("user_id").asString)
    }

    @Test
    fun rpcRequests_usePrefixedParameterNames() {
        assertEquals("g", obj(DeleteGroupRpcRequest("g")).get("p_group_id").asString)
        assertEquals("g", obj(JoinGroupRpcRequest("g")).get("p_group_id").asString)

        val remove = obj(RemoveGroupMemberRpcRequest("g", "u"))
        assertEquals("g", remove.get("p_group_id").asString)
        assertEquals("u", remove.get("p_user_id").asString)
        assertEquals(setOf("p_group_id", "p_user_id"), remove.keySet())
    }

    // ---------- response parsing ----------

    @Test
    fun groupDto_withEmbeddedMembers_isParsed() {
        val json = """
            {
              "id": "g1",
              "name": "Tatry",
              "description": "Wyjazd",
              "currency": "EUR",
              "created_by": "u1",
              "created_at": "2026-01-01T00:00:00Z",
              "updated_at": "2026-01-02T00:00:00Z",
              "group_members": [
                {"group_id":"g1","user_id":"u1","role":"owner","joined_at":"2026-01-01T00:00:00Z"},
                {"group_id":"g1","user_id":"u2","role":"member","joined_at":null}
              ]
            }
        """.trimIndent()

        val group = gson.fromJson(json, GroupDto::class.java)

        assertEquals("g1", group.id)
        assertEquals("EUR", group.currency)
        assertEquals("u1", group.createdBy)
        assertEquals("2026-01-02T00:00:00Z", group.updatedAt)
        assertEquals(2, group.members?.size)
        assertEquals("owner", group.members?.get(0)?.role)
        assertEquals("u2", group.members?.get(1)?.userId)
        assertNull(group.members?.get(1)?.joinedAt)
    }

    @Test
    fun groupDto_withoutOptionalFields_parsesWithNulls() {
        val group = gson.fromJson("""{"id":"g","name":"N"}""", GroupDto::class.java)
        assertEquals("g", group.id)
        assertEquals("N", group.name)
        assertNull(group.description)
        assertNull(group.currency)
        assertNull(group.createdBy)
        assertNull(group.members)
    }

    @Test
    fun groupDto_emptyMembersArray_isEmptyNotNull() {
        val group = gson.fromJson("""{"id":"g","name":"N","group_members":[]}""", GroupDto::class.java)
        assertTrue(group.members!!.isEmpty())
    }

    @Test
    fun groupList_isParsedFromArray() {
        val groups = gson.fromJson(
            """[{"id":"a","name":"A"},{"id":"b","name":"B"}]""",
            Array<GroupDto>::class.java
        )
        assertEquals(listOf("a", "b"), groups.map { it.id })
    }

    @Test
    fun userSearchResultDto_isParsedWithDisplayNameMapping() {
        val user = gson.fromJson(
            """{"id":"u","username":"kasia","email":"k@settlr.app","display_name":"Kasia K"}""",
            UserSearchResultDto::class.java
        )
        assertEquals("Kasia K", user.displayName)
        assertEquals("Kasia K", user.bestName)
        assertEquals("KK", user.initials)
    }

    // ---------- UserSearchResultDto edge cases ----------

    @Test
    fun userSearchResultDto_whitespaceDisplayName_fallsBackToUsername() {
        val user = UserSearchResultDto(id = "u", displayName = "   ", username = "kasia")
        assertEquals("kasia", user.bestName)
    }

    @Test
    fun userSearchResultDto_blankDisplayNameAndUsername_fallsBackToEmailPrefix() {
        val user = UserSearchResultDto(id = "u", displayName = "", username = "", email = "piotr@settlr.app")
        assertEquals("piotr", user.bestName)
    }

    @Test
    fun userSearchResultDto_blankUsername_detailFallsBackToIdPrefix() {
        val user = UserSearchResultDto(id = "abcdefghijkl", username = "  ")
        assertEquals("abcdefgh", user.detail)
    }

    @Test
    fun userSearchResultDto_shortId_detailIsWholeId() {
        assertEquals("abc", UserSearchResultDto(id = "abc").detail)
    }

    @Test
    fun userSearchResultDto_noNameData_hasFallbackInitials() {
        assertEquals("UŻ", UserSearchResultDto(id = "u").initials) // "Użytkownik"
    }
}
