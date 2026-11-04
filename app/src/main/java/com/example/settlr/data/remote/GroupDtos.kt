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
 * Request body for deleting a group via RPC POST /rest/v1/rpc/delete_group.
 */
data class DeleteGroupRpcRequest(
    @SerializedName("p_group_id")
    val groupId: String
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
    @SerializedName("group_members")
    val members: List<GroupMemberDto>? = null
)
