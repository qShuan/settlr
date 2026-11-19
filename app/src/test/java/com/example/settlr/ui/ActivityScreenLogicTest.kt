package com.example.settlr.ui

import com.example.settlr.data.local.UserProfileSettings
import com.example.settlr.data.model.GroupDashboardState
import com.example.settlr.data.model.GroupExpenseItem
import com.example.settlr.data.model.GroupMemberItem
import com.example.settlr.ui.screens.ActivityEvent
import com.example.settlr.ui.screens.ActivityEventType
import com.example.settlr.ui.screens.GroupHistoryEntry
import com.example.settlr.ui.screens.computeMonthSummary
import com.example.settlr.ui.screens.formatActivitySectionCountLabel
import com.example.settlr.ui.screens.formatExpensePayerSubtitle
import com.example.settlr.ui.screens.isExpensePaidByUser
import com.example.settlr.ui.screens.parseActivitySortTimestamp
import com.example.settlr.ui.screens.resolveEventAmountDisplay
import java.util.Calendar
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ActivityScreenLogicTest {

    @Test
    fun parseActivitySortTimestamp_sortsChronologicallyDescending() {
        val todayEpoch = 20777L // arbitrary epoch day
        val tsToday = parseActivitySortTimestamp("2026-11-19T18:00:00Z", "Dzisiaj", todayEpoch)
        val tsYesterday = parseActivitySortTimestamp("2026-11-18T10:00:00Z", "Wczoraj", todayEpoch)
        val tsOlder = parseActivitySortTimestamp("2026-10-30T12:00:00Z", "30.10.2026", todayEpoch)

        assertTrue("Today ($tsToday) must be greater than yesterday ($tsYesterday)", tsToday > tsYesterday)
        assertTrue("Yesterday ($tsYesterday) must be greater than older ($tsOlder)", tsYesterday > tsOlder)
    }

    @Test
    fun parseActivitySortTimestamp_handlesRelativeAndNamedPolishDates() {
        val todayEpoch = 20777L
        val tsToday = parseActivitySortTimestamp(null, "Dzisiaj", todayEpoch)
        val tsYesterday = parseActivitySortTimestamp(null, "Wczoraj", todayEpoch)
        val ts2DaysAgo = parseActivitySortTimestamp(null, "2 dni temu", todayEpoch)

        assertTrue(tsToday > tsYesterday)
        assertTrue(tsYesterday > ts2DaysAgo)

        val tsNamedDate = parseActivitySortTimestamp(null, "12 Października 2026", todayEpoch)
        assertTrue(tsNamedDate > 0)
    }

    @Test
    fun formatActivitySectionCountLabel_differentiatesCategories() {
        val groupEvent = ActivityEvent(
            id = "m1",
            type = ActivityEventType.MEMBER_JOINED,
            title = "Kasia dołączyła do grupy",
            subtitle = "Tatry"
        )
        val expenseEvent = ActivityEvent(
            id = "e1",
            type = ActivityEventType.EXPENSE_ADDED,
            title = "Paliwo",
            subtitle = "Tatry"
        )
        val settlementEvent = ActivityEvent(
            id = "s1",
            type = ActivityEventType.SETTLEMENT_RECEIVED,
            title = "Spłata",
            subtitle = "Tatry"
        )

        // Only group events
        assertEquals("Grupa", formatActivitySectionCountLabel(listOf(groupEvent)))
        assertEquals("Grupa", formatActivitySectionCountLabel(listOf(groupEvent, groupEvent.copy(id = "m2"))))

        // Financial only
        assertEquals("1 transakcja", formatActivitySectionCountLabel(listOf(expenseEvent)))
        assertEquals("2 transakcje", formatActivitySectionCountLabel(listOf(expenseEvent, settlementEvent)))
        assertEquals(
            "5 transakcji",
            formatActivitySectionCountLabel(List(5) { expenseEvent.copy(id = "e$it") })
        )

        // Mixed events
        assertEquals("2 zdarzenia", formatActivitySectionCountLabel(listOf(groupEvent, expenseEvent)))
        assertEquals(
            "5 zdarzeń",
            formatActivitySectionCountLabel(listOf(groupEvent) + List(4) { expenseEvent.copy(id = "e$it") })
        )
    }

    @Test
    fun payerRecognition_correctlyIdentifiesCurrentUser() {
        val group = GroupDashboardState(
            id = "g1",
            groupName = "Wakacje",
            members = listOf(
                GroupMemberItem(
                    userId = "u1",
                    name = "Dominik",
                    detail = "",
                    initials = "D",
                    isCurrentUser = true
                )
            )
        )

        val expenseByUserExplicit = GroupExpenseItem("e1", "Bilety", "Dominik", "100 zł", "Dzisiaj", isPaidByUser = true)
        assertTrue(isExpensePaidByUser(expenseByUserExplicit, group))

        val expenseByTy = GroupExpenseItem("e2", "Obiad", "Ty", "50 zł", "Dzisiaj")
        assertTrue(isExpensePaidByUser(expenseByTy, group))

        val expenseByCoPay = GroupExpenseItem("e3", "Zakupy", "Ty i Kasia", "120 zł", "Dzisiaj")
        assertTrue(isExpensePaidByUser(expenseByCoPay, group))

        val expenseByMemberName = GroupExpenseItem("e4", "Paliwo", "Dominik", "200 zł", "Dzisiaj")
        assertTrue(isExpensePaidByUser(expenseByMemberName, group))

        val expenseByOther = GroupExpenseItem("e5", "Hotel", "Tomek K.", "500 zł", "Dzisiaj")
        assertFalse(isExpensePaidByUser(expenseByOther, group))
    }

    @Test
    fun formatExpensePayerSubtitle_inflectsProperly() {
        // User paid
        assertEquals("Tatry · Ty opłaciłeś", formatExpensePayerSubtitle("Ty", isPaidByUser = true, groupName = "Tatry"))

        // Co-paid with user
        assertEquals(
            "Tatry · Współopłacone: Ty i Kasia",
            formatExpensePayerSubtitle("Ty i Kasia", isPaidByUser = true, groupName = "Tatry")
        )

        // Female single payer
        assertEquals(
            "Tatry · Opłaciła: Kasia M.",
            formatExpensePayerSubtitle("Kasia M.", isPaidByUser = false, groupName = "Tatry")
        )
        assertEquals(
            "Tatry · Opłaciła: Ania",
            formatExpensePayerSubtitle("Ania", isPaidByUser = false, groupName = "Tatry")
        )

        // Male single payer
        assertEquals(
            "Tatry · Opłacił: Tomek K.",
            formatExpensePayerSubtitle("Tomek K.", isPaidByUser = false, groupName = "Tatry")
        )
        assertEquals(
            "Tatry · Opłacił: Kuba",
            formatExpensePayerSubtitle("Kuba", isPaidByUser = false, groupName = "Tatry")
        )

        // Multiple payers
        assertEquals(
            "Tatry · Opłacili: Kasia i Tomek",
            formatExpensePayerSubtitle("Kasia i Tomek", isPaidByUser = false, groupName = "Tatry")
        )
    }

    @Test
    fun resolveEventAmountDisplay_displaysExactUserNetInsteadOfTotal() {
        val group = GroupDashboardState(id = "g1", groupName = "Test", currency = "PLN")

        // 1. User paid 100 zł with 4-way split (share 25 zł) -> net is +75 zł to receive
        val expenseUserOwed = GroupExpenseItem(
            id = "e1",
            title = "Zakupy",
            paidBy = "Ty",
            amount = "100,00 zł",
            date = "Dzisiaj",
            userNetCents = 7500L,
            userPaidCents = 10000L,
            userShareCents = 2500L,
            currency = "PLN"
        )
        val display1 = resolveEventAmountDisplay(expenseUserOwed, group)
        assertEquals("+75,00 zł", display1.amountText)
        assertEquals("do odebrania", display1.amountSubtext)
        assertTrue(display1.isPositive)
        assertFalse(display1.isNegative)

        // 2. Someone else paid 100 zł, user's share is 25 zł -> net is -25 zł (user's debt)
        val expenseUserDebt = GroupExpenseItem(
            id = "e2",
            title = "Obiad",
            paidBy = "Kasia",
            amount = "100,00 zł",
            date = "Dzisiaj",
            userNetCents = -2500L,
            userPaidCents = 0L,
            userShareCents = 2500L,
            currency = "PLN"
        )
        val display2 = resolveEventAmountDisplay(expenseUserDebt, group)
        assertEquals("-25,00 zł", display2.amountText)
        assertEquals("Twój dług", display2.amountSubtext)
        assertFalse(display2.isPositive)
        assertTrue(display2.isNegative)

        // 3. User does NOT participate in this expense (0 paid, 0 share) -> Not a debt!
        val expenseNotInvolved = GroupExpenseItem(
            id = "e3",
            title = "Kino",
            paidBy = "Tomek",
            amount = "60,00 zł",
            date = "Dzisiaj",
            userNetCents = 0L,
            userPaidCents = 0L,
            userShareCents = 0L,
            currency = "PLN"
        )
        val display3 = resolveEventAmountDisplay(expenseNotInvolved, group)
        assertEquals("60,00 zł", display3.amountText)
        assertEquals("Brak Twojego udziału", display3.amountSubtext)
        assertFalse(display3.isPositive)
        assertFalse(display3.isNegative)

        // 4. User paid their exact share (e.g. 50 zł paid, 50 zł share) -> Settled
        val expenseSettled = GroupExpenseItem(
            id = "e4",
            title = "Paliwo",
            paidBy = "Ty i Kasia",
            amount = "100,00 zł",
            date = "Dzisiaj",
            userNetCents = 0L,
            userPaidCents = 5000L,
            userShareCents = 5000L,
            currency = "PLN"
        )
        val display4 = resolveEventAmountDisplay(expenseSettled, group)
        assertEquals("0,00 zł", display4.amountText)
        assertEquals("Rozliczone", display4.amountSubtext)
        assertFalse(display4.isPositive)
        assertFalse(display4.isNegative)
    }

    @Test
    fun convertCurrency_convertsCorrectlyBetweenUsdEurPln() {
        // USD -> PLN: 100 USD * 4.00 = 400 PLN
        assertEquals(40000L, com.example.settlr.data.model.convertCurrency(10000L, "USD", "PLN"))

        // EUR -> PLN: 100 EUR * 4.30 = 430 PLN
        assertEquals(43000L, com.example.settlr.data.model.convertCurrency(10000L, "EUR", "PLN"))

        // PLN -> USD: 400 PLN / 4.00 = 100 USD
        assertEquals(10000L, com.example.settlr.data.model.convertCurrency(40000L, "PLN", "USD"))

        // PLN -> EUR: 430 PLN / 4.30 = 100 EUR
        assertEquals(10000L, com.example.settlr.data.model.convertCurrency(43000L, "PLN", "EUR"))

        // USD -> EUR: 100 USD * (4.00 / 4.30) ≈ 93.02 EUR
        assertEquals(9302L, com.example.settlr.data.model.convertCurrency(10000L, "USD", "EUR"))

        // EUR -> USD: 100 EUR * (4.30 / 4.00) = 107.50 USD
        assertEquals(10750L, com.example.settlr.data.model.convertCurrency(10000L, "EUR", "USD"))

        // Same currency returns exact amount
        assertEquals(1500L, com.example.settlr.data.model.convertCurrency(1500L, "PLN", "PLN"))
    }

    @Test
    fun computeMonthSummary_convertsForeignCurrenciesToDefaultCurrency() {
        val testCalendar = Calendar.getInstance().apply {
            set(2026, Calendar.DECEMBER, 15) // December 2026
        }

        val groupPln = GroupDashboardState(
            id = "1",
            groupName = "Grupa PLN",
            currency = "PLN",
            expenses = listOf(
                GroupExpenseItem(
                    id = "p1",
                    title = "Wydatek Grudzień PLN",
                    paidBy = "Ty",
                    amount = "100,00 zł",
                    date = "15.12.2026",
                    createdAt = "2026-12-15T12:00:00Z",
                    userShareCents = 10000L, // 100 PLN
                    currency = "PLN"
                ),
                GroupExpenseItem(
                    id = "p2",
                    title = "Wydatek Listopad PLN",
                    paidBy = "Ty",
                    amount = "50,00 zł",
                    date = "20.11.2026",
                    createdAt = "2026-11-20T12:00:00Z",
                    userShareCents = 5000L, // 50 PLN
                    currency = "PLN"
                )
            )
        )

        val groupUsd = GroupDashboardState(
            id = "2",
            groupName = "Grupa USD",
            currency = "USD",
            expenses = listOf(
                GroupExpenseItem(
                    id = "u1",
                    title = "Wydatek Grudzień USD",
                    paidBy = "Ty",
                    amount = "25,00 $",
                    date = "10.12.2026",
                    createdAt = "2026-12-10T12:00:00Z",
                    userShareCents = 2500L, // 25 USD -> 100 PLN at 4.00
                    currency = "USD"
                )
            )
        )

        val summaryPln = computeMonthSummary(
            profileSettings = UserProfileSettings(defaultCurrency = "PLN"),
            groups = listOf(groupPln, groupUsd),
            calendar = testCalendar
        )

        // 1. Month label must be dynamic for December 2026
        assertEquals("Grudzień 2026", summaryPln.monthLabel)

        // 2. 100 PLN (p1) + 25 USD converted to PLN (100 PLN) = 200 PLN
        assertEquals("200,00", summaryPln.totalAmount)
        assertEquals("PLN", summaryPln.currency)

        // 3. Comparison with November (prev month had 50 PLN, current has 200 PLN -> +300% vs lis)
        assertEquals("+300%", summaryPln.percentChange)
        assertEquals("lis", summaryPln.comparedTo)
        assertTrue(summaryPln.isIncreased)
    }

    @Test
    fun computeMonthSummary_convertsToEurWhenDefaultCurrencyIsEur() {
        val testCalendar = Calendar.getInstance().apply {
            set(2026, Calendar.DECEMBER, 15)
        }

        val groupPln = GroupDashboardState(
            id = "1",
            groupName = "Grupa PLN",
            currency = "PLN",
            expenses = listOf(
                GroupExpenseItem(
                    id = "p1",
                    title = "Wydatek PLN",
                    paidBy = "Ty",
                    amount = "430,00 zł",
                    date = "10.12.2026",
                    createdAt = "2026-12-10T12:00:00Z",
                    userShareCents = 43000L, // 430 PLN -> 100 EUR at 4.30
                    currency = "PLN"
                )
            )
        )

        val groupUsd = GroupDashboardState(
            id = "2",
            groupName = "Grupa USD",
            currency = "USD",
            expenses = listOf(
                GroupExpenseItem(
                    id = "u1",
                    title = "Wydatek USD",
                    paidBy = "Ty",
                    amount = "50,00 $",
                    date = "12.12.2026",
                    createdAt = "2026-12-12T12:00:00Z",
                    userShareCents = 5000L, // 50 USD -> (50 * 4.00 / 4.30) ≈ 46.51 EUR
                    currency = "USD"
                )
            )
        )

        val summaryEur = computeMonthSummary(
            profileSettings = UserProfileSettings(defaultCurrency = "EUR"),
            groups = listOf(groupPln, groupUsd),
            calendar = testCalendar
        )

        assertEquals("Grudzień 2026", summaryEur.monthLabel)
        assertEquals("EUR", summaryEur.currency)
        // 430 PLN -> 100.00 EUR + 50 USD -> ~46.51 EUR = ~146.51 EUR
        assertEquals("146,51", summaryEur.totalAmount)
    }

    @Test
    fun computeMonthSummary_hidesBadgeWhenNoPreviousMonthData() {
        val testCalendar = Calendar.getInstance().apply {
            set(2027, Calendar.JANUARY, 10)
        }

        val group = GroupDashboardState(
            id = "1",
            currency = "PLN",
            expenses = listOf(
                GroupExpenseItem(
                    id = "j1",
                    title = "Styczeń",
                    paidBy = "Ty",
                    amount = "200,00 zł",
                    date = "05.01.2027",
                    createdAt = "2027-01-05T10:00:00Z",
                    userShareCents = 20000L,
                    currency = "PLN"
                )
            )
        )

        val summary = computeMonthSummary(
            groups = listOf(group),
            calendar = testCalendar
        )

        assertEquals("Styczeń 2027", summary.monthLabel)
        assertEquals("200,00", summary.totalAmount)
        assertNull(summary.percentChange)
        assertNull(summary.comparedTo)
    }

    @Test
    fun resolveMemberName_unifiesDisplayNamesAcrossAllScreens() {
        // 1. Current user is always "Ty"
        assertEquals("Ty", com.example.settlr.data.model.resolveMemberName(userId = "u1", currentUserId = "u1"))

        // 2. Uses map name if present
        assertEquals("Kasia", com.example.settlr.data.model.resolveMemberName(userId = "u2", currentUserId = "u1", displayNames = mapOf("u2" to "Kasia")))

        // 3. Uses knownName if present
        assertEquals("Tomek", com.example.settlr.data.model.resolveMemberName(userId = "u3", currentUserId = "u1", knownName = "Tomek"))

        // 4. Falls back to "Użytkownik <take6>"
        assertEquals("Użytkownik abcdef", com.example.settlr.data.model.resolveMemberName(userId = "abcdef123456", currentUserId = "u1"))
    }

    @Test
    fun duplicateGroupNames_haveUniqueHistoryEntries() {
        val entry1 = GroupHistoryEntry(groupId = "g1", groupName = "Mieszkanie", subtitle = "test")
        val entry2 = GroupHistoryEntry(groupId = "g2", groupName = "Mieszkanie", subtitle = "test")

        val key1 = "group_history_${entry1.groupId.ifBlank { entry1.groupName }}"
        val key2 = "group_history_${entry2.groupId.ifBlank { entry2.groupName }}"

        assertTrue("Keys for groups with same name must be unique", key1 != key2)
        assertEquals("group_history_g1", key1)
        assertEquals("group_history_g2", key2)
    }
}
