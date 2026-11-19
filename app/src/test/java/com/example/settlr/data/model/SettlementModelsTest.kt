package com.example.settlr.data.model

import com.example.settlr.data.remote.SettlementDto
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigDecimal

class SettlementModelsTest {

    private fun group(id: String, cents: Long) =
        GroupDebtBreakdown(groupId = id, groupName = id, currency = "PLN", amountCents = cents)

    private fun sent(groupId: String, amount: String) = SettlementDto(
        id = "s_$groupId$amount", groupId = groupId, fromUserId = "me", toUserId = "u1",
        amount = BigDecimal(amount), status = "pending"
    )

    private fun person(breakdowns: List<GroupDebtBreakdown>, outgoing: List<SettlementDto> = emptyList()) =
        SettlementPersonItem(
            userId = "u1", name = "Ola", initials = "O",
            totalBalanceCents = breakdowns.sumOf { it.amountCents },
            groupBreakdowns = breakdowns,
            outgoingPendingSettlements = outgoing
        )

    @Test
    fun payableGroups_withoutPendingPayments_areTheGroupsWithDebt() {
        val result = person(listOf(group("g1", -4000L), group("g2", 1500L))).payableGroups()

        assertEquals(listOf("g1" to -4000L), result.map { it.groupId to it.amountCents })
    }

    @Test
    fun payableGroups_subtractPendingPaymentsPerGroup() {
        val item = person(
            listOf(group("g1", -4000L), group("g2", -1000L)),
            outgoing = listOf(sent("g1", "15.00"), sent("g1", "5.00"))
        )

        assertEquals(listOf("g1" to -2000L, "g2" to -1000L), item.payableGroups().map { it.groupId to it.amountCents })
        assertEquals(2000L, item.outgoingPendingCents)
    }

    @Test
    fun payableGroups_dropGroupsFullyCoveredByPendingPayments() {
        val item = person(
            listOf(group("g1", -4000L)),
            outgoing = listOf(sent("g1", "40.00"))
        )

        assertTrue(item.payableGroups().isEmpty())
    }

    @Test
    fun payableGroups_pendingPaymentInAnotherGroupDoesNotReduceDebt() {
        val item = person(
            listOf(group("g1", -4000L)),
            outgoing = listOf(sent("g2", "10.00"))
        )

        assertEquals(-4000L, item.payableGroups().single().amountCents)
    }
}
