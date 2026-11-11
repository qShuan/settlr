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
