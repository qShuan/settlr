package com.example.settlr.data.repository

import com.example.settlr.data.model.GroupDashboardState
import com.example.settlr.data.model.GroupMemberItem
import com.example.settlr.data.remote.AddGroupMemberRequest
import com.example.settlr.data.remote.AddGroupMemberRpcRequest
import com.example.settlr.data.remote.ApiClient
import com.example.settlr.data.remote.CreateGroupRequest
import com.example.settlr.data.remote.DeleteGroupRpcRequest
import com.example.settlr.data.remote.GroupApiService
import com.example.settlr.data.remote.GroupDto
import com.example.settlr.data.remote.GetUsersByIdsRpcRequest
import com.example.settlr.data.remote.JoinGroupByCodeRpcRequest
import com.example.settlr.data.remote.JoinGroupRpcRequest
import com.example.settlr.data.remote.ManageInviteCodeRpcRequest
import com.example.settlr.data.remote.RemoveGroupMemberRpcRequest
import com.example.settlr.data.remote.SearchUsersRpcRequest
import com.example.settlr.data.remote.SessionManager
import com.example.settlr.data.remote.UpdateGroupMemberRoleRequest
import com.example.settlr.data.remote.UpdateGroupMemberRoleRpcRequest
import com.example.settlr.data.remote.UpdateGroupRequest
import com.example.settlr.data.remote.UserSearchResultDto
import com.google.gson.JsonParser

/**
 * Repository that bridges the Supabase group API with the UI models.
 */
class GroupRepository(
    private val apiService: GroupApiService = ApiClient.groupApiService
) {

    /**
     * Fetches all groups the current user belongs to from Supabase.
     * @return a [Result] wrapping the list of [GroupDashboardState] or an error.
     */
    suspend fun getGroups(): Result<List<GroupDashboardState>> {
        return try {
            val response = apiService.getGroups()
            if (response.isSuccessful) {
                val dtos = response.body() ?: emptyList()
                val groups = dtos.map { it.toGroupDashboardState() }
                Result.success(groups)
            } else {
                val errorMsg = response.errorBody()?.string() ?: "Błąd pobierania grup (kod ${response.code()})"
                Result.failure(Exception(formatErrorMessage(errorMsg)))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Creates a new group in Supabase.
     * Also ensures the creator is recorded in group_members if not handled by a DB trigger.
     * @return a [Result] wrapping the created [GroupDashboardState] or an error.
     */
    suspend fun createGroup(request: CreateGroupRequest): Result<GroupDashboardState> {
        return try {
            val response = apiService.createGroup(request)
            if (response.isSuccessful) {
                val dtos = response.body()
                if (!dtos.isNullOrEmpty()) {
                    val createdGroup = dtos.first()
                    val userId = request.createdBy ?: SessionManager.currentUserId
                    if (userId != null) {
                        try {
                            apiService.addGroupMember(
                                AddGroupMemberRequest(
                                    groupId = createdGroup.id,
                                    userId = userId,
                                    role = "owner"
                                )
                            )
                        } catch (_: Exception) {
                            // Ignored if already handled by DB trigger or duplicate key
                        }
                    }
                    Result.success(createdGroup.toGroupDashboardState())
                } else {
                    Result.failure(Exception("Serwer nie zwrócił utworzonej grupy"))
                }
            } else {
                val errorMsg = response.errorBody()?.string() ?: "Błąd tworzenia grupy (kod ${response.code()})"
                Result.failure(Exception(formatErrorMessage(errorMsg)))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Updates an existing group in Supabase.
     * @return a [Result] wrapping the updated [GroupDashboardState] or an error.
     */
    suspend fun updateGroup(
        groupId: String,
        name: String,
        currency: String,
        description: String? = null
    ): Result<GroupDashboardState> {
        return try {
            val response = apiService.updateGroup(
                idFilter = "eq.$groupId",
                request = UpdateGroupRequest(
                    name = name,
                    currency = currency,
                    description = description
                )
            )
            if (response.isSuccessful) {
                val dtos = response.body()
                if (!dtos.isNullOrEmpty()) {
                    Result.success(dtos.first().toGroupDashboardState())
                } else {
                    val (emoji, cleanName) = extractEmojiAndName(name)
                    Result.success(
                        GroupDashboardState(
                            id = groupId,
                            groupName = cleanName,
                            emoji = emoji,
                            currency = currency,
                            description = description ?: ""
                        )
                    )
                }
            } else {
                val errorMsg = response.errorBody()?.string() ?: "Błąd aktualizacji grupy (kod ${response.code()})"
                Result.failure(Exception(formatErrorMessage(errorMsg)))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Deletes a group in Supabase by ID.
     *
     * 1. Attempts RPC `delete_group` first (security definer function in Supabase).
     * 2. If RPC is not available, attempts direct REST DELETE on groups table.
     * 3. Checks deleted rows count (Prefer: return=representation) so that RLS failures
     *    are never reported as false positive successes.
     */
    suspend fun deleteGroup(groupId: String): Result<Unit> {
        return try {
            // 1. Try RPC delete_group first (cleans up members + group in a single transaction)
            try {
                val rpcResponse = apiService.deleteGroupRpc(DeleteGroupRpcRequest(groupId))
                if (rpcResponse.isSuccessful) {
                    return Result.success(Unit)
                }
                // If RPC failed with an authorization or business error (not 404), report it
                if (rpcResponse.code() != 404) {
                    val rpcError = rpcResponse.errorBody()?.string() ?: ""
                    if (rpcError.isNotBlank()) {
                        return Result.failure(Exception(formatErrorMessage(rpcError)))
                    }
                }
            } catch (_: Exception) {
                // If RPC endpoint is not defined on Supabase, fallback to REST
            }

            // 2. Direct REST delete on groups
            val directResponse = apiService.deleteGroup(idFilter = "eq.$groupId")
            if (directResponse.isSuccessful) {
                val deleted = directResponse.body()
                if (!deleted.isNullOrEmpty()) {
                    // Group row was actually deleted from Supabase
                    return Result.success(Unit)
                }
            } else {
                val errorBody = directResponse.errorBody()?.string() ?: ""
                val isFkError = errorBody.contains("23503")
                if (!isFkError) {
                    return Result.failure(Exception(formatErrorMessage(errorBody.ifBlank {
                        "Błąd usuwania grupy (kod ${directResponse.code()})"
                    })))
                }
            }

            // 3. If direct delete hit FK 23503 or returned empty, try deleting members first, then group
            try {
                apiService.deleteGroupMembers(groupIdFilter = "eq.$groupId")
            } catch (_: Exception) {
                // Ignore if members were already deleted
            }

            val retryResponse = apiService.deleteGroup(idFilter = "eq.$groupId")
            if (retryResponse.isSuccessful) {
                val deletedRows = retryResponse.body()
                if (!deletedRows.isNullOrEmpty()) {
                    return Result.success(Unit)
                }
                // If 0 rows were deleted, RLS blocked it because user is no longer a member
                return Result.failure(
                    Exception("Baza danych Supabase zablokowała usunięcie grupy.")
                )
            }

            val retryError = retryResponse.errorBody()?.string() ?: "Błąd usuwania grupy (kod ${retryResponse.code()})"
            Result.failure(Exception(formatErrorMessage(retryError)))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Removes the current user from a group (leave group).
     * Filters by group_id and current user_id.
     * Only succeeds if Supabase confirms the deletion of the membership row.
     */
    suspend fun leaveGroup(groupId: String): Result<Unit> {
        val userId = SessionManager.currentUserId
            ?: return Result.failure(Exception("Brak aktywnej sesji użytkownika"))

        return try {
            val response = apiService.leaveGroup(
                groupIdFilter = "eq.$groupId",
                userIdFilter = "eq.$userId"
            )
            if (response.isSuccessful) {
                val deletedRows = response.body()
                if (!deletedRows.isNullOrEmpty()) {
                    Result.success(Unit)
                } else {
                    Result.failure(Exception("Nie znaleziono Twojego członkostwa w tej grupie lub zostało już usunięte"))
                }
            } else {
                val errorMsg = response.errorBody()?.string() ?: "Błąd opuszczania grupy (kod ${response.code()})"
                Result.failure(Exception(formatErrorMessage(errorMsg)))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private val uuidRegex = Regex("(?i)[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}")
    private val rawHex32Regex = Regex("(?i)^[0-9a-f]{32}$")
    private val inviteCodeRegex = Regex("(?i)^[0-9a-z]{8,32}$")

    /**
     * Adds the current user to a group via invite code, link, or ID.
     */
    suspend fun joinGroup(groupIdOrLink: String): Result<GroupDashboardState> {
        val userId = SessionManager.currentUserId
            ?: return Result.failure(Exception("Brak aktywnej sesji użytkownika"))

        val cleanInput = groupIdOrLink.trim()
            .removePrefix("https://")
            .removePrefix("http://")
            .removePrefix("settlr://join/")
            .removePrefix("settlr.app/join/")
            .trim()

        if (cleanInput.isBlank()) {
            return Result.failure(Exception("Nieprawidłowy kod grupy"))
        }

        return try {
            // 1. Extract standard 36-char hyphenated UUID from input or URL
            val matchedUuid = uuidRegex.find(groupIdOrLink)?.value
                ?: uuidRegex.find(cleanInput)?.value

            // 1a. Dedicated invite code: call rate-limited join_group_by_code RPC (no UUID prefix lookup)
            if (matchedUuid == null && !rawHex32Regex.matches(cleanInput) && inviteCodeRegex.matches(cleanInput)) {
                val codeRpcResponse = apiService.joinGroupByCodeRpc(
                    JoinGroupByCodeRpcRequest(code = cleanInput.uppercase())
                )

                if (codeRpcResponse.isSuccessful) {
                    val rpcBody = codeRpcResponse.body()
                    when (rpcBody?.status?.lowercase()) {
                        "invalid" -> {
                            val message = rpcBody.message?.takeIf { it.isNotBlank() }
                                ?: "Nieprawidłowy lub unieważniony kod zaproszenia."
                            return Result.failure(Exception(message))
                        }
                        "rate_limited" -> {
                            val message = rpcBody.message?.takeIf { it.isNotBlank() }
                                ?: "Zbyt wiele nieudanych prób dołączenia. Spróbuj ponownie za 15 minut."
                            return Result.failure(Exception(message))
                        }
                    }
                    val joinedGroupId = rpcBody?.groupId?.takeIf { uuidRegex.matches(it) }
                    if (joinedGroupId != null) {
                        val groupResp = try { apiService.getGroupById("eq.$joinedGroupId") } catch (_: Exception) { null }
                        if (groupResp != null && groupResp.isSuccessful && !groupResp.body().isNullOrEmpty()) {
                            return Result.success(groupResp.body()!!.first().toGroupDashboardState())
                        }
                        val fallbackName = rpcBody.groupName?.takeIf { it.isNotBlank() } ?: "Dołączono do grupy"
                        return Result.success(GroupDashboardState(id = joinedGroupId, groupName = fallbackName))
                    }
                    return Result.failure(Exception("Nieprawidłowa odpowiedź serwera podczas dołączania do grupy"))
                } else {
                    val rpcError = codeRpcResponse.errorBody()?.string().orEmpty()
                    val message = if (rpcError.isNotBlank()) {
                        formatErrorMessage(rpcError)
                    } else {
                        "Nieprawidłowy lub unieważniony kod zaproszenia"
                    }
                    return Result.failure(Exception(message))
                }
            }

            val resolvedGroupId: String? = when {
                matchedUuid != null -> matchedUuid.lowercase()
                rawHex32Regex.matches(cleanInput) -> {
                    "${cleanInput.substring(0, 8)}-${cleanInput.substring(8, 12)}-${cleanInput.substring(12, 16)}-${cleanInput.substring(16, 20)}-${cleanInput.substring(20)}".lowercase()
                }
                else -> null
            }

            if (resolvedGroupId == null || !uuidRegex.matches(resolvedGroupId)) {
                return Result.failure(Exception("Nieprawidłowy kod QR lub link do grupy"))
            }

            // 1. First try secure RPC join_group (security definer, avoids RLS blocks)
            val rpcResponse = try {
                apiService.joinGroupRpc(JoinGroupRpcRequest(groupId = resolvedGroupId))
            } catch (_: Exception) {
                null
            }

            val isRpcSuccess = rpcResponse != null && rpcResponse.isSuccessful

            // 2. If RPC not available (e.g. 404), fall back to direct REST addGroupMember
            if (!isRpcSuccess) {
                // If RPC failed with business exception (not missing function), report error
                if (rpcResponse != null && rpcResponse.code() != 404) {
                    val rpcError = rpcResponse.errorBody()?.string().orEmpty()
                    if (rpcError.isNotBlank() && !rpcError.contains("function public.join_group", ignoreCase = true)) {
                        return Result.failure(Exception(formatErrorMessage(rpcError)))
                    }
                }

                val restResponse = apiService.addGroupMember(
                    AddGroupMemberRequest(
                        groupId = resolvedGroupId,
                        userId = userId,
                        role = "member"
                    )
                )

                if (!restResponse.isSuccessful && restResponse.code() != 409) {
                    val errorMsg = restResponse.errorBody()?.string() ?: "Błąd dołączania do grupy (kod ${restResponse.code()})"
                    return Result.failure(Exception(formatErrorMessage(errorMsg)))
                }
            }

            val groupResp = try { apiService.getGroupById("eq.$resolvedGroupId") } catch (_: Exception) { null }
            if (groupResp != null && groupResp.isSuccessful && !groupResp.body().isNullOrEmpty()) {
                Result.success(groupResp.body()!!.first().toGroupDashboardState())
            } else {
                Result.success(GroupDashboardState(id = resolvedGroupId, groupName = "Dołączono do grupy"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Generates a new random invite code for the group (owner-only RPC), invalidating the previous code.
     */
    suspend fun regenerateInviteCode(groupId: String): Result<String> {
        return try {
            val response = apiService.regenerateGroupInviteCodeRpc(
                ManageInviteCodeRpcRequest(groupId = groupId)
            )
            if (response.isSuccessful) {
                val newCode = response.body()?.inviteCode?.trim()?.uppercase()
                if (!newCode.isNullOrBlank()) {
                    Result.success(newCode)
                } else {
                    Result.failure(Exception("Serwer nie zwrócił nowego kodu zaproszenia"))
                }
            } else {
                val errorMsg = response.errorBody()?.string() ?: "Nie udało się zmienić kodu zaproszenia"
                Result.failure(Exception(formatErrorMessage(errorMsg)))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Revokes the group's invite code (owner-only RPC) so nobody can join with it.
     */
    suspend fun revokeInviteCode(groupId: String): Result<Unit> {
        return try {
            val response = apiService.revokeGroupInviteCodeRpc(
                ManageInviteCodeRpcRequest(groupId = groupId)
            )
            if (response.isSuccessful) {
                Result.success(Unit)
            } else {
                val errorMsg = response.errorBody()?.string() ?: "Nie udało się unieważnić kodu zaproszenia"
                Result.failure(Exception(formatErrorMessage(errorMsg)))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Searches users in Supabase public.users by username, email or display_name.
     * Prefers the security-definer `search_users` RPC so RLS on `public.users` does not hide non-group users.
     */
    suspend fun searchUsers(query: String, limit: Int = 10): Result<List<UserSearchResultDto>> {
        val clean = query.trim()
        if (clean.length < 2) return Result.success(emptyList())
        return try {
            val rpcResponse = try {
                apiService.searchUsersRpc(SearchUsersRpcRequest(query = clean, limit = limit))
            } catch (_: Exception) {
                null
            }
            if (rpcResponse != null && rpcResponse.isSuccessful) {
                return Result.success(rpcResponse.body() ?: emptyList())
            }
            if (rpcResponse != null && rpcResponse.code() != 404) {
                val rpcError = rpcResponse.errorBody()?.string().orEmpty()
                if (rpcError.isNotBlank() && !rpcError.contains("function public.search_users", ignoreCase = true)) {
                    return Result.failure(Exception(formatErrorMessage(rpcError)))
                }
            }

            // Sanitize wildcard/filter-operator characters in fallback REST filter and only match email exactly
            val sanitized = clean
                .replace("\\", "\\\\")
                .replace("%", "\\%")
                .replace("_", "\\_")
                .replace("*", "")
                .replace(",", "")
                .replace("(", "")
                .replace(")", "")
                .replace(" ", "%20")
            val filter = "(username.ilike.*$sanitized*,display_name.ilike.*$sanitized*,email.eq.${clean.replace(",", "").replace(")", "")})"
            val response = apiService.searchUsers(orFilter = filter, limit = limit)
            if (response.isSuccessful) {
                Result.success(response.body() ?: emptyList())
            } else {
                val errorMsg = response.errorBody()?.string() ?: "Błąd wyszukiwania (kod ${response.code()})"
                Result.failure(Exception(formatErrorMessage(errorMsg)))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Fetches user IDs of all members currently belonging to the group.
     */
    suspend fun getGroupMemberUserIds(groupId: String): Result<List<String>> {
        return try {
            val response = apiService.getGroupById("eq.$groupId")
            if (response.isSuccessful) {
                val group = response.body()?.firstOrNull()
                val ids = group?.members?.map { it.userId } ?: emptyList()
                Result.success(ids)
            } else {
                Result.success(emptyList())
            }
        } catch (e: Exception) {
            Result.success(emptyList())
        }
    }

    /**
     * Resolves display names for the given user ids from public.users.
     * Best effort: returns only the names that could be fetched (empty map on any error).
     */
    suspend fun getUserDisplayNames(userIds: Collection<String>): Map<String, String> {
        return getUsersByIdsMap(userIds).mapValues { it.value.bestName }
    }

    /**
     * Fetches user profile DTOs indexed by user id from public.users.
     * Best effort: returns an empty map on any network or API error.
     */
    suspend fun getUsersByIdsMap(userIds: Collection<String>): Map<String, UserSearchResultDto> {
        val ids = userIds.distinct().filter { it.isNotBlank() }
        if (ids.isEmpty()) return emptyMap()
        return try {
            val rpcResponse = try {
                apiService.getUsersByIdsRpc(GetUsersByIdsRpcRequest(userIds = ids))
            } catch (_: Exception) {
                null
            }
            if (rpcResponse != null && rpcResponse.isSuccessful) {
                return rpcResponse.body().orEmpty().associateBy { it.id }
            }

            val response = apiService.getUsersByIds("in.(${ids.joinToString(",")})")
            if (response.isSuccessful) {
                response.body().orEmpty().associateBy { it.id }
            } else {
                emptyMap()
            }
        } catch (_: Exception) {
            emptyMap()
        }
    }

    /**
     * Adds an existing user to public.group_members.
     * Prefers the security-definer `add_group_member` RPC to avoid RLS blocks when adding another user.
     */
    suspend fun addMemberToGroup(
        groupId: String,
        userId: String,
        role: String = "member"
    ): Result<Unit> {
        return try {
            val rpcResponse = try {
                apiService.addGroupMemberRpc(
                    AddGroupMemberRpcRequest(groupId = groupId, userId = userId, role = role)
                )
            } catch (_: Exception) {
                null
            }
            if (rpcResponse != null && rpcResponse.isSuccessful) {
                return Result.success(Unit)
            }
            if (rpcResponse != null && rpcResponse.code() != 404) {
                val rpcError = rpcResponse.errorBody()?.string().orEmpty()
                if (rpcError.isNotBlank() && !rpcError.contains("function public.add_group_member", ignoreCase = true)) {
                    return Result.failure(Exception(formatErrorMessage(rpcError)))
                }
            }

            val response = apiService.addGroupMember(
                AddGroupMemberRequest(
                    groupId = groupId,
                    userId = userId,
                    role = role
                )
            )
            if (response.isSuccessful || response.code() == 409) {
                Result.success(Unit)
            } else {
                val errorMsg = response.errorBody()?.string() ?: "Błąd dodawania użytkownika (kod ${response.code()})"
                Result.failure(Exception(formatErrorMessage(errorMsg)))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Fetches all members of a group with their user profiles (names, emails, initials, roles).
     */
    suspend fun getGroupMembersDetailed(groupId: String): Result<List<GroupMemberItem>> {
        return try {
            val response = apiService.getGroupById("eq.$groupId")
            if (!response.isSuccessful) {
                return Result.failure(Exception("Nie udało się pobrać uczestników grupy"))
            }
            val groupDto = response.body()?.firstOrNull()
                ?: return Result.failure(Exception("Grupa nie istnieje"))

            val memberDtos = groupDto.members ?: emptyList()
            val currentUserId = SessionManager.currentUserId
            val isCurrentOwner = groupDto.createdBy == currentUserId ||
                    memberDtos.any { it.userId == currentUserId && it.role == "owner" }

            val userIds = (memberDtos.map { it.userId } + listOfNotNull(groupDto.createdBy)).distinct()

            // Fetch user profile details for each member from public.users
            val profilesMap = mutableMapOf<String, UserSearchResultDto>()
            if (userIds.isNotEmpty()) {
                try {
                    val filter = "in.(${userIds.joinToString(",")})"
                    val usersResp = apiService.getUsersByIds(filter)
                    if (usersResp.isSuccessful) {
                        usersResp.body()?.forEach { user ->
                            profilesMap[user.id] = user
                        }
                    }
                } catch (_: Exception) {
                    // Fallback to defaults if users query fails
                }
            }

            val resultList = mutableListOf<GroupMemberItem>()

            if (memberDtos.isNotEmpty()) {
                memberDtos.forEach { member ->
                    val profile = profilesMap[member.userId]
                    val isYou = member.userId == currentUserId
                    val isOwner = member.role == "owner" || member.userId == groupDto.createdBy
                    val name = if (isYou) "Ty" else (profile?.bestName ?: "Użytkownik ${member.userId.take(6)}")
                    val detail = if (isYou) {
                        if (isOwner) "Administrator (Ty)" else "Członek grupy (Ty)"
                    } else {
                        profile?.detail ?: (if (isOwner) "Administrator" else "Członek grupy")
                    }
                    val initials = profile?.initials ?: (if (isYou) "TY" else "U")
                    val isCreator = member.userId == groupDto.createdBy
                    val canRemove = isCurrentOwner && !isYou && !isOwner
                    val canEditRole = isCurrentOwner && !isYou && !isCreator

                    resultList.add(
                        GroupMemberItem(
                            userId = member.userId,
                            name = name,
                            detail = detail,
                            initials = initials,
                            role = if (isOwner) "owner" else (member.role ?: "member"),
                            isCurrentUser = isYou,
                            canRemove = canRemove,
                            canEditRole = canEditRole,
                            joinedAt = member.joinedAt
                        )
                    )
                }
            } else if (groupDto.createdBy != null) {
                val isYou = groupDto.createdBy == currentUserId
                val profile = profilesMap[groupDto.createdBy]
                resultList.add(
                    GroupMemberItem(
                        userId = groupDto.createdBy,
                        name = if (isYou) "Ty" else (profile?.bestName ?: "Właściciel"),
                        detail = "Administrator grupy",
                        initials = profile?.initials ?: "WZ",
                        role = "owner",
                        isCurrentUser = isYou,
                        canRemove = false,
                        canEditRole = false,
                        joinedAt = groupDto.createdAt
                    )
                )
            }

            // Sort: current user first, then owners, then by name
            val sorted = resultList.sortedWith(
                compareByDescending<GroupMemberItem> { it.isCurrentUser }
                    .thenByDescending { it.role == "owner" }
                    .thenBy { it.name }
            )

            Result.success(sorted)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Removes / kicks a member from the group.
     */
    suspend fun removeMemberFromGroup(groupId: String, userId: String): Result<Unit> {
        return try {
            // 1. Try RPC remove_group_member first
            try {
                val rpcResponse = apiService.removeGroupMemberRpc(RemoveGroupMemberRpcRequest(groupId, userId))
                if (rpcResponse.isSuccessful) {
                    return Result.success(Unit)
                }
            } catch (_: Exception) {
                // Fallback to direct DELETE
            }

            // 2. Direct REST delete on group_members
            val response = apiService.leaveGroup(
                groupIdFilter = "eq.$groupId",
                userIdFilter = "eq.$userId"
            )
            if (response.isSuccessful) {
                Result.success(Unit)
            } else {
                val errorMsg = response.errorBody()?.string() ?: "Błąd usuwania członka (kod ${response.code()})"
                Result.failure(Exception(formatErrorMessage(errorMsg)))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Updates a member's role in the group (`owner`, `member`, or `viewer`).
     * Prefers the security-definer `update_group_member_role` RPC to avoid RLS blocks.
     */
    suspend fun updateMemberRole(groupId: String, userId: String, role: String): Result<Unit> {
        val normalizedRole = role.trim().lowercase()
        if (normalizedRole !in setOf("owner", "member", "viewer")) {
            return Result.failure(Exception("Nieprawidłowa rola uczestnika"))
        }
        return try {
            val rpcResponse = try {
                apiService.updateGroupMemberRoleRpc(
                    UpdateGroupMemberRoleRpcRequest(groupId = groupId, userId = userId, role = normalizedRole)
                )
            } catch (_: Exception) {
                null
            }
            if (rpcResponse != null && rpcResponse.isSuccessful) {
                return Result.success(Unit)
            }
            if (rpcResponse != null && rpcResponse.code() != 404) {
                val rpcError = rpcResponse.errorBody()?.string().orEmpty()
                if (rpcError.isNotBlank() && !rpcError.contains("function public.update_group_member_role", ignoreCase = true)) {
                    return Result.failure(Exception(formatErrorMessage(rpcError)))
                }
            }

            val response = apiService.updateGroupMemberRole(
                groupIdFilter = "eq.$groupId",
                userIdFilter = "eq.$userId",
                request = UpdateGroupMemberRoleRequest(role = normalizedRole)
            )
            if (response.isSuccessful) {
                val updated = response.body().orEmpty()
                if (updated.isNotEmpty()) {
                    Result.success(Unit)
                } else {
                    Result.failure(Exception("Brak uprawnień do zmiany roli tego uczestnika"))
                }
            } else {
                val errorMsg = response.errorBody()?.string() ?: "Błąd zmiany roli (kod ${response.code()})"
                Result.failure(Exception(formatErrorMessage(errorMsg)))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}

/**
 * Parses raw JSON error responses from PostgREST/Supabase to extract friendly messages.
 */
private fun formatErrorMessage(raw: String): String {
    return try {
        val json = JsonParser.parseString(raw).asJsonObject
        if (json.has("code") && json.get("code").asString == "23503") {
            "Nie można usunąć grupy, ponieważ istnieją powiązane z nią rekordy (np. członkowie)."
        } else if (json.has("message")) {
            val msg = json.get("message").asString
            when {
                msg.contains("row-level security", ignoreCase = true) ->
                    "Brak uprawnień RLS w Supabase do dołączenia do grupy. Uruchom skrypt 'supabase/join_group.sql' w panelu Supabase."
                msg.contains("invalid input syntax for type uuid", ignoreCase = true) ->
                    "Nieprawidłowy format kodu QR lub identyfikatora grupy."
                else -> msg
            }
        } else {
            raw
        }
    } catch (_: Exception) {
        if (raw.contains("row-level security", ignoreCase = true)) {
            "Brak uprawnień RLS w Supabase do dołączenia do grupy. Uruchom skrypt 'supabase/join_group.sql' w panelu Supabase."
        } else {
            raw
        }
    }
}

/**
 * Maps a [GroupDto] from the API to a [GroupDashboardState] used by the UI.
 */
fun GroupDto.toGroupDashboardState(): GroupDashboardState {
    val (extractedEmoji, cleanName) = extractEmojiAndName(name)
    val userIds = members?.map { it.userId } ?: listOfNotNull(createdBy)
    val currentUserId = SessionManager.currentUserId
    val resolvedRole = when {
        currentUserId != null && currentUserId == createdBy -> "owner"
        currentUserId != null -> members?.firstOrNull { it.userId == currentUserId }?.role?.lowercase() ?: "member"
        else -> "member"
    }

    return GroupDashboardState(
        id = id,
        groupName = cleanName,
        description = description ?: "",
        emoji = extractedEmoji,
        currency = currency ?: "PLN",
        memberCount = (members?.size ?: 1).coerceAtLeast(1),
        isActive = true,
        userBalance = 0.0,
        totalGroupExpenses = 0.0,
        userContributions = 0.0,
        balances = emptyList(),
        expenses = emptyList(),
        memberUserIds = userIds,
        createdBy = createdBy,
        rawInviteCode = inviteCode,
        currentUserRole = resolvedRole
    )
}

/**
 * Extracts a leading emoji from a group name string.
 * If the name starts with an emoji (e.g. "🏔️ Mountain Trip"), the emoji is
 * separated from the rest of the name. Otherwise, a default emoji is returned.
 */
private fun extractEmojiAndName(raw: String): Pair<String, String> {
    val trimmed = raw.trim()
    if (trimmed.isEmpty()) return Pair("👥", raw)

    var idx = 0
    val len = trimmed.length
    while (idx < len) {
        val cp = Character.codePointAt(trimmed, idx)
        val type = Character.getType(cp)
        val isEmojiLike = type == Character.OTHER_SYMBOL.toInt() ||
                type == Character.SURROGATE.toInt() ||
                type == Character.FORMAT.toInt() ||        // ZWJ (U+200D)
                type == Character.NON_SPACING_MARK.toInt() ||
                cp == 0xFE0F // variation selector VS16
        if (!isEmojiLike) break
        idx += Character.charCount(cp)
    }

    return if (idx > 0) {
        val emojiStr = trimmed.substring(0, idx)
        val rest = trimmed.substring(idx).trim()
        Pair(emojiStr, rest.ifEmpty { raw })
    } else {
        Pair("👥", raw)
    }
}
