package com.example.settlr.data.model

import com.example.settlr.data.remote.ExpenseDto
import com.example.settlr.data.remote.ExpensePayerDto
import com.example.settlr.data.remote.ExpenseSplitDto
import com.example.settlr.data.remote.SettlementDto
import com.example.settlr.data.repository.effectiveNetBalanceCents
import com.example.settlr.data.repository.groupNetBalancesCents
import com.example.settlr.data.repository.payableToCreditorsCents
import com.example.settlr.data.repository.simplifyGroupDebts
import com.example.settlr.data.repository.withExpenses
import com.example.settlr.ui.components.formatTransfersLabel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigDecimal

class DebtSimplifierTest {

    private fun expense(
        id: String,
        paidBy: String,
        amount: String,
        splits: Map<String, String>,
        payers: Map<String, String>? = null
    ) = ExpenseDto(
        id = id,
        groupId = "g1",
        paidBy = paidBy,
        title = "Wydatek $id",
        amount = BigDecimal(amount),
        currency = "PLN",
        payers = payers?.map { (u, a) -> ExpensePayerDto(expenseId = id, userId = u, amount = BigDecimal(a)) },
        splits = splits.map { (u, s) -> ExpenseSplitDto(expenseId = id, userId = u, shareAmount = BigDecimal(s)) }
    )

    private fun settlement(from: String, to: String, amount: String, status: String = "settled") = SettlementDto(
        id = "s-$from-$to-$amount",
        groupId = "g1",
        fromUserId = from,
        toUserId = to,
        amount = BigDecimal(amount),
        currency = "PLN",
        status = status,
        settledAt = if (status == "settled") "2026-11-28T12:00:00Z" else null
    )

    /** Verifies that applying [transfers] settles every balance in [initialNet] to exactly zero. */
    private fun assertSettlesAllBalances(
        initialNet: Map<String, Long>,
        transfers: List<SimplifiedTransfer>
    ) {
        val remaining = initialNet.toMutableMap()
        for (t in transfers) {
            assertTrue("Amount must be positive: $t", t.amountCents > 0L)
            assertTrue("Self-transfer forbidden: $t", t.fromUserId != t.toUserId)
            remaining[t.fromUserId] = (remaining[t.fromUserId] ?: 0L) + t.amountCents
            remaining[t.toUserId] = (remaining[t.toUserId] ?: 0L) - t.amountCents
        }
        remaining.forEach { (user, balance) ->
            assertEquals("User $user should be settled to 0", 0L, balance)
        }
    }

    @Test
    fun simplifyGroupDebts_jaAdrianZosiaCycle_reducesThreeTransfersToSingleTenPlnTransfer() {
        // Ja owes Adrian 30 zł, Adrian owes Zosia 20 zł, Zosia owes Ja 30 zł
        val expenses = listOf(
            expense("e1", paidBy = "adrian", amount = "30.00", splits = mapOf("ja" to "30.00")),
            expense("e2", paidBy = "zosia", amount = "20.00", splits = mapOf("adrian" to "20.00")),
            expense("e3", paidBy = "ja", amount = "30.00", splits = mapOf("zosia" to "30.00"))
        )

        val result = simplifyGroupDebts(expenses, emptyList())

        assertEquals(3, result.rawTransfersCount)
        assertEquals(8000L, result.rawTotalVolumeCents)
        assertEquals(
            listOf(SimplifiedTransfer(fromUserId = "zosia", toUserId = "adrian", amountCents = 1000L)),
            result.transfers
        )
        assertEquals(2, result.savedTransfersCount)
        assertEquals(1000L, result.simplifiedTotalVolumeCents)
        assertEquals(7000L, result.savedVolumeCents)

        // Perspective of each member
        assertTrue(DebtSimplifier.balancesForUser(result.transfers, "ja").isEmpty())
        assertEquals(mapOf("zosia" to 1000L), DebtSimplifier.balancesForUser(result.transfers, "adrian"))
        assertEquals(mapOf("adrian" to -1000L), DebtSimplifier.balancesForUser(result.transfers, "zosia"))

        // Once Zosia pays Adrian 10 zł and Adrian approves, everyone is settled to 0
        val afterSettlement = simplifyGroupDebts(
            expenses,
            listOf(settlement(from = "zosia", to = "adrian", amount = "10.00"))
        )
        assertTrue(afterSettlement.transfers.isEmpty())
        assertTrue(groupNetBalancesCents(expenses, listOf(settlement("zosia", "adrian", "10.00"))).values.all { it == 0L })
    }

    @Test
    fun simplifyGroupDebts_equalCycle_eliminatesAllTransfers() {
        val expenses = listOf(
            expense("e1", paidBy = "b", amount = "50.00", splits = mapOf("a" to "50.00")),
            expense("e2", paidBy = "c", amount = "50.00", splits = mapOf("b" to "50.00")),
            expense("e3", paidBy = "a", amount = "50.00", splits = mapOf("c" to "50.00"))
        )

        val result = simplifyGroupDebts(expenses, emptyList())

        assertEquals(3, result.rawTransfersCount)
        assertTrue(result.transfers.isEmpty())
        assertEquals(3, result.savedTransfersCount)
    }

    @Test
    fun simplifyGroupDebts_chainDebt_collapsesMiddleman() {
        // A owes B 40 zł, B owes C 40 zł -> A pays C 40 zł directly
        val expenses = listOf(
            expense("e1", paidBy = "b", amount = "40.00", splits = mapOf("a" to "40.00")),
            expense("e2", paidBy = "c", amount = "40.00", splits = mapOf("b" to "40.00"))
        )

        val result = simplifyGroupDebts(expenses, emptyList())

        assertEquals(2, result.rawTransfersCount)
        assertEquals(
            listOf(SimplifiedTransfer(fromUserId = "a", toUserId = "c", amountCents = 4000L)),
            result.transfers
        )
        assertEquals(1, result.savedTransfersCount)
    }

    @Test
    fun simplify_exactSubsetDpBeatsNaiveMaxGreedy() {
        // Classic 6-person case with no 1-to-1 exact pair:
        // Optimal partition is {A(-40), E(+25), F(+15)} and {B(-30), C(-20), D(+50)} -> 4 transfers.
        // Naive max-debtor/max-creditor greedy produces 5 transfers.
        val net = mapOf(
            "a" to -4000L,
            "b" to -3000L,
            "c" to -2000L,
            "d" to 5000L,
            "e" to 2500L,
            "f" to 1500L
        )

        val transfers = DebtSimplifier.simplify(net)

        assertEquals(4, transfers.size)
        assertSettlesAllBalances(net, transfers)
    }

    @Test
    fun simplify_exactPairsAreMatchedDirectly() {
        val net = mapOf(
            "d1" to -2500L,
            "d2" to -1500L,
            "c1" to 2500L,
            "c2" to 1500L
        )

        val transfers = DebtSimplifier.simplify(net)

        assertEquals(
            listOf(
                SimplifiedTransfer("d1", "c1", 2500L),
                SimplifiedTransfer("d2", "c2", 1500L)
            ),
            transfers
        )
        assertSettlesAllBalances(net, transfers)
    }

    @Test
    fun simplify_largeGroupBeyondDpThreshold_usesDeterministicGreedyFallback() {
        // 18 non-zero participants with no exact pairs -> exercises greedy fallback (> 12)
        val net = linkedMapOf<String, Long>()
        var sum = 0L
        for (i in 1..9) {
            val debt = -(i * 100L + 13L)
            net["debtor_%02d".format(i)] = debt
            sum += debt
        }
        // Distribute -sum across 9 creditors with distinct amounts avoiding exact matches
        var remainingCredit = -sum
        for (i in 1..8) {
            val credit = i * 100L + 29L
            net["creditor_%02d".format(i)] = credit
            remainingCredit -= credit
        }
        net["creditor_09"] = remainingCredit

        val transfersA = DebtSimplifier.simplify(net)
        val reversedInput = net.entries.reversed().associate { it.key to it.value }
        val transfersB = DebtSimplifier.simplify(reversedInput)

        assertEquals("Algorithm must be deterministic regardless of map order", transfersA, transfersB)
        assertTrue("Must settle in at most n-1 transfers", transfersA.size <= net.size - 1)
        assertSettlesAllBalances(net, transfersA)
    }

    @Test
    fun simplifyGroupDebts_multiPayerAndPartialSettlement_remainExactInCents() {
        val expenses = listOf(
            // 100.00 paid by a (60) and b (40), split 3 ways (33.34, 33.33, 33.33)
            expense(
                id = "e1",
                paidBy = "a",
                amount = "100.00",
                payers = mapOf("a" to "60.00", "b" to "40.00"),
                splits = mapOf("a" to "33.34", "b" to "33.33", "c" to "33.33")
            )
        )
        // Net before settlement: a = +2666, b = +667, c = -3333
        // c pays a 10.00 (settled) and 5.00 (pending - ignored)
        val settlements = listOf(
            settlement(from = "c", to = "a", amount = "10.00", status = "settled"),
            settlement(from = "c", to = "a", amount = "5.00", status = "pending")
        )

        val net = groupNetBalancesCents(expenses, settlements)
        val result = simplifyGroupDebts(expenses, settlements)

        assertEquals(mapOf("a" to 1666L, "b" to 667L, "c" to -2333L), net)
        assertEquals(
            listOf(
                SimplifiedTransfer("c", "a", 1666L),
                SimplifiedTransfer("c", "b", 667L)
            ),
            result.transfers
        )
        assertSettlesAllBalances(net, result.transfers)
    }

    @Test
    fun withExpenses_respectsSimplifyDebtsToggle() {
        val expenses = listOf(
            expense("e1", paidBy = "adrian", amount = "30.00", splits = mapOf("ja" to "30.00")),
            expense("e2", paidBy = "zosia", amount = "20.00", splits = mapOf("adrian" to "20.00")),
            expense("e3", paidBy = "ja", amount = "30.00", splits = mapOf("zosia" to "30.00"))
        )
        val names = mapOf("adrian" to "Adrian", "zosia" to "Zosia")
        val today = epochDayOf(2026, 11, 28)

        val simplifiedGroup = GroupDashboardState(id = "g1", currency = "PLN", simplifyDebts = true)
            .withExpenses(expenses, "ja", names, today)
        assertEquals(0.0, simplifiedGroup.userBalance, 0.001)
        assertEquals(3, simplifiedGroup.rawTransfersCount)
        assertEquals(1, simplifiedGroup.simplifiedTransfers.size)
        assertEquals(2, simplifiedGroup.savedTransfersCount)
        assertEquals(7000L, simplifiedGroup.savedVolumeCents)
        assertEquals("Zosia", simplifiedGroup.simplifiedTransfers.single().fromName)
        assertEquals("Adrian", simplifiedGroup.simplifiedTransfers.single().toName)
        assertEquals(1000L, simplifiedGroup.simplifiedTransfers.single().amountCents)
        assertTrue(simplifiedGroup.balances.all { it.isSettled })

        val rawGroup = GroupDashboardState(id = "g1", currency = "PLN", simplifyDebts = false)
            .withExpenses(expenses, "ja", names, today)
        assertEquals(0.0, rawGroup.userBalance, 0.001)
        assertEquals(0, rawGroup.savedTransfersCount)
        assertEquals(0L, rawGroup.savedVolumeCents)
        assertEquals(mapOf("adrian" to -3000L, "zosia" to 3000L), effectiveNetBalanceCents(expenses, emptyList(), "ja", simplifyDebts = false))
        assertEquals(2, rawGroup.balances.count { !it.isSettled })
    }

    @Test
    fun simplifyGroupDebts_chainWithSameTransferCount_stillSavesCashFlowVolume() {
        // u1 owes me 30 zł, me owes u2 70 zł -> raw: 2 transfers (100 zł volume)
        // simplified: me -> u2 40 zł, u1 -> u2 30 zł -> 2 transfers (70 zł volume), savedVolume = 30 zł
        val expenses = listOf(
            expense("e1", paidBy = "me", amount = "90.00", splits = mapOf("me" to "30.00", "u1" to "30.00", "u2" to "30.00")),
            expense("e2", paidBy = "u2", amount = "200.00", splits = mapOf("me" to "100.00", "u2" to "100.00"))
        )

        val result = simplifyGroupDebts(expenses, emptyList())

        assertEquals(2, result.rawTransfersCount)
        assertEquals(2, result.transfers.size)
        assertEquals(0, result.savedTransfersCount)
        assertEquals(10000L, result.rawTotalVolumeCents)
        assertEquals(7000L, result.simplifiedTotalVolumeCents)
        assertEquals(3000L, result.savedVolumeCents)

        val names = mapOf("u1" to "Ania", "u2" to "Bartek")
        val today = epochDayOf(2026, 11, 29)
        val dashboard = GroupDashboardState(
            id = "g1",
            currency = "PLN",
            simplifyDebts = true,
            memberUserIds = listOf("me", "u1", "u2")
        ).withExpenses(expenses, "me", names, today)
        assertEquals(0, dashboard.savedTransfersCount)
        assertTrue(dashboard.simplificationChangesTransfers)

        val unchanged = GroupDashboardState(
            id = "g2",
            currency = "PLN",
            simplifyDebts = true,
            memberUserIds = listOf("me", "u1")
        ).withExpenses(
            listOf(expense("e3", paidBy = "u1", amount = "50.00", splits = mapOf("me" to "50.00"))),
            "me",
            names,
            today
        )
        assertFalse(unchanged.simplificationChangesTransfers)
    }

    @Test
    fun formatTransfersLabel_handlesPolishPluralization() {
        assertEquals("0 przelewów", formatTransfersLabel(0))
        assertEquals("1 przelew", formatTransfersLabel(1))
        assertEquals("2 przelewy", formatTransfersLabel(2))
        assertEquals("4 przelewy", formatTransfersLabel(4))
        assertEquals("5 przelewów", formatTransfersLabel(5))
        assertEquals("12 przelewów", formatTransfersLabel(12))
        assertEquals("14 przelewów", formatTransfersLabel(14))
        assertEquals("22 przelewy", formatTransfersLabel(22))
        assertEquals("25 przelewów", formatTransfersLabel(25))
    }

    @Test
    fun payableToCreditorsCents_pendingToB_blocksDoublePayWhenNewExpenseShiftsPlanToC() {
        // A owes B 30 zł, A submits pending 30 zł to B, then C pays 30 zł for B -> plan shifts to A -> C 30 zł
        val expenses = listOf(
            expense("e1", paidBy = "b", amount = "30.00", splits = mapOf("a" to "30.00")),
            expense("e2", paidBy = "c", amount = "30.00", splits = mapOf("b" to "30.00"))
        )
        val pending = listOf(settlement(from = "a", to = "b", amount = "30.00", status = "pending"))

        assertEquals(mapOf("c" to -3000L, "b" to 0L), effectiveNetBalanceCents(expenses, emptyList(), "a", simplifyDebts = true))
        assertTrue(payableToCreditorsCents(expenses, pending, "a", simplifyDebts = true).isEmpty())
    }

    @Test
    fun payableToCreditorsCents_partialPendingToB_reducesPayableToShiftedCreditorC() {
        // A owes B 30 zł, A submits pending 10 zł to B, then C pays 30 zł for B -> A can pay C at most 20 zł
        val expenses = listOf(
            expense("e1", paidBy = "b", amount = "30.00", splits = mapOf("a" to "30.00")),
            expense("e2", paidBy = "c", amount = "30.00", splits = mapOf("b" to "30.00"))
        )
        val pending = listOf(settlement(from = "a", to = "b", amount = "10.00", status = "pending"))

        assertEquals(mapOf("c" to 2000L), payableToCreditorsCents(expenses, pending, "a", simplifyDebts = true))
    }

    @Test
    fun payableToCreditorsCents_anotherMembersSettlementShiftsPlan_blocksDoublePay() {
        // B paid 60 (A: 30, D: 30), C paid 30 (B: 30). A submits pending A -> B 30.
        // Then D settles 30 to B (approved), shifting A's official transfer to A -> C 30.
        val expenses = listOf(
            expense("e1", paidBy = "b", amount = "60.00", splits = mapOf("a" to "30.00", "d" to "30.00")),
            expense("e2", paidBy = "c", amount = "30.00", splits = mapOf("b" to "30.00"))
        )
        val settlements = listOf(
            settlement(from = "a", to = "b", amount = "30.00", status = "pending"),
            settlement(from = "d", to = "b", amount = "30.00", status = "settled")
        )

        assertEquals(mapOf("c" to -3000L, "b" to 0L), effectiveNetBalanceCents(expenses, settlements, "a", simplifyDebts = true))
        assertTrue(payableToCreditorsCents(expenses, settlements, "a", simplifyDebts = true).isEmpty())
    }

    @Test
    fun withExpenses_formerMemberWithOpenBalance_fallsBackToPairwiseSoDebtDoesNotShiftToNonMember() {
        // A owes B 30 zł, B owes C 30 zł, and C has already left the group (active members: A, B)
        val expenses = listOf(
            expense("e1", paidBy = "b", amount = "30.00", splits = mapOf("a" to "30.00")),
            expense("e2", paidBy = "c", amount = "30.00", splits = mapOf("b" to "30.00"))
        )
        val names = mapOf("b" to "Bartek", "c" to "Celina")
        val today = epochDayOf(2026, 11, 29)

        val result = GroupDashboardState(
            id = "g1",
            currency = "PLN",
            simplifyDebts = true,
            memberUserIds = listOf("a", "b")
        ).withExpenses(expenses, "a", names, today)

        assertTrue(result.simplificationPausedForFormerMembers)
        assertFalse(result.isSimplificationActive)
        assertEquals(0, result.savedTransfersCount)
        assertEquals(0L, result.savedVolumeCents)
        // A still owes active member B 30 zł (pairwise), NOT former member C
        assertEquals(listOf("b" to "-30,00 zł"), result.balances.map { it.id to it.amountText })
    }

    @Test
    fun withExpenses_formerMemberWithZeroBalance_keepsSimplificationActive() {
        // Former member "ex" settled to 0 before leaving; cycle among active {ja, adrian, zosia} still simplifies
        val expenses = listOf(
            expense("e0", paidBy = "ja", amount = "20.00", splits = mapOf("ex" to "20.00")),
            expense("e1", paidBy = "adrian", amount = "30.00", splits = mapOf("ja" to "30.00")),
            expense("e2", paidBy = "zosia", amount = "20.00", splits = mapOf("adrian" to "20.00")),
            expense("e3", paidBy = "ja", amount = "30.00", splits = mapOf("zosia" to "30.00"))
        )
        val settlements = listOf(settlement(from = "ex", to = "ja", amount = "20.00", status = "settled"))
        val names = mapOf("adrian" to "Adrian", "zosia" to "Zosia", "ex" to "Były")
        val today = epochDayOf(2026, 11, 29)

        val result = GroupDashboardState(
            id = "g1",
            currency = "PLN",
            simplifyDebts = true,
            memberUserIds = listOf("ja", "adrian", "zosia")
        ).withExpenses(expenses, "ja", names, today, settlements = settlements)

        assertFalse(result.simplificationPausedForFormerMembers)
        assertTrue(result.isSimplificationActive)
        assertEquals(1, result.simplifiedTransfers.size)
        assertEquals("zosia", result.simplifiedTransfers.single().fromUserId)
        assertEquals("adrian", result.simplifiedTransfers.single().toUserId)
    }

    @Test
    fun rawPairwiseTransfers_multiPayerFractionalShares_matchGroupNetBalancesExactly() {
        // 3 payers each paid 1.00 zł (3.00 total), 3 consumers each owe 1.00 zł.
        // Per-pair HALF_UP rounding would lose 1 gr per consumer; exact 2D distribution keeps 0 gr drift.
        val expenses = listOf(
            expense(
                id = "e1",
                paidBy = "a",
                amount = "3.00",
                payers = mapOf("a" to "1.00", "b" to "1.00", "c" to "1.00"),
                splits = mapOf("d" to "1.00", "e" to "1.00", "f" to "1.00")
            )
        )

        val groupNet = groupNetBalancesCents(expenses, emptyList())
        val raw = com.example.settlr.data.repository.rawPairwiseTransfers(expenses, emptyList())

        val pairwiseNet = mutableMapOf<String, Long>()
        for (t in raw) {
            pairwiseNet[t.fromUserId] = (pairwiseNet[t.fromUserId] ?: 0L) - t.amountCents
            pairwiseNet[t.toUserId] = (pairwiseNet[t.toUserId] ?: 0L) + t.amountCents
        }
        assertEquals(groupNet, pairwiseNet)
    }

    @Test
    fun withExpenses_expenseWithoutSplits_keepsUserBalanceConsistentWithGroupNet() {
        val expenses = listOf(
            expense("e1", paidBy = "me", amount = "50.00", splits = emptyMap())
        )
        val result = GroupDashboardState(id = "g1", currency = "PLN", simplifyDebts = true)
            .withExpenses(expenses, "me", emptyMap(), epochDayOf(2026, 11, 29))

        assertEquals(50.0, result.totalGroupExpenses, 0.001)
        assertEquals(50.0, result.userContributions, 0.001)
        assertEquals(0.0, result.userBalance, 0.001)
        assertTrue(result.simplifiedTransfers.isEmpty())
    }
}
