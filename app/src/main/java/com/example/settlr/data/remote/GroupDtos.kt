package com.example.settlr.data.remote

import com.google.gson.annotations.SerializedName

/**
 * Request body for creating a new group via POST /rest/v1/groups.
 */
data class CreateGroupRequest(
    val name: String,
    val description: String = "",
    val currency: String = "PLN",
    @SerializedName("created_by")
    val createdBy: String? = null
)

/**
 * Request body for updating an existing group via PATCH /rest/v1/groups.
 */
data class UpdateGroupRequest(
    val name: String? = null,
    val description: String? = null,
    val currency: String? = null
)

/**
 * Request body for adding a member to public.group_members.
 */
data class AddGroupMemberRequest(
    @SerializedName("group_id")
    val groupId: String,
    @SerializedName("user_id")
    val userId: String,
    val role: String = "owner"
)

/**
 * Request body for updating a member's role via PATCH /rest/v1/group_members.
 */
data class UpdateGroupMemberRoleRequest(
    val role: String
)

/**
 * Request body for searching users via RPC POST /rest/v1/rpc/search_users.
 */
data class SearchUsersRpcRequest(
    @SerializedName("p_query")
    val query: String,
    @SerializedName("p_limit")
    val limit: Int = 10
)

/**
 * Request body for fetching user profiles by IDs via RPC POST /rest/v1/rpc/get_users_by_ids.
 */
data class GetUsersByIdsRpcRequest(
    @SerializedName("p_user_ids")
    val userIds: List<String>
)

/**
 * Request body for adding a member via RPC POST /rest/v1/rpc/add_group_member.
 */
data class AddGroupMemberRpcRequest(
    @SerializedName("p_group_id")
    val groupId: String,
    @SerializedName("p_user_id")
    val userId: String,
    @SerializedName("p_role")
    val role: String = "member"
)

/**
 * Request body for updating a member's role via RPC POST /rest/v1/rpc/update_group_member_role.
 */
data class UpdateGroupMemberRoleRpcRequest(
    @SerializedName("p_group_id")
    val groupId: String,
    @SerializedName("p_user_id")
    val userId: String,
    @SerializedName("p_role")
    val role: String
)

/**
 * Request body for deleting a group via RPC POST /rest/v1/rpc/delete_group.
 */
data class DeleteGroupRpcRequest(
    @SerializedName("p_group_id")
    val groupId: String
)

/**
 * Request body for joining a group via RPC POST /rest/v1/rpc/join_group.
 */
data class JoinGroupRpcRequest(
    @SerializedName("p_group_id")
    val groupId: String
)

/**
 * Request body for joining a group by short 8-char invite code (or UUID)
 * via RPC POST /rest/v1/rpc/join_group_by_code.
 */
data class JoinGroupByCodeRpcRequest(
    @SerializedName("p_code")
    val code: String
)

/**
 * Response body returned by RPC POST /rest/v1/rpc/join_group_by_code.
 */
data class JoinGroupByCodeRpcResponse(
    val status: String? = null,
    @SerializedName("group_id")
    val groupId: String? = null,
    @SerializedName("group_name")
    val groupName: String? = null,
    val message: String? = null
)

/**
 * Request body for regenerating or revoking a group's invite code.
 */
data class ManageInviteCodeRpcRequest(
    @SerializedName("p_group_id")
    val groupId: String
)

/**
 * Response body returned by regenerate_group_invite_code / revoke_group_invite_code RPCs.
 */
data class ManageInviteCodeRpcResponse(
    @SerializedName("group_id")
    val groupId: String? = null,
    @SerializedName("invite_code")
    val inviteCode: String? = null
)

/**
 * Request body for removing a member from a group via RPC POST /rest/v1/rpc/remove_group_member.
 */
data class RemoveGroupMemberRpcRequest(
    @SerializedName("p_group_id")
    val groupId: String,
    @SerializedName("p_user_id")
    val userId: String
)

/**
 * DTO representing a row from public.group_members, returned as a nested
 * object when fetching groups with ?select=*,group_members(*).
 */
data class GroupMemberDto(
    @SerializedName("group_id")
    val groupId: String,
    @SerializedName("user_id")
    val userId: String,
    val role: String?,
    @SerializedName("joined_at")
    val joinedAt: String?
)

/**
 * DTO representing a row from public.groups with optional embedded members.
 */
data class GroupDto(
    val id: String,
    val name: String,
    val description: String?,
    val currency: String?,
    @SerializedName("created_by")
    val createdBy: String?,
    @SerializedName("created_at")
    val createdAt: String?,
    @SerializedName("updated_at")
    val updatedAt: String?,
    @SerializedName("invite_code")
    val inviteCode: String? = null,
    @SerializedName("group_members")
    val members: List<GroupMemberDto>? = null
)

/**
 * DTO representing a user profile from public.users for search and invitations.
 */
data class UserSearchResultDto(
    val id: String,
    val username: String? = null,
    val email: String? = null,
    @SerializedName("display_name")
    val displayName: String? = null,
    @SerializedName("avatar_url")
    val avatarUrl: String? = null
) {
    val bestName: String
        get() = displayName?.ifBlank { null }
            ?: username?.ifBlank { null }
            ?: email?.substringBefore("@")
            ?: "Użytkownik"

    val detail: String
        get() = email ?: (if (!username.isNullOrBlank()) "@$username" else id.take(8))

    val initials: String
        get() = extractInitials(bestName)
}
