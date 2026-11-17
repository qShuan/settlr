package com.example.settlr.data.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GroupModelsTest {

    @Test
    fun groupDashboardState_defaultValues_areValid() {
        val state = GroupDashboardState()
        assertEquals("1", state.id)
        assertEquals("Wyjazd w Tatry", state.groupName)
        assertEquals("🏔️", state.emoji)
        assertEquals("PLN", state.currency)
        assertEquals(4, state.memberCount)
        assertTrue(state.isActive)
        assertEquals(340.50, state.userBalance, 0.001)
        assertEquals(2480.00, state.totalGroupExpenses, 0.001)
        assertEquals(960.00, state.userContributions, 0.001)
        assertTrue(state.balances.isEmpty())
        assertTrue(state.expenses.isEmpty())
    }

    @Test
    fun groupDashboardState_inviteCodeAndUrlsGenerateExpectedFormats() {
        val state = GroupDashboardState(
            id = "3f82a1bc-78d1-4bb2-80de-6785123490ab",
            rawInviteCode = "k9m2p4q7x8z3"
        )
        assertEquals("K9M2P4Q7X8Z3", state.inviteCode)
        assertEquals("settlr.app/join/K9M2P4Q7X8Z3", state.inviteUrl)
        assertEquals("https://settlr.app/join/K9M2P4Q7X8Z3", state.fullInviteUrl)

        val revokedState = GroupDashboardState(id = "3f82a1bc-78d1-4bb2-80de-6785123490ab", rawInviteCode = null)
        assertEquals("", revokedState.inviteCode)
        assertEquals("", revokedState.inviteUrl)
        assertEquals("", revokedState.fullInviteUrl)
    }

    @Test
    fun groupDashboardState_rolePermissions_matchOwnerMemberAndViewer() {
        val owner = GroupDashboardState(currentUserRole = "owner")
        assertTrue(owner.isCurrentUserOwner)
        assertFalse(owner.isCurrentUserViewer)
        assertTrue(owner.canAddExpenses)
        assertTrue(owner.canAddParticipants)
        assertTrue(owner.canManageGroup)

        val member = GroupDashboardState(currentUserRole = "member")
        assertFalse(member.isCurrentUserOwner)
        assertFalse(member.isCurrentUserViewer)
        assertTrue(member.canAddExpenses)
        assertTrue(member.canAddParticipants)
        assertFalse(member.canManageGroup)

        val viewer = GroupDashboardState(currentUserRole = "viewer")
        assertFalse(viewer.isCurrentUserOwner)
        assertTrue(viewer.isCurrentUserViewer)
        assertFalse(viewer.canAddExpenses)
        assertFalse(viewer.canAddParticipants)
        assertFalse(viewer.canManageGroup)
    }

    @Test
    fun formatMemberJoinedDate_formatsIsoTimestampsAndHandlesMissingValues() {
        assertEquals("12.11.2026", formatMemberJoinedDate("2026-11-12T10:30:00Z"))
        assertEquals("05.01.2025", formatMemberJoinedDate("2025-01-05"))
        assertEquals("Brak danych", formatMemberJoinedDate(null))
        assertEquals("Brak danych", formatMemberJoinedDate(""))
        assertEquals("Brak danych", formatMemberJoinedDate("invalid"))
    }

    @Test
    fun formatCurrencySymbol_mapsSupportedCurrenciesCorrectly() {
        assertEquals("zł", formatCurrencySymbol("PLN"))
        assertEquals("zł", formatCurrencySymbol("pln"))
        assertEquals("zł", formatCurrencySymbol(" pln "))

        assertEquals("$", formatCurrencySymbol("USD"))
        assertEquals("$", formatCurrencySymbol("usd"))

        assertEquals("€", formatCurrencySymbol("EUR"))
        assertEquals("€", formatCurrencySymbol("eur"))

        // Unknown fallback preserves trimmed input
        assertEquals("GBP", formatCurrencySymbol("GBP"))
        assertEquals("chf", formatCurrencySymbol(" chf "))
    }

    @Test
    fun supportedCurrencies_containsRequiredThreeCurrencies() {
        assertEquals(3, SUPPORTED_CURRENCIES.size)
        assertEquals(listOf("PLN", "USD", "EUR"), CURRENCY_CODES)

        val pln = SUPPORTED_CURRENCIES.find { it.code == "PLN" }
        assertEquals("zł", pln?.symbol)

        val usd = SUPPORTED_CURRENCIES.find { it.code == "USD" }
        assertEquals("$", usd?.symbol)

        val eur = SUPPORTED_CURRENCIES.find { it.code == "EUR" }
        assertEquals("€", eur?.symbol)
    }

    @Test
    fun groupEmojiOptions_isNotEmptyAndContainsRepresentativeEmojis() {
        assertTrue(GROUP_EMOJI_OPTIONS.isNotEmpty())
        assertTrue(GROUP_EMOJI_OPTIONS.contains("🏔️"))
        assertTrue(GROUP_EMOJI_OPTIONS.contains("🍕"))
        assertTrue(GROUP_EMOJI_OPTIONS.contains("🚗"))
    }

    @Test
    fun memberBalanceItem_propertiesAndDefaults() {
        val item = MemberBalanceItem(
            id = "mem-1",
            name = "Kamil",
            initial = "K",
            badgeLetter = "K",
            statusText = "jest ci winien",
            amountText = "+120.00 PLN",
            description = "za obiad"
        )
        assertEquals("mem-1", item.id)
        assertEquals("Kamil", item.name)
        assertFalse(item.isSettled)
        assertTrue(item.canRemind)
    }

    @Test
    fun groupExpenseItem_propertiesAndCategoryDefault() {
        val expense = GroupExpenseItem(
            id = "exp-1",
            title = "Paliwo",
            paidBy = "Wiktor",
            amount = "250.00 PLN",
            date = "2026-11-05"
        )
        assertEquals("exp-1", expense.id)
        assertEquals("Paliwo", expense.title)
        assertEquals("Inne", expense.category)
    }

    @Test
    fun groupDashboardState_memberUserIdsProperty() {
        val state = GroupDashboardState(
            id = "grp-1",
            memberUserIds = listOf("user-1", "user-2")
        )
        assertEquals(2, state.memberUserIds.size)
        assertTrue(state.memberUserIds.contains("user-1"))
        assertTrue(state.memberUserIds.contains("user-2"))
    }
}
