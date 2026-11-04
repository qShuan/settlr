package com.example.settlr.data.repository

import com.example.settlr.data.model.GroupDashboardState
import com.example.settlr.data.remote.AddGroupMemberRequest
import com.example.settlr.data.remote.ApiClient
import com.example.settlr.data.remote.CreateGroupRequest
import com.example.settlr.data.remote.GroupApiService
import com.example.settlr.data.remote.GroupDto
import com.example.settlr.data.remote.SessionManager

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
                Result.failure(Exception(errorMsg))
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
                Result.failure(Exception(errorMsg))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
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
