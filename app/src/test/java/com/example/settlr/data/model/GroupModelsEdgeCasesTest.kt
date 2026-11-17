package com.example.settlr.data.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GroupModelsEdgeCasesTest {

    @Test
    fun balanceDisplay_zeroIsSettledNotPositive() {
        assertEquals(BalanceState.SETTLED, balanceState(0.0))
        assertEquals(BalanceState.SETTLED, balanceState(0.004))
        assertEquals(BalanceState.SETTLED, balanceState(-0.004))
        assertEquals("0,00", formatSignedBalance(0.0))
        assertEquals("0,00", formatSignedBalance(-0.001))
    }

    @Test
    fun balanceDisplay_positiveAndNegative() {
        assertEquals(BalanceState.POSITIVE, balanceState(20.0))
        assertEquals(BalanceState.NEGATIVE, balanceState(-5.0))
        assertEquals("+20,00", formatSignedBalance(20.0))
        assertEquals("-5,00", formatSignedBalance(-5.0))
        assertEquals("+0,01", formatSignedBalance(0.006))
        assertEquals("+1234,50", formatSignedBalance(1234.5))
    }

    @Test
    fun groupMemberItem_defaults() {
        val member = GroupMemberItem(userId = "u1", name = "Jan", detail = "jan@settlr.app", initials = "J")
        assertEquals("member", member.role)
        assertFalse(member.isCurrentUser)
        assertFalse(member.canRemove)
    }

    @Test
    fun groupMemberItem_copyChangesOnlyRequestedFields() {
        val member = GroupMemberItem("u1", "Jan", "d", "J")
        val promoted = member.copy(role = "owner", canRemove = true)
        assertEquals("owner", promoted.role)
        assertTrue(promoted.canRemove)
        assertEquals(member.userId, promoted.userId)
        assertNotEquals(member, promoted)
    }

    @Test
    fun groupDashboardState_optionalFieldDefaults() {
        val state = GroupDashboardState()
        assertEquals("", state.description)
        assertNull(state.createdBy)
        assertTrue(state.memberUserIds.isEmpty())
    }

    @Test
    fun groupDashboardState_copyKeepsInviteUrlInSyncWithInviteCodeAndNeverFallsBackToId() {
        val original = GroupDashboardState(id = "aaa", rawInviteCode = "k9m2p4q7x8z3")
        val copy = original.copy(id = "bbb", rawInviteCode = "x7y8z9a2b3c4")
        assertEquals("settlr.app/join/K9M2P4Q7X8Z3", original.inviteUrl)
        assertEquals("settlr.app/join/X7Y8Z9A2B3C4", copy.inviteUrl)

        val revoked = original.copy(rawInviteCode = null)
        assertEquals("", revoked.inviteUrl)
        assertEquals("", revoked.fullInviteUrl)
    }

    @Test
    fun fullInviteUrl_isInviteUrlWithHttpsPrefixWhenCodePresent() {
        val state = GroupDashboardState(id = "xyz", rawInviteCode = "k9m2p4q7x8z3")
        assertEquals("https://" + state.inviteUrl, state.fullInviteUrl)
        assertTrue(state.fullInviteUrl.startsWith("https://"))
    }

    @Test
    fun inviteUrl_withBlankOrRevokedInviteCode_isEmpty() {
        assertEquals("", GroupDashboardState(id = "group-uuid", rawInviteCode = null).inviteUrl)
        assertEquals("", GroupDashboardState(id = "group-uuid", rawInviteCode = "   ").inviteUrl)
        assertEquals("", GroupDashboardState(id = "", rawInviteCode = null).fullInviteUrl)
    }

    @Test
    fun formatCurrencySymbol_emptyOrBlankInput_returnsEmptyString() {
        assertEquals("", formatCurrencySymbol(""))
        assertEquals("", formatCurrencySymbol("   "))
    }

    @Test
    fun formatCurrencySymbol_mixedCase_isNormalised() {
        assertEquals("€", formatCurrencySymbol("Eur"))
        assertEquals("$", formatCurrencySymbol("uSd"))
    }

    @Test
    fun formatCurrencySymbol_unsupportedCode_keepsOriginalCase() {
        assertEquals("gbp", formatCurrencySymbol("gbp"))
    }

    @Test
    fun formatCurrencySymbol_agreesWithSupportedCurrenciesList() {
        SUPPORTED_CURRENCIES.forEach {
            assertEquals(it.symbol, formatCurrencySymbol(it.code))
        }
    }

    @Test
    fun supportedCurrencies_haveUniqueNonBlankCodesAndSymbols() {
        assertEquals(SUPPORTED_CURRENCIES.size, CURRENCY_CODES.toSet().size)
        SUPPORTED_CURRENCIES.forEach {
            assertTrue(it.code.isNotBlank())
            assertTrue(it.symbol.isNotBlank())
            assertEquals(it.code.uppercase(), it.code)
            assertEquals(3, it.code.length)
        }
    }

    @Test
    fun groupEmojiOptions_areUniqueAndNonBlank() {
        assertEquals(GROUP_EMOJI_OPTIONS.size, GROUP_EMOJI_OPTIONS.toSet().size)
        assertTrue(GROUP_EMOJI_OPTIONS.all { it.isNotBlank() })
    }

    @Test
    fun groupDashboardState_defaultEmojiIsOneOfTheOptions() {
        assertTrue(GROUP_EMOJI_OPTIONS.contains(GroupDashboardState().emoji))
    }

    @Test
    fun groupDashboardState_defaultCurrencyIsSupported() {
        assertTrue(CURRENCY_CODES.contains(GroupDashboardState().currency))
    }

    @Test
    fun memberBalanceItem_settledAndReminderFlagsCanBeOverridden() {
        val item = MemberBalanceItem(
            id = "1", name = "A", initial = "A", badgeLetter = "A",
            statusText = "All settled", amountText = "0.00 PLN", description = "",
            isSettled = true, canRemind = false
        )
        assertTrue(item.isSettled)
        assertFalse(item.canRemind)
    }

    @Test
    fun dataClasses_haveStructuralEquality() {
        assertEquals(CurrencyOption("PLN", "zł"), CurrencyOption("PLN", "zł"))
        assertNotEquals(CurrencyOption("PLN", "zł"), CurrencyOption("EUR", "€"))
        assertEquals(
            GroupExpenseItem("1", "t", "p", "1 PLN", "d"),
            GroupExpenseItem("1", "t", "p", "1 PLN", "d")
        )
        assertEquals(GroupDashboardState(), GroupDashboardState())
    }
}
