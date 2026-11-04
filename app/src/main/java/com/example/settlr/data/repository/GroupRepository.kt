package com.example.settlr.data.repository

import com.example.settlr.data.model.GroupDashboardState
import com.example.settlr.data.remote.AddGroupMemberRequest
import com.example.settlr.data.remote.ApiClient
import com.example.settlr.data.remote.CreateGroupRequest
import com.example.settlr.data.remote.DeleteGroupRpcRequest
import com.example.settlr.data.remote.GroupApiService
import com.example.settlr.data.remote.GroupDto
import com.example.settlr.data.remote.SessionManager
import com.example.settlr.data.remote.UpdateGroupRequest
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
            json.get("message").asString
        } else {
            raw
        }
    } catch (_: Exception) {
        raw
    }
}

/**
 * Maps a [GroupDto] from the API to a [GroupDashboardState] used by the UI.
 */
fun GroupDto.toGroupDashboardState(): GroupDashboardState {
    val (extractedEmoji, cleanName) = extractEmojiAndName(name)

    return GroupDashboardState(
        id = id,
        groupName = cleanName,
        description = description ?: "",
        emoji = extractedEmoji,
        currency = currency ?: "PLN",
        memberCount = members?.size ?: 1,
        isActive = true,
        userBalance = 0.0,
        totalGroupExpenses = 0.0,
        userContributions = 0.0,
        balances = emptyList(),
        expenses = emptyList()
    )
}

/**
 * Extracts a leading emoji from a group name string.
 * If the name starts with an emoji (e.g. "🏔️ Wyjazd w Tatry"), the emoji is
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
