package com.example.settlr.data.remote

import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.Headers
import retrofit2.http.PATCH
import retrofit2.http.POST
import retrofit2.http.Query

interface GroupApiService {

    /**
     * Fetches groups the current user belongs to, with embedded group_members.
     * RLS ensures only groups where the user is a member are returned.
     */
    @GET("rest/v1/groups?select=*,group_members(*)")
    suspend fun getGroups(): Response<List<GroupDto>>

    /**
     * Creates a new group.
     * Prefer: return=representation makes PostgREST return the created row.
     */
    @POST("rest/v1/groups")
    @Headers("Prefer: return=representation")
    suspend fun createGroup(
        @Body request: CreateGroupRequest
    ): Response<List<GroupDto>>

    /**
     * Updates an existing group.
     * Prefer: return=representation makes PostgREST return the updated row.
     */
    @PATCH("rest/v1/groups")
    @Headers("Prefer: return=representation")
    suspend fun updateGroup(
        @Query(value = "id", encoded = true) idFilter: String,
        @Body request: UpdateGroupRequest
    ): Response<List<GroupDto>>

    /**
     * Deletes a group by ID via direct REST DELETE.
     * Prefer: return=representation ensures PostgREST returns the deleted row(s)
     * so client can verify deletion actually occurred.
     */
    @DELETE("rest/v1/groups")
    @Headers("Prefer: return=representation")
    suspend fun deleteGroup(
        @Query(value = "id", encoded = true) idFilter: String
    ): Response<List<GroupDto>>

    /**
     * Deletes a group via RPC delete_group (security definer in Supabase).
     */
    @POST("rest/v1/rpc/delete_group")
    suspend fun deleteGroupRpc(
        @Body request: DeleteGroupRpcRequest
    ): Response<Void>

    /**
     * Deletes members associated with a group from public.group_members.
     */
    @DELETE("rest/v1/group_members")
    suspend fun deleteGroupMembers(
        @Query(value = "group_id", encoded = true) groupIdFilter: String
    ): Response<Void>

    /**
     * Removes a specific user from a group (leave group).
     * Filters by both group_id and user_id.
     * Prefer: return=representation to verify the row was actually deleted.
     */
    @DELETE("rest/v1/group_members")
    @Headers("Prefer: return=representation")
    suspend fun leaveGroup(
        @Query(value = "group_id", encoded = true) groupIdFilter: String,
        @Query(value = "user_id", encoded = true) userIdFilter: String
    ): Response<List<GroupMemberDto>>

    /**
     * Adds a member to public.group_members.
     */
    @POST("rest/v1/group_members")
    suspend fun addGroupMember(
        @Body member: AddGroupMemberRequest
    ): Response<Void>
}
