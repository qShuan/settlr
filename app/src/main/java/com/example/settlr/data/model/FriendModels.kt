package com.example.settlr.data.model

import com.example.settlr.data.remote.UserSearchResultDto

/**
 * Lightweight record representing a friend manually added via Settlr user search.
 */
data class SavedFriendRecord(
    val userId: String,
    val name: String,
    val detail: String = "",
    val initials: String = "U"
)

/**
 * UI summary of another Settlr user known through shared groups or added manually as a friend.
 */
data class FriendItem(
    val userId: String,
    val name: String,
    val detail: String,
    val initials: String,
    val sharedGroups: List<GroupDashboardState>,
    val isManuallyAdded: Boolean = false
)

/**
 * Converts a searched [UserSearchResultDto] into a [SavedFriendRecord].
 */
fun UserSearchResultDto.toSavedFriendRecord(): SavedFriendRecord {
    return SavedFriendRecord(
        userId = id,
        name = bestName,
        detail = detail,
        initials = initials
    )
}

/**
 * Collects distinct other member user IDs mapped to the shared groups they appear in.
 * Excludes [currentUserId] and blank IDs, and sorts each user's shared groups by name.
 */
fun collectFriendSharedGroups(
    groups: List<GroupDashboardState>,
    currentUserId: String?
): Map<String, List<GroupDashboardState>> {
    val result = linkedMapOf<String, MutableList<GroupDashboardState>>()
    groups.forEach { group ->
        group.memberUserIds
            .asSequence()
            .filter { it.isNotBlank() && it != currentUserId }
            .distinct()
            .forEach { memberId ->
                val list = result.getOrPut(memberId) { mutableListOf() }
                if (list.none { it.id == group.id }) {
                    list.add(group)
                }
            }
    }
    return result.mapValues { (_, userGroups) ->
        userGroups.sortedBy { it.groupName.lowercase() }
    }
}

/**
 * Returns the deduplicated count of friends across shared groups and manually saved friends.
 */
fun countUniqueFriends(
    sharedFriendIds: Collection<String>,
    savedFriends: List<SavedFriendRecord>,
    currentUserId: String?
): Int {
    return (sharedFriendIds + savedFriends.map { it.userId })
        .asSequence()
        .filter { it.isNotBlank() && it != currentUserId }
        .distinct()
        .count()
}

/**
 * Combines shared-group membership with manually saved friends and fetched [UserSearchResultDto]
 * profiles, sorting the resulting list alphabetically by display name.
 */
fun mergeFriendItems(
    sharedGroupsByUserId: Map<String, List<GroupDashboardState>>,
    savedFriends: List<SavedFriendRecord> = emptyList(),
    profilesByUserId: Map<String, UserSearchResultDto> = emptyMap(),
    currentUserId: String? = null
): List<FriendItem> {
    val savedById = savedFriends.associateBy { it.userId }
    val allIds = (sharedGroupsByUserId.keys + savedById.keys)
        .filter { it.isNotBlank() && it != currentUserId }
        .distinct()

    return allIds.map { userId ->
        val profile = profilesByUserId[userId]
        val saved = savedById[userId]
        val name = profile?.bestName
            ?: saved?.name?.takeIf { it.isNotBlank() }
            ?: "Użytkownik ${userId.take(6)}"
        val detail = profile?.detail ?: saved?.detail.orEmpty()
        val initials = profile?.initials
            ?: saved?.initials?.takeIf { it.isNotBlank() }
            ?: "U"
        FriendItem(
            userId = userId,
            name = name,
            detail = detail,
            initials = initials,
            sharedGroups = sharedGroupsByUserId[userId].orEmpty(),
            isManuallyAdded = saved != null
        )
    }.sortedBy { it.name.lowercase() }
}

/**
 * Builds sorted [FriendItem] models from shared-group memberships and fetched profiles.
 */
fun buildFriendItems(
    sharedGroupsByUserId: Map<String, List<GroupDashboardState>>,
    profilesByUserId: Map<String, UserSearchResultDto>
): List<FriendItem> {
    return mergeFriendItems(
        sharedGroupsByUserId = sharedGroupsByUserId,
        savedFriends = emptyList(),
        profilesByUserId = profilesByUserId
    )
}

/**
 * Filters [friends] by name, contact detail, or shared group name (case-insensitive).
 */
fun filterFriendItems(
    friends: List<FriendItem>,
    query: String
): List<FriendItem> {
    val cleanQuery = query.trim()
    if (cleanQuery.isBlank()) return friends
    return friends.filter { friend ->
        friend.name.contains(cleanQuery, ignoreCase = true) ||
            friend.detail.contains(cleanQuery, ignoreCase = true) ||
            friend.sharedGroups.any { it.groupName.contains(cleanQuery, ignoreCase = true) }
    }
}

/**
 * Candidate shown in the "Ostatnio rozliczani" quick-add section when adding participants to a group.
 */
data class RecentParticipantCandidate(
    val userId: String,
    val name: String,
    val detail: String,
    val initials: String,
    val infoTag: String,
    val isFromSharedGroup: Boolean
)

/**
 * Builds up to [limit] real quick-add candidates for a target group, prioritizing users who
 * share other groups with the current user (sorted by shared-group count descending), followed by
 * saved friends not yet in the target group.
 */
fun buildRecentParticipantCandidates(
    existingMemberIds: Set<String>,
    currentUserId: String?,
    allGroups: List<GroupDashboardState>,
    savedFriends: List<SavedFriendRecord>,
    profilesByUserId: Map<String, UserSearchResultDto> = emptyMap(),
    limit: Int = 3
): List<RecentParticipantCandidate> {
    if (limit <= 0) return emptyList()

    val savedById = savedFriends.associateBy { it.userId }
    val sharedGroupsByUserId = collectFriendSharedGroups(allGroups, currentUserId)

    val fromSharedGroups = sharedGroupsByUserId.entries
        .filter { (userId, _) -> userId !in existingMemberIds && userId != currentUserId }
        .map { (userId, sharedGroups) ->
            val profile = profilesByUserId[userId]
            val saved = savedById[userId]
            val name = profile?.bestName ?: saved?.name?.takeIf { it.isNotBlank() } ?: "Użytkownik ${userId.take(6)}"
            val detail = profile?.detail ?: saved?.detail?.takeIf { it.isNotBlank() } ?: "Ze wspólnych grup"
            val initials = profile?.initials ?: saved?.initials?.takeIf { it.isNotBlank() } ?: "U"
            val groupCount = sharedGroups.size
            val tag = when (groupCount) {
                1 -> "1 wspólna grupa"
                in 2..4 -> "$groupCount wspólne grupy"
                else -> "$groupCount wspólnych grup"
            }
            Triple(
                groupCount,
                name.lowercase(),
                RecentParticipantCandidate(
                    userId = userId,
                    name = name,
                    detail = detail,
                    initials = initials,
                    infoTag = tag,
                    isFromSharedGroup = true
                )
            )
        }
        .sortedWith(compareByDescending<Triple<Int, String, RecentParticipantCandidate>> { it.first }.thenBy { it.second })
        .map { it.third }

    val sharedIds = fromSharedGroups.map { it.userId }.toSet()

    val fromFriends = savedFriends
        .filter { friend ->
            friend.userId.isNotBlank() &&
                friend.userId != currentUserId &&
                friend.userId !in existingMemberIds &&
                friend.userId !in sharedIds
        }
        .distinctBy { it.userId }
        .map { friend ->
            val profile = profilesByUserId[friend.userId]
            RecentParticipantCandidate(
                userId = friend.userId,
                name = profile?.bestName ?: friend.name,
                detail = profile?.detail ?: friend.detail.ifBlank { "Ze znajomych" },
                initials = profile?.initials ?: friend.initials,
                infoTag = "Ze znajomych",
                isFromSharedGroup = false
            )
        }
        .sortedBy { it.name.lowercase() }

    return (fromSharedGroups + fromFriends).take(limit)
}

/**
 * Candidate user shown in the 1-on-1 quick expense section, prioritized by saved friends first,
 * then members of shared groups.
 */
data class QuickExpenseCandidate(
    val userId: String,
    val name: String,
    val initials: String,
    val subtitle: String,
    val isFriend: Boolean
)

/**
 * Builds up to [limit] candidates for 1-on-1 quick expenses:
 * 1) Saved friends (in saved order)
 * 2) Members of shared groups not already in saved friends (alphabetical by resolved name)
 */
fun buildQuickExpenseCandidates(
    savedFriends: List<SavedFriendRecord>,
    groups: List<GroupDashboardState>,
    profilesByUserId: Map<String, UserSearchResultDto> = emptyMap(),
    currentUserId: String? = null,
    limit: Int = 3
): List<QuickExpenseCandidate> {
    val fromFriends = savedFriends
        .filter { it.userId.isNotBlank() && it.userId != currentUserId }
        .distinctBy { it.userId }
        .map { friend ->
            val profile = profilesByUserId[friend.userId]
            QuickExpenseCandidate(
                userId = friend.userId,
                name = profile?.bestName ?: friend.name.ifBlank { "Znajomy" },
                initials = profile?.initials ?: friend.initials.ifBlank { "U" },
                subtitle = "Znajomy",
                isFriend = true
            )
        }

    val friendIds = fromFriends.map { it.userId }.toSet()
    val sharedByUserId = collectFriendSharedGroups(groups, currentUserId)

    val fromSharedGroups = sharedByUserId
        .filterKeys { it.isNotBlank() && it != currentUserId && it !in friendIds }
        .map { (userId, sharedGroups) ->
            val profile = profilesByUserId[userId]
            QuickExpenseCandidate(
                userId = userId,
                name = profile?.bestName ?: "Uczestnik",
                initials = profile?.initials ?: "U",
                subtitle = sharedGroups.firstOrNull()?.groupName ?: "Wspólna grupa",
                isFriend = false
            )
        }
        .sortedBy { it.name.lowercase() }

    return (fromFriends + fromSharedGroups).take(limit)
}
