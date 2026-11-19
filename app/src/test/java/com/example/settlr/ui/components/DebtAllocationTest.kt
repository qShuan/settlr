package com.example.settlr.ui.components

import com.example.settlr.data.model.GroupDebtBreakdown
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DebtAllocationTest {

    private val trip = GroupDebtBreakdown(groupId = "trip", groupName = "Wyjazd", currency = "PLN", amountCents = -3000L)
    private val flat = GroupDebtBreakdown(groupId = "flat", groupName = "Mieszkanie", currency = "PLN", amountCents = -10000L)
    private val party = GroupDebtBreakdown(groupId = "party", groupName = "Impreza", currency = "PLN", amountCents = -500L)

    @Test
    fun noDebtGroups_returnsEmptyList() {
        assertTrue(calculateDebtAllocations(emptyList(), primaryGroupId = null, totalPaymentCents = 1000L).isEmpty())
    }

    @Test
    fun withoutPrimaryGroup_paysLargestDebtFirst() {
        val result = calculateDebtAllocations(listOf(trip, flat, party), primaryGroupId = null, totalPaymentCents = 11000L)

        assertEquals(listOf("flat", "trip", "party"), result.map { it.groupId })
        assertEquals(listOf(10000L, 1000L, 0L), result.map { it.allocatedCents })
    }

    @Test
    fun primaryGroup_isPaidFirstThenRestByDebtSize() {
        val result = calculateDebtAllocations(listOf(trip, flat, party), primaryGroupId = "party", totalPaymentCents = 4000L)

        assertEquals(listOf("party", "flat", "trip"), result.map { it.groupId })
        assertEquals(listOf(500L, 3500L, 0L), result.map { it.allocatedCents })
    }

    @Test
    fun paymentNeverExceedsDebtOfAGroup() {
        val result = calculateDebtAllocations(listOf(trip, party), primaryGroupId = "trip", totalPaymentCents = 99999L)

        assertEquals(listOf(3000L, 500L), result.map { it.allocatedCents })
        assertEquals(listOf(3000L, 500L), result.map { it.debtCents })
    }

    @Test
    fun negativePayment_allocatesNothing() {
        val result = calculateDebtAllocations(listOf(trip), primaryGroupId = null, totalPaymentCents = -100L)

        assertEquals(0L, result.single().allocatedCents)
    }

    @Test
    fun unknownPrimaryGroup_fallsBackToDebtSizeOrder() {
        val result = calculateDebtAllocations(listOf(trip, flat), primaryGroupId = "missing", totalPaymentCents = 500L)

        assertEquals(listOf("flat", "trip"), result.map { it.groupId })
        assertEquals(listOf(500L, 0L), result.map { it.allocatedCents })
    }

    @Test
    fun allocationKeepsGroupDetails() {
        val eurGroup = GroupDebtBreakdown(groupId = "g", groupName = "Rzym", emoji = "🍕", currency = "EUR", amountCents = -1250L)

        val allocation = calculateDebtAllocations(listOf(eurGroup), primaryGroupId = "g", totalPaymentCents = 1250L).single()

        assertEquals("Rzym", allocation.groupName)
        assertEquals("🍕", allocation.emoji)
        assertEquals("EUR", allocation.currency)
        assertEquals(1250L, allocation.allocatedCents)
    }
}
