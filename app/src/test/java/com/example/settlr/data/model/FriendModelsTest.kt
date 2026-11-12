package com.example.settlr.data.model

import com.example.settlr.data.local.UserFriendsPreferences
import com.example.settlr.data.remote.UserSearchResultDto
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale

class FriendModelsTest {

    private val tatryGroup = GroupDashboardState(
        id = "g1",
        groupName = "Wyjazd w Tatry",
        memberUserIds = listOf("me", "u2", "u1", "u2")
    )

    private val flatGroup = GroupDashboardState(
        id = "g2",
        groupName = "Mieszkanie",
        memberUserIds = listOf("me", "u1", "")
    )

    @Test
    fun `collectFriendSharedGroups excludes current user and deduplicates members`() {
        val shared = collectFriendSharedGroups(
            groups = listOf(tatryGroup, flatGroup),
            currentUserId = "me"
        )

        assertFalse(shared.containsKey("me"))
        assertFalse(shared.containsKey(""))
        assertEquals(setOf("u1", "u2"), shared.keys)
        assertEquals(listOf("Mieszkanie", "Wyjazd w Tatry"), shared.getValue("u1").map { it.groupName })
        assertEquals(listOf("Wyjazd w Tatry"), shared.getValue("u2").map { it.groupName })
    }

    @Test
    fun `buildFriendItems maps user profiles, falls back safely, and sorts alphabetically`() {
        val shared = collectFriendSharedGroups(listOf(tatryGroup, flatGroup), "me")
        val profiles = mapOf(
            "u1" to UserSearchResultDto(
                id = "u1",
                username = "kasia",
                email = "kasia@example.com",
                displayName = "Kasia Nowak"
            )
        )

        val friends = buildFriendItems(shared, profiles)

        assertEquals(2, friends.size)
        assertEquals("Kasia Nowak", friends[0].name)
        assertEquals("kasia@example.com", friends[0].detail)
        assertEquals("KN", friends[0].initials)
        assertEquals(2, friends[0].sharedGroups.size)

        assertTrue(friends[1].name.startsWith("Użytkownik u2"))
        assertEquals("", friends[1].detail)
        assertEquals("U", friends[1].initials)
    }

    @Test
    fun `mergeFriendItems and countUniqueFriends merge manual friends with shared groups without duplicates`() {
        val shared = collectFriendSharedGroups(listOf(tatryGroup, flatGroup), "me")
        val saved = listOf(
            SavedFriendRecord(userId = "u1", name = "Kasia Zapisana", detail = "kasia@settlr.pl", initials = "KZ"),
            SavedFriendRecord(userId = "u3", name = "Ania Kowalska", detail = "@ania", initials = "AK"),
            SavedFriendRecord(userId = "me", name = "Ja", detail = "", initials = "JA")
        )
        val profiles = mapOf(
            "u1" to UserSearchResultDto(id = "u1", displayName = "Kasia Nowak", email = "kasia@settlr.pl"),
            "u2" to UserSearchResultDto(id = "u2", displayName = "Tomek Kowalski", email = "tomek@settlr.pl")
        )

        val count = countUniqueFriends(shared.keys, saved, "me")
        val merged = mergeFriendItems(shared, saved, profiles, "me")

        assertEquals(3, count)
        assertEquals(listOf("Ania Kowalska", "Kasia Nowak", "Tomek Kowalski"), merged.map { it.name })
        assertTrue(merged[0].isManuallyAdded)
        assertTrue(merged[0].sharedGroups.isEmpty())
        assertTrue(merged[1].isManuallyAdded)
        assertEquals(2, merged[1].sharedGroups.size)
        assertFalse(merged[2].isManuallyAdded)
    }

    @Test
    fun `UserFriendsPreferences serialize and deserialize handle roundtrip and malformed input`() {
        val original = listOf(
            SavedFriendRecord(userId = "u1", name = "Jan", detail = "jan@example.com", initials = "JA")
        )
        val json = UserFriendsPreferences.serialize(original)

        assertEquals(original, UserFriendsPreferences.deserialize(json))
        assertEquals(emptyList<SavedFriendRecord>(), UserFriendsPreferences.deserialize(""))
        assertEquals(emptyList<SavedFriendRecord>(), UserFriendsPreferences.deserialize("{invalid"))
    }

    @Test
    fun `filterFriendItems matches by name, email or shared group name`() {
        val shared = collectFriendSharedGroups(listOf(tatryGroup, flatGroup), "me")
        val profiles = mapOf(
            "u1" to UserSearchResultDto(id = "u1", displayName = "Kasia Nowak", email = "kasia@settlr.pl"),
            "u2" to UserSearchResultDto(id = "u2", displayName = "Tomek Kowalski", email = "tomek@settlr.pl")
        )
        val friends = buildFriendItems(shared, profiles)

        assertEquals(2, filterFriendItems(friends, "  ").size)
        assertEquals(listOf("u1"), filterFriendItems(friends, "kasia").map { it.userId })
        assertEquals(listOf("u2"), filterFriendItems(friends, "tomek@").map { it.userId })
        assertEquals(listOf("u1"), filterFriendItems(friends, "mieszkanie").map { it.userId })
        assertEquals(emptyList<FriendItem>(), filterFriendItems(friends, "nieistniejacy"))
    }

    @Test
    fun `formatAmount uses comma decimal and space grouping regardless of default locale`() {
        val previous = Locale.getDefault()
        try {
            Locale.setDefault(Locale.forLanguageTag("pl-PL"))
            assertEquals("100,00", formatAmount(100.0))
            assertEquals("2 480,50", formatAmount(2480.5))
            assertEquals("0,00", formatAmount(0.0))

            Locale.setDefault(Locale.US)
            assertEquals("100,00", formatAmount(100.0))
            assertEquals("2 480,50", formatAmount(2480.5))
        } finally {
            Locale.setDefault(previous)
        }
    }

    @Test
    fun buildRecentParticipantCandidates_prioritizesSharedGroupsThenFriendsWithLimit3() {
        val g1 = GroupDashboardState(id = "g1", groupName = "Tatry", memberUserIds = listOf("me", "u1", "u2"))
        val g2 = GroupDashboardState(id = "g2", groupName = "Mazury", memberUserIds = listOf("me", "u2"))
        val savedFriends = listOf(
            SavedFriendRecord(userId = "u3", name = "Zosia", detail = "@zosia", initials = "ZO"),
            SavedFriendRecord(userId = "u4", name = "Adam", detail = "@adam", initials = "AD"),
            SavedFriendRecord(userId = "u-existing", name = "Już w grupie", detail = "@ex", initials = "JW")
        )
        val profiles = mapOf(
            "u1" to com.example.settlr.data.remote.UserSearchResultDto("u1", "kasia", "k@test.pl", "Kasia"),
            "u2" to com.example.settlr.data.remote.UserSearchResultDto("u2", "tomek", "t@test.pl", "Tomek")
        )

        val candidates = buildRecentParticipantCandidates(
            existingMemberIds = setOf("me", "u-existing"),
            currentUserId = "me",
            allGroups = listOf(g1, g2),
            savedFriends = savedFriends,
            profilesByUserId = profiles,
            limit = 3
        )

        // u2 (2 shared groups) -> u1 (1 shared group) -> u4 ("Adam", sorted alphabetically among friends)
        assertEquals(listOf("u2", "u1", "u4"), candidates.map { it.userId })
        assertEquals("2 wspólne grupy", candidates[0].infoTag)
        assertEquals("1 wspólna grupa", candidates[1].infoTag)
        assertEquals("Ze znajomych", candidates[2].infoTag)
    }

    @Test
    fun buildRecentParticipantCandidates_returnsEmptyWhenNoEligibleUsers() {
        val candidates = buildRecentParticipantCandidates(
            existingMemberIds = setOf("me", "u1"),
            currentUserId = "me",
            allGroups = listOf(GroupDashboardState(id = "g1", memberUserIds = listOf("me", "u1"))),
            savedFriends = listOf(SavedFriendRecord(userId = "u1", name = "Kasia")),
            limit = 3
        )
        assertTrue(candidates.isEmpty())
    }

    @Test
    fun buildQuickExpenseCandidates_emptyWhenNoFriendsOrSharedMembers() {
        val result = buildQuickExpenseCandidates(
            savedFriends = emptyList(),
            groups = emptyList(),
            currentUserId = "me"
        )
        assertTrue(result.isEmpty())
    }

    @Test
    fun buildQuickExpenseCandidates_prioritizesFriendsThenSharedGroupsMaxThree() {
        val result = buildQuickExpenseCandidates(
            savedFriends = listOf(
                SavedFriendRecord(userId = "me", name = "Me"),
                SavedFriendRecord(userId = "f1", name = "Anna"),
                SavedFriendRecord(userId = "f2", name = "Bartek")
            ),
            groups = listOf(
                GroupDashboardState(
                    id = "g1",
                    groupName = "Wyjazd",
                    emoji = "✈️",
                    memberUserIds = listOf("me", "f1", "g1_user", "g2_user")
                )
            ),
            profilesByUserId = mapOf(
                "g1_user" to UserSearchResultDto(id = "g1_user", username = "Celina"),
                "g2_user" to UserSearchResultDto(id = "g2_user", username = "Damian")
            ),
            currentUserId = "me",
            limit = 3
        )

        assertEquals(listOf("f1", "f2", "g1_user"), result.map { it.userId })
        assertTrue(result[0].isFriend)
        assertTrue(result[1].isFriend)
        assertEquals(false, result[2].isFriend)
        assertEquals("Wyjazd", result[2].subtitle)
    }
}
