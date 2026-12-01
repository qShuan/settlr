package com.example.settlr.ui

import com.example.settlr.data.local.UserProfileSettings
import com.example.settlr.data.model.GroupDashboardState
import com.example.settlr.data.model.GroupExpenseItem
import com.example.settlr.data.model.GroupMemberItem
import com.example.settlr.data.model.GroupSettlementItem
import com.example.settlr.data.model.epochDayOf
import com.example.settlr.data.repository.withExpenses
import com.example.settlr.ui.screens.ActivityDirectionFilter
import com.example.settlr.ui.screens.ActivityEvent
import com.example.settlr.ui.screens.ActivityEventType
import com.example.settlr.ui.screens.ActivityFilter
import com.example.settlr.ui.screens.ActivityFilterCriteria
import com.example.settlr.ui.screens.buildActivitySections
import com.example.settlr.data.model.civilDateFromEpochDay
import com.example.settlr.ui.screens.computeEventDateLabel
import com.example.settlr.ui.screens.computeMonthSummary
import com.example.settlr.ui.screens.filterSections
import com.example.settlr.ui.screens.formatActivitySectionCountLabel
import com.example.settlr.ui.screens.formatDateRangeLabel
import com.example.settlr.ui.screens.formatEventDateAndTime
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
        val tsToday = parseActivitySortTimestamp("2026-11-19T18:00:00Z")
        val tsYesterday = parseActivitySortTimestamp("2026-11-18T10:00:00Z")
        val tsOlder = parseActivitySortTimestamp("2026-10-30T12:00:00Z")

        assertTrue("Today ($tsToday) must be greater than yesterday ($tsYesterday)", tsToday > tsYesterday)
        assertTrue("Yesterday ($tsYesterday) must be greater than older ($tsOlder)", tsYesterday > tsOlder)
    }

    @Test
    fun parseActivitySortTimestamp_handlesIsoVariantsAndReturnsZeroForInvalid() {
        val withTime = parseActivitySortTimestamp("2026-11-20T14:30:00Z")
        val dateOnly = parseActivitySortTimestamp("2026-11-20")
        assertTrue(withTime > 0L)
        assertTrue(dateOnly > 0L)

        // Invalid, non-ISO, or null returns 0L without fragile regex guessing
        assertEquals(0L, parseActivitySortTimestamp(null))
        assertEquals(0L, parseActivitySortTimestamp(""))
        assertEquals(0L, parseActivitySortTimestamp("random-string"))
        assertEquals(0L, parseActivitySortTimestamp("Dzisiaj"))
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
        val thirdPartySettlementEvent = ActivityEvent(
            id = "s2",
            type = ActivityEventType.SETTLEMENT_OBSERVED,
            title = "Rozliczenie: Michał → Kasia",
            subtitle = "Tatry"
        )

        // Only group events
        assertEquals("Grupa", formatActivitySectionCountLabel(listOf(groupEvent)))
        assertEquals("Grupa", formatActivitySectionCountLabel(listOf(groupEvent, groupEvent.copy(id = "m2"))))

        // Financial only
        assertEquals("1 transakcja", formatActivitySectionCountLabel(listOf(expenseEvent)))
        assertEquals("2 transakcje", formatActivitySectionCountLabel(listOf(expenseEvent, settlementEvent)))
        assertEquals("3 transakcje", formatActivitySectionCountLabel(listOf(expenseEvent, settlementEvent, thirdPartySettlementEvent)))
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
    fun payerRecognition_reliesOnModelDataWithoutTextHeuristics() {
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

        // Model says isPaidByUser = true -> recognized
        val expenseByUserExplicit = GroupExpenseItem("e1", "Bilety", "Dominik", "100 zł", "Dzisiaj", isPaidByUser = true)
        assertTrue(isExpensePaidByUser(expenseByUserExplicit))

        // Model says userPaidCents > 0 -> recognized
        val expenseByPaidCents = GroupExpenseItem("e2", "Obiad", "Ty", "50 zł", "Dzisiaj", userPaidCents = 5000L)
        assertTrue(isExpensePaidByUser(expenseByPaidCents))

        // Model says isPaidByUser = false and userPaidCents = 0 -> NOT recognized even if text matches user's name
        val expenseSameNameNotPaid = GroupExpenseItem("e3", "Paliwo", "Dominik", "200 zł", "Dzisiaj", isPaidByUser = false, userPaidCents = 0L)
        assertFalse(isExpensePaidByUser(expenseSameNameNotPaid))

        val expenseByOther = GroupExpenseItem("e4", "Hotel", "Tomek K.", "500 zł", "Dzisiaj", isPaidByUser = false)
        assertFalse(isExpensePaidByUser(expenseByOther))
    }

    @Test
    fun formatExpensePayerSubtitle_usesNeutralPhrasingWithoutGenderGuessing() {
        // User paid
        assertEquals("Tatry · Zapłacone przez Ciebie", formatExpensePayerSubtitle("Ty", isPaidByUser = true, groupName = "Tatry"))

        // Co-paid with user
        assertEquals(
            "Tatry · Współpłacone: Ty i Kasia",
            formatExpensePayerSubtitle("Ty i Kasia", isPaidByUser = true, groupName = "Tatry")
        )

        // Other payers: neutral "Płatnik: ..." regardless of gender ending (-a) or multiple payers
        assertEquals(
            "Tatry · Płatnik: Kasia M.",
            formatExpensePayerSubtitle("Kasia M.", isPaidByUser = false, groupName = "Tatry")
        )
        assertEquals(
            "Tatry · Płatnik: Ania",
            formatExpensePayerSubtitle("Ania", isPaidByUser = false, groupName = "Tatry")
        )
        assertEquals(
            "Tatry · Płatnik: Tomek K.",
            formatExpensePayerSubtitle("Tomek K.", isPaidByUser = false, groupName = "Tatry")
        )
        assertEquals(
            "Tatry · Płatnik: Kuba",
            formatExpensePayerSubtitle("Kuba", isPaidByUser = false, groupName = "Tatry")
        )
        assertEquals(
            "Tatry · Płatnik: Barnaba",
            formatExpensePayerSubtitle("Barnaba", isPaidByUser = false, groupName = "Tatry")
        )
        assertEquals(
            "Tatry · Płatnik: Kosma",
            formatExpensePayerSubtitle("Kosma", isPaidByUser = false, groupName = "Tatry")
        )
        assertEquals(
            "Tatry · Płatnik: Kasia i Tomek",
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
            isUserInvolved = false,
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
            isUserInvolved = true,
            currency = "PLN"
        )
        val display4 = resolveEventAmountDisplay(expenseSettled, group)
        assertEquals("0,00 zł", display4.amountText)
        assertEquals("Rozliczone", display4.amountSubtext)
        assertFalse(display4.isPositive)
        assertFalse(display4.isNegative)

        // 5. User net is null and user is not payer -> Neutral, never assumed as debt!
        val expenseNullNet = GroupExpenseItem(
            id = "e5",
            title = "Kino bez danych",
            paidBy = "Tomek",
            amount = "60,00 zł",
            date = "Dzisiaj",
            userNetCents = null,
            userPaidCents = null,
            userShareCents = null,
            isPaidByUser = false,
            isUserInvolved = false,
            currency = "PLN"
        )
        val display5 = resolveEventAmountDisplay(expenseNullNet, group)
        assertEquals("60,00 zł", display5.amountText)
        assertEquals("Brak Twojego udziału", display5.amountSubtext)
        assertFalse(display5.isPositive)
        assertFalse(display5.isNegative)
    }

    @Test
    fun withExpenses_marksNonParticipatingExpensesCorrectlyAndExcludesFromMonthSummary() {
        val baseState = GroupDashboardState(id = "g1", groupName = "Test", currency = "PLN")
        val expenseDto = com.example.settlr.data.remote.ExpenseDto(
            id = "e1",
            groupId = "g1",
            title = "Kino bez Ciebie",
            amount = java.math.BigDecimal("60.00"),
            currency = "PLN",
            paidBy = "u2",
            createdAt = "2026-12-15T10:00:00Z",
            splits = listOf(
                com.example.settlr.data.remote.ExpenseSplitDto(expenseId = "e1", userId = "u2", shareAmount = java.math.BigDecimal("30.00")),
                com.example.settlr.data.remote.ExpenseSplitDto(expenseId = "e1", userId = "u3", shareAmount = java.math.BigDecimal("30.00"))
            )
        )

        // Mapped with currentUserId = "u1" (who is neither payer nor split participant)
        val populatedState = baseState.withExpenses(
            expenses = listOf(expenseDto),
            currentUserId = "u1",
            userNames = emptyMap(),
            todayEpochDay = 20777L
        )

        val item = populatedState.expenses.first()
        assertEquals(0L, item.userNetCents)
        assertEquals(0L, item.userPaidCents)
        assertEquals(0L, item.userShareCents)
        assertFalse(item.isUserInvolved)

        // ActivityScreen timeline display
        val display = resolveEventAmountDisplay(item, populatedState)
        assertEquals("60,00 zł", display.amountText)
        assertEquals("Brak Twojego udziału", display.amountSubtext)
        assertFalse(display.isPositive)
        assertFalse(display.isNegative)

        // Monthly summary: must NOT count non-participating expenses towards user's total!
        val testCalendar = Calendar.getInstance().apply { set(2026, Calendar.DECEMBER, 15) }
        val summary = computeMonthSummary(
            profileSettings = UserProfileSettings(defaultCurrency = "PLN"),
            groups = listOf(populatedState),
            calendar = testCalendar
        )
        assertEquals("0,00", summary.primaryTotal.totalAmount)
    }

    @Test
    fun computeMonthSummary_separatesTotalsPerCurrencyWithoutConversion() {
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
                    userShareCents = 2500L, // 25 USD
                    currency = "USD"
                )
            )
        )

        val summary = computeMonthSummary(
            profileSettings = UserProfileSettings(defaultCurrency = "PLN"),
            groups = listOf(groupPln, groupUsd),
            calendar = testCalendar
        )

        // 1. Month label must be dynamic for December 2026
        assertEquals("Grudzień 2026", summary.monthLabel)

        // 2. Primary currency is PLN (100 PLN in current month, 50 in prev -> +100% vs lis)
        assertEquals("100,00", summary.primaryTotal.totalAmount)
        assertEquals("PLN", summary.primaryTotal.currency)
        assertEquals("+100%", summary.primaryTotal.percentChange)
        assertEquals("lis", summary.primaryTotal.comparedTo)
        assertTrue(summary.primaryTotal.isIncreased)

        // 3. Other currencies are kept separate without arbitrary conversion
        val usdTotal = summary.totals.firstOrNull { it.currency == "USD" }
        org.junit.Assert.assertNotNull(usdTotal)
        assertEquals("25,00", usdTotal?.totalAmount)
        assertEquals("USD", usdTotal?.currency)
    }

    @Test
    fun computeMonthSummary_putsDefaultCurrencyFirstEvenWhenNoSpending() {
        val testCalendar = Calendar.getInstance().apply {
            set(2026, Calendar.DECEMBER, 15)
        }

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
                    userShareCents = 5000L,
                    currency = "USD"
                )
            )
        )

        val summaryEur = computeMonthSummary(
            profileSettings = UserProfileSettings(defaultCurrency = "EUR"),
            groups = listOf(groupUsd),
            calendar = testCalendar
        )

        assertEquals("Grudzień 2026", summaryEur.monthLabel)
        // Primary currency is EUR (preferred by user)
        assertEquals("EUR", summaryEur.primaryTotal.currency)
        assertEquals("0,00", summaryEur.primaryTotal.totalAmount)

        // USD is tracked separately
        val usdTotal = summaryEur.totals.firstOrNull { it.currency == "USD" }
        org.junit.Assert.assertNotNull(usdTotal)
        assertEquals("50,00", usdTotal?.totalAmount)
        assertEquals("USD", usdTotal?.currency)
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
        assertEquals("200,00", summary.primaryTotal.totalAmount)
        assertNull(summary.primaryTotal.percentChange)
        assertNull(summary.primaryTotal.comparedTo)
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
    fun buildActivitySections_settlementTypes_distinguishesReceivedPaidAndThirdParty() {
        val group = GroupDashboardState(
            id = "g1",
            groupName = "Wyjazd",
            settlements = listOf(
                GroupSettlementItem(
                    id = "s1",
                    fromUserId = "u2",
                    toUserId = "current_user",
                    fromName = "Tomek",
                    toName = "Ty",
                    amount = "50,00 zł",
                    rawAmountCents = 5000L,
                    date = "Dzisiaj",
                    createdAt = "2026-11-20T10:00:00Z",
                    currency = "PLN",
                    isReceivedByMe = true,
                    isPaidByMe = false
                ),
                GroupSettlementItem(
                    id = "s2",
                    fromUserId = "current_user",
                    toUserId = "u3",
                    fromName = "Ty",
                    toName = "Kasia",
                    amount = "30,00 zł",
                    rawAmountCents = 3000L,
                    date = "Dzisiaj",
                    createdAt = "2026-11-20T09:00:00Z",
                    currency = "PLN",
                    isReceivedByMe = false,
                    isPaidByMe = true
                ),
                GroupSettlementItem(
                    id = "s3",
                    fromUserId = "u2",
                    toUserId = "u3",
                    fromName = "Tomek",
                    toName = "Kasia",
                    amount = "25,00 zł",
                    rawAmountCents = 2500L,
                    date = "Dzisiaj",
                    createdAt = "2026-11-20T08:00:00Z",
                    currency = "PLN",
                    isReceivedByMe = false,
                    isPaidByMe = false
                )
            )
        )

        val sections = buildActivitySections(listOf(group))
        assertEquals(1, sections.size)
        val events = sections.first().events
        assertEquals(3, events.size)

        // 1. Received settlement
        val received = events.first { it.id == "settlement_s1" }
        assertEquals(ActivityEventType.SETTLEMENT_RECEIVED, received.type)
        assertTrue(received.isPositive)
        assertFalse(received.isNegative)
        assertEquals("+50,00 zł", received.amountText)
        assertEquals("Otrzymano", received.amountSubtext)
        assertEquals("Spłata od: Tomek", received.title)

        // 2. Paid settlement
        val paid = events.first { it.id == "settlement_s2" }
        assertEquals(ActivityEventType.SETTLEMENT_PAID, paid.type)
        assertFalse(paid.isPositive)
        assertTrue(paid.isNegative)
        assertEquals("-30,00 zł", paid.amountText)
        assertEquals("Spłacono", paid.amountSubtext)
        assertEquals("Spłata dla: Kasia", paid.title)

        // 3. Third-party settlement (observed)
        val thirdParty = events.first { it.id == "settlement_s3" }
        assertEquals(ActivityEventType.SETTLEMENT_OBSERVED, thirdParty.type)
        assertFalse("Third-party settlement must not be marked positive", thirdParty.isPositive)
        assertFalse("Third-party settlement must not be marked negative", thirdParty.isNegative)
        assertEquals("25,00 zł", thirdParty.amountText)
        assertEquals("Rozliczone", thirdParty.amountSubtext)
        assertEquals("Rozliczenie: Tomek → Kasia", thirdParty.title)
    }

    @Test
    fun computeEventDateLabel_fallsBackToBezDatyInsteadOfDzisiaj() {
        // When raw timestamp is invalid or null, and fallback is blank -> returns "Bez daty"
        assertEquals("Bez daty", computeEventDateLabel(null, "", todayEpochDay = 20777L))
        assertEquals("Bez daty", computeEventDateLabel("", "   ", todayEpochDay = 20777L))
        assertEquals("Bez daty", computeEventDateLabel("invalid-date", "", todayEpochDay = 20777L))

        // When fallback label is provided, it is preserved
        assertEquals("12.10.2026", computeEventDateLabel(null, "12.10.2026", todayEpochDay = 20777L))
    }

    @Test
    fun computeMonthSummary_zeroPercentChangeHidesBadgeWithoutGreenZero() {
        val testCalendar = Calendar.getInstance().apply {
            set(2026, Calendar.DECEMBER, 15)
        }

        // 100 PLN in current month, exactly 100 PLN in previous month -> 0% diff
        val group = GroupDashboardState(
            id = "g1",
            currency = "PLN",
            expenses = listOf(
                GroupExpenseItem(
                    id = "e1",
                    title = "Grudzień",
                    paidBy = "Ty",
                    amount = "100,00 zł",
                    date = "15.12.2026",
                    createdAt = "2026-12-15T12:00:00Z",
                    userShareCents = 10000L,
                    currency = "PLN"
                ),
                GroupExpenseItem(
                    id = "e2",
                    title = "Listopad",
                    paidBy = "Ty",
                    amount = "100,00 zł",
                    date = "20.11.2026",
                    createdAt = "2026-11-20T12:00:00Z",
                    userShareCents = 10000L,
                    currency = "PLN"
                )
            )
        )

        val summary = computeMonthSummary(groups = listOf(group), calendar = testCalendar)
        assertEquals("100,00", summary.primaryTotal.totalAmount)
        assertNull("0% change should not show a percent badge", summary.primaryTotal.percentChange)
        assertFalse(summary.primaryTotal.isIncreased)
    }

    @Test
    fun buildActivitySections_acceptsInjectedTodayEpochDayForClockIndependence() {
        val fixedEpochDay = 20777L // Fixed test day
        val group = GroupDashboardState(
            id = "g1",
            groupName = "Test",
            expenses = listOf(
                GroupExpenseItem(
                    id = "e1",
                    title = "Zakupy",
                    paidBy = "Ty",
                    amount = "50,00 zł",
                    date = "Dzisiaj",
                    createdAt = "2026-11-20T10:00:00Z",
                    currency = "PLN"
                )
            )
        )

        val sections = buildActivitySections(listOf(group), todayEpochDay = fixedEpochDay)
        assertEquals(1, sections.size)
        // With todayEpochDay = fixedEpochDay, formatExpenseDate gives deterministic output
        val event = sections.first().events.first()
        assertTrue(event.timestamp.isNotBlank())
        assertEquals("20.11.2026, 10:00", event.displayDate)
        assertEquals(epochDayOf(2026, 11, 20), event.epochDay)
    }

    @Test
    fun computeEventDateLabel_usesCalendarAndWeekdaySystemInsteadOfDaysAgo() {
        val today = epochDayOf(2026, 11, 20) // Friday

        assertEquals(
            "Dzisiaj · 20 listopada 2026",
            computeEventDateLabel("2026-11-20T14:30:00Z", "", today)
        )
        assertEquals(
            "Wczoraj · 19 listopada 2026",
            computeEventDateLabel("2026-11-19T09:15:00Z", "", today)
        )
        assertEquals(
            "Wtorek, 17 listopada 2026",
            computeEventDateLabel("2026-11-17T18:00:00Z", "", today)
        )
        assertEquals(
            "12 października 2026",
            computeEventDateLabel("2026-10-12T10:00:00Z", "", today)
        )
    }

    @Test
    fun formatEventDateAndTime_andDateRangeLabel_formatCorrectly() {
        assertEquals("20.11.2026, 14:30", formatEventDateAndTime("2026-11-20T14:30:00Z"))
        assertEquals("20.11.2026", formatEventDateAndTime("2026-11-20"))
        assertEquals("Brak daty", formatEventDateAndTime(null, ""))

        assertEquals(Triple(1970, 1, 1), civilDateFromEpochDay(0L))
        assertEquals(Triple(2026, 11, 20), civilDateFromEpochDay(epochDayOf(2026, 11, 20)))

        val d1 = epochDayOf(2026, 11, 10)
        val d2 = epochDayOf(2026, 11, 20)
        val d3 = epochDayOf(2027, 1, 5)
        assertEquals("10.11.2026", formatDateRangeLabel(d1, d1))
        assertEquals("10.11 – 20.11.2026", formatDateRangeLabel(d1, d2))
        assertEquals("10.11.2026 – 05.01.2027", formatDateRangeLabel(d1, d3))
        assertEquals("", formatDateRangeLabel(null, null))
    }

    @Test
    fun filterSections_filtersByTypeDirectionGroupCategoryCurrencyDateRangeAndSearch() {
        val today = epochDayOf(2026, 11, 20)
        val groupPln = GroupDashboardState(
            id = "g-pln",
            groupName = "Tatry",
            currency = "PLN",
            expenses = listOf(
                GroupExpenseItem(
                    id = "e1",
                    title = "Zakupy",
                    paidBy = "Ty",
                    amount = "100,00 zł",
                    date = "",
                    category = "Jedzenie",
                    createdAt = "2026-11-20T12:00:00Z",
                    userNetCents = 5000L,
                    userPaidCents = 10000L,
                    userShareCents = 5000L,
                    currency = "PLN"
                ),
                GroupExpenseItem(
                    id = "e2",
                    title = "Paliwo",
                    paidBy = "Tomek",
                    amount = "200,00 zł",
                    date = "",
                    category = "Transport",
                    createdAt = "2026-11-10T08:00:00Z",
                    userNetCents = -10000L,
                    userPaidCents = 0L,
                    userShareCents = 10000L,
                    currency = "PLN"
                )
            ),
            settlements = listOf(
                GroupSettlementItem(
                    id = "s1",
                    fromUserId = "u2",
                    toUserId = "me",
                    fromName = "Tomek",
                    toName = "Ty",
                    amount = "50,00 zł",
                    rawAmountCents = 5000L,
                    date = "",
                    createdAt = "2026-11-15T16:30:00Z",
                    currency = "PLN",
                    isReceivedByMe = true
                )
            ),
            members = listOf(
                GroupMemberItem(
                    userId = "u3",
                    name = "Marta",
                    detail = "",
                    initials = "M",
                    joinedAt = "2026-11-18T11:00:00Z"
                )
            )
        )
        val groupEur = GroupDashboardState(
            id = "g-eur",
            groupName = "Rzym",
            currency = "EUR",
            expenses = listOf(
                GroupExpenseItem(
                    id = "e3",
                    title = "Pizza",
                    paidBy = "Marco",
                    amount = "40,00 €",
                    date = "",
                    category = "Jedzenie",
                    createdAt = "2026-11-19T20:00:00Z",
                    userNetCents = -2000L,
                    userPaidCents = 0L,
                    userShareCents = 2000L,
                    currency = "EUR"
                )
            )
        )

        val sections = buildActivitySections(listOf(groupPln, groupEur), todayEpochDay = today)

        // Filter by MEMBERS type
        val membersOnly = filterSections(sections, ActivityFilterCriteria(typeFilter = ActivityFilter.MEMBERS))
            .flatMap { it.events }
        assertEquals(listOf("member_join_g-pln_u3"), membersOnly.map { it.id })

        // Filter by date range [2026-11-15..2026-11-19] (inclusive)
        val dateFiltered = filterSections(
            sections,
            ActivityFilterCriteria(
                startEpochDay = epochDayOf(2026, 11, 15),
                endEpochDay = epochDayOf(2026, 11, 19)
            )
        ).flatMap { it.events }
        assertEquals(
            setOf("expense_e3", "member_join_g-pln_u3", "settlement_s1"),
            dateFiltered.map { it.id }.toSet()
        )

        // Filter by category + direction
        val foodNegative = filterSections(
            sections,
            ActivityFilterCriteria(
                category = "Jedzenie",
                directionFilter = ActivityDirectionFilter.NEGATIVE
            )
        ).flatMap { it.events }
        assertEquals(listOf("expense_e3"), foodNegative.map { it.id })

        // Filter by group + currency + positive direction
        val plnPositive = filterSections(
            sections,
            ActivityFilterCriteria(
                groupId = "g-pln",
                currency = "PLN",
                directionFilter = ActivityDirectionFilter.POSITIVE
            )
        ).flatMap { it.events }
        assertEquals(setOf("expense_e1", "settlement_s1"), plnPositive.map { it.id }.toSet())

        // Search by formatted date on card
        val searchByDate = filterSections(
            sections,
            ActivityFilterCriteria(query = "10.11.2026")
        ).flatMap { it.events }
        assertEquals(listOf("expense_e2"), searchByDate.map { it.id })
    }
}
