package com.example.settlr.data.model

import java.util.PriorityQueue

/**
 * A single directed transfer needed to settle debts in a group.
 * [fromUserId] pays [amountCents] (always > 0) to [toUserId].
 */
data class SimplifiedTransfer(
    val fromUserId: String,
    val toUserId: String,
    val amountCents: Long
)

/**
 * Result of simplifying a group's debts, including before/after metrics for UI display.
 */
data class GroupDebtSimplification(
    val transfers: List<SimplifiedTransfer> = emptyList(),
    val rawTransfers: List<SimplifiedTransfer> = emptyList(),
    val rawTransfersCount: Int = rawTransfers.size,
    val rawTotalVolumeCents: Long = rawTransfers.sumOf { it.amountCents },
    val simplifiedTotalVolumeCents: Long = transfers.sumOf { it.amountCents }
) {
    /** How many individual transfers were eliminated compared to direct pairwise debts. */
    val savedTransfersCount: Int
        get() = (rawTransfersCount - transfers.size).coerceAtLeast(0)

    /** How many cents of redundant back-and-forth cash flow were eliminated. */
    val savedVolumeCents: Long
        get() = (rawTotalVolumeCents - simplifiedTotalVolumeCents).coerceAtLeast(0L)
}

/**
 * UI-ready representation of a single transfer in a group's simplified settlement plan.
 */
data class SimplifiedTransferItem(
    val groupId: String,
    val groupName: String,
    val groupEmoji: String,
    val fromUserId: String,
    val toUserId: String,
    val fromName: String,
    val toName: String,
    val amountCents: Long,
    val currency: String,
    val isFromCurrentUser: Boolean,
    val isToCurrentUser: Boolean
)

/**
 * Per-group summary of simplified transfers shown in the Settlements optimal-plan sheet.
 */
data class GroupSimplifiedPlan(
    val groupId: String,
    val groupName: String,
    val groupEmoji: String,
    val currency: String,
    val simplifyDebtsEnabled: Boolean,
    val simplificationPausedForFormerMembers: Boolean = false,
    val rawTransfersCount: Int,
    val transfers: List<SimplifiedTransferItem>,
    val savedVolumeCents: Long = 0L
) {
    val isSimplificationActive: Boolean
        get() = simplifyDebtsEnabled && !simplificationPausedForFormerMembers

    val savedTransfersCount: Int
        get() = if (isSimplificationActive) {
            (rawTransfersCount - transfers.size).coerceAtLeast(0)
        } else {
            0
        }
}

/**
 * Minimum-cash-flow debt simplification algorithm operating strictly in cents.
 *
 * Given each group member's net balance (`paid - shares + settledBy - settledTo`):
 * 1. Exact 1-to-1 debtor/creditor pairs (`-debt == +credit`) are matched first (provably optimal).
 * 2. When at most [EXACT_DP_MAX_PARTICIPANTS] non-zero members remain and their balances sum to 0,
 *    an O(k * 2^k) bitmask DP finds the maximum partition into disjoint zero-sum subsets, producing
 *    the mathematically minimum number of transfers (`k - maxSubsets`).
 * 3. For larger groups, a deterministic max-debtor / max-creditor greedy matcher settles all debts
 *    in at most `k - 1` transfers.
 *
 * Tie-breaking always uses [userId] lexicographical order so every member's device computes the
 * exact same set of transfers from identical expenses and settlements.
 */
object DebtSimplifier {

    private const val EXACT_DP_MAX_PARTICIPANTS = 12

    private data class LedgerEntry(val userId: String, val amountCents: Long)

    /**
     * Simplifies [netBalancesCents] (positive = owed money, negative = owes money) into a minimal
     * list of directed transfers that brings every participant's net balance to zero.
     */
    fun simplify(netBalancesCents: Map<String, Long>): List<SimplifiedTransfer> {
        val nonZero = netBalancesCents.entries
            .filter { it.value != 0L }
            .sortedBy { it.key }
        if (nonZero.size < 2) return emptyList()

        val transfers = mutableListOf<SimplifiedTransfer>()

        // Step 1: Match exact debtor/creditor pairs (-d == +c). This is strictly optimal because
        // no zero-sum subset can have fewer than 2 elements.
        val debtorsByAmount = sortedMapOf<Long, ArrayDeque<String>>(reverseOrder())
        val creditorsByAmount = sortedMapOf<Long, ArrayDeque<String>>(reverseOrder())

        for ((userId, balance) in nonZero) {
            if (balance < 0L) {
                debtorsByAmount.getOrPut(-balance) { ArrayDeque() }.addLast(userId)
            } else {
                creditorsByAmount.getOrPut(balance) { ArrayDeque() }.addLast(userId)
            }
        }

        val commonAmounts = debtorsByAmount.keys.intersect(creditorsByAmount.keys).sortedDescending()
        for (amount in commonAmounts) {
            val dQueue = debtorsByAmount[amount] ?: continue
            val cQueue = creditorsByAmount[amount] ?: continue
            while (dQueue.isNotEmpty() && cQueue.isNotEmpty()) {
                transfers += SimplifiedTransfer(
                    fromUserId = dQueue.removeFirst(),
                    toUserId = cQueue.removeFirst(),
                    amountCents = amount
                )
            }
        }

        val remaining = mutableListOf<LedgerEntry>()
        debtorsByAmount.forEach { (amount, ids) ->
            ids.forEach { remaining += LedgerEntry(it, -amount) }
        }
        creditorsByAmount.forEach { (amount, ids) ->
            ids.forEach { remaining += LedgerEntry(it, amount) }
        }
        remaining.sortBy { it.userId }

        if (remaining.size >= 2) {
            val totalSum = remaining.sumOf { it.amountCents }
            if (totalSum == 0L && remaining.size <= EXACT_DP_MAX_PARTICIPANTS) {
                val subsets = partitionIntoMaxZeroSumSubsets(remaining)
                for (subset in subsets) {
                    transfers += settleGreedy(subset)
                }
            } else {
                transfers += settleGreedy(remaining)
            }
        }

        return transfers.sortedWith(
            compareByDescending<SimplifiedTransfer> { it.amountCents }
                .thenBy { it.fromUserId }
                .thenBy { it.toUserId }
        )
    }

    /**
     * Projects [transfers] onto the perspective of [currentUserId]:
     * positive = that user owes [currentUserId], negative = [currentUserId] owes that user.
     */
    fun balancesForUser(
        transfers: List<SimplifiedTransfer>,
        currentUserId: String?
    ): Map<String, Long> {
        if (currentUserId == null) return emptyMap()
        val result = linkedMapOf<String, Long>()
        for (transfer in transfers) {
            when {
                transfer.toUserId == currentUserId && transfer.fromUserId != currentUserId -> {
                    result[transfer.fromUserId] = (result[transfer.fromUserId] ?: 0L) + transfer.amountCents
                }
                transfer.fromUserId == currentUserId && transfer.toUserId != currentUserId -> {
                    result[transfer.toUserId] = (result[transfer.toUserId] ?: 0L) - transfer.amountCents
                }
            }
        }
        return result
    }

    /**
     * Partitions [entries] (whose balances sum to 0) into the maximum number of disjoint non-empty
     * zero-sum subsets in O(k * 2^k) time using sequential prefix-zero bitmask DP.
     */
    private fun partitionIntoMaxZeroSumSubsets(entries: List<LedgerEntry>): List<List<LedgerEntry>> {
        val k = entries.size
        val totalMasks = 1 shl k
        val subsetSum = LongArray(totalMasks)
        for (mask in 1 until totalMasks) {
            val lsb = mask and -mask
            val idx = Integer.numberOfTrailingZeros(lsb)
            subsetSum[mask] = subsetSum[mask xor lsb] + entries[idx].amountCents
        }

        val dp = IntArray(totalMasks)
        val parent = IntArray(totalMasks) { -1 }

        for (mask in 1 until totalMasks) {
            var best = -1
            var bestPrev = -1
            var bits = mask
            while (bits != 0) {
                val lsb = bits and -bits
                val prev = mask xor lsb
                if (dp[prev] > best) {
                    best = dp[prev]
                    bestPrev = prev
                }
                bits = bits xor lsb
            }
            dp[mask] = best + if (subsetSum[mask] == 0L) 1 else 0
            parent[mask] = bestPrev
        }

        // Reconstruct subsets by walking back from fullMask and splitting whenever subsetSum == 0.
        val subsets = mutableListOf<List<LedgerEntry>>()
        var cur = totalMasks - 1
        val currentGroup = mutableListOf<LedgerEntry>()
        while (cur != 0) {
            val prev = parent[cur]
            val addedBit = cur xor prev
            val idx = Integer.numberOfTrailingZeros(addedBit)
            currentGroup += entries[idx]
            cur = prev
            if (subsetSum[cur] == 0L) {
                subsets += currentGroup.toList()
                currentGroup.clear()
            }
        }
        if (currentGroup.isNotEmpty()) {
            subsets += currentGroup.toList()
        }
        return subsets
    }

    /**
     * Settles [entries] by repeatedly matching the largest remaining debtor with the largest
     * remaining creditor (tie-broken by userId ascending).
     */
    private fun settleGreedy(entries: List<LedgerEntry>): List<SimplifiedTransfer> {
        val comparator = compareByDescending<LedgerEntry> { it.amountCents }.thenBy { it.userId }
        val debtors = PriorityQueue(comparator)
        val creditors = PriorityQueue(comparator)

        for (entry in entries) {
            when {
                entry.amountCents < 0L -> debtors.add(LedgerEntry(entry.userId, -entry.amountCents))
                entry.amountCents > 0L -> creditors.add(LedgerEntry(entry.userId, entry.amountCents))
            }
        }

        val result = mutableListOf<SimplifiedTransfer>()
        while (debtors.isNotEmpty() && creditors.isNotEmpty()) {
            val debtor = debtors.poll()!!
            val creditor = creditors.poll()!!
            val settled = minOf(debtor.amountCents, creditor.amountCents)
            if (settled > 0L) {
                result += SimplifiedTransfer(
                    fromUserId = debtor.userId,
                    toUserId = creditor.userId,
                    amountCents = settled
                )
            }
            val remDebt = debtor.amountCents - settled
            val remCredit = creditor.amountCents - settled
            if (remDebt > 0L) debtors.add(LedgerEntry(debtor.userId, remDebt))
            if (remCredit > 0L) creditors.add(LedgerEntry(creditor.userId, remCredit))
        }
        return result
    }
}
