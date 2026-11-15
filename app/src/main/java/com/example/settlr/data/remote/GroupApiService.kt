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
     * Joins a group via RPC join_group (security definer in Supabase).
     */
    @POST("rest/v1/rpc/join_group")
    suspend fun joinGroupRpc(
        @Body request: JoinGroupRpcRequest
    ): Response<Map<String, Any>?>

    /**
     * Joins a group via RPC join_group_by_code (security definer in Supabase)
     * using a dedicated random invite code (rate-limited server-side).
     */
    @POST("rest/v1/rpc/join_group_by_code")
    suspend fun joinGroupByCodeRpc(
        @Body request: JoinGroupByCodeRpcRequest
    ): Response<JoinGroupByCodeRpcResponse>

    /**
     * Rotates the group's invite code to a new random token (owner-only RPC).
     */
    @POST("rest/v1/rpc/regenerate_group_invite_code")
    suspend fun regenerateGroupInviteCodeRpc(
        @Body request: ManageInviteCodeRpcRequest
    ): Response<ManageInviteCodeRpcResponse>

    /**
     * Revokes the group's invite code so it can no longer be used to join (owner-only RPC).
     */
    @POST("rest/v1/rpc/revoke_group_invite_code")
    suspend fun revokeGroupInviteCodeRpc(
        @Body request: ManageInviteCodeRpcRequest
    ): Response<ManageInviteCodeRpcResponse>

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

    /**
     * Adds an existing user to a group via RPC add_group_member (security definer in Supabase).
     */
    @POST("rest/v1/rpc/add_group_member")
    suspend fun addGroupMemberRpc(
        @Body request: AddGroupMemberRpcRequest
    ): Response<Void>

    /**
     * Updates a member's role in public.group_members.
     */
    @PATCH("rest/v1/group_members")
    @Headers("Prefer: return=representation")
    suspend fun updateGroupMemberRole(
        @Query(value = "group_id", encoded = true) groupIdFilter: String,
        @Query(value = "user_id", encoded = true) userIdFilter: String,
        @Body request: UpdateGroupMemberRoleRequest
    ): Response<List<GroupMemberDto>>

    /**
     * Updates a member's role via RPC update_group_member_role (security definer in Supabase).
     */
    @POST("rest/v1/rpc/update_group_member_role")
    suspend fun updateGroupMemberRoleRpc(
        @Body request: UpdateGroupMemberRoleRpcRequest
    ): Response<Void>

    /**
     * Searches users via RPC search_users (security definer in Supabase, bypasses restrictive RLS on users).
     */
    @POST("rest/v1/rpc/search_users")
    suspend fun searchUsersRpc(
        @Body request: SearchUsersRpcRequest
    ): Response<List<UserSearchResultDto>>

    /**
     * Fetches user profiles by IDs via RPC get_users_by_ids (security definer in Supabase).
     */
    @POST("rest/v1/rpc/get_users_by_ids")
    suspend fun getUsersByIdsRpc(
        @Body request: GetUsersByIdsRpcRequest
    ): Response<List<UserSearchResultDto>>

    /**
     * Fetches a group by ID with its embedded group_members.
     */
    @GET("rest/v1/groups?select=*,group_members(*)")
    suspend fun getGroupById(
        @Query(value = "id", encoded = true) idFilter: String
    ): Response<List<GroupDto>>

    /**
     * Searches users in public.users by username, email or display_name.
     */
    @GET("rest/v1/users")
    suspend fun searchUsers(
        @Query(value = "or", encoded = true) orFilter: String,
        @Query("select") select: String = "id,username,email,display_name",
        @Query("limit") limit: Int = 10
    ): Response<List<UserSearchResultDto>>

    /**
     * Fetches user profiles by a set of user IDs (e.g. id=in.(uuid1,uuid2)).
     */
    @GET("rest/v1/users")
    suspend fun getUsersByIds(
        @Query(value = "id", encoded = true) idFilter: String,
        @Query("select") select: String = "id,username,email,display_name"
    ): Response<List<UserSearchResultDto>>

    /**
     * Removes a member from a group via RPC remove_group_member.
     */
    @POST("rest/v1/rpc/remove_group_member")
    suspend fun removeGroupMemberRpc(
        @Body request: RemoveGroupMemberRpcRequest
    ): Response<Void>
}
