package com.example.settlr.data.model

import java.math.BigDecimal
import java.math.RoundingMode

/** How an expense amount is divided between participants. [apiValue] is stored in expenses.split_method. */
enum class SplitMethod(val apiValue: String) {
    EQUAL("equal"),
    EXACT("exact"),
    PERCENT("percent"),
    SHARES("shares"),
    ADJUSTMENT("adjustment"),
    ITEMIZED("itemized");

    /** Whether a group can store this method as its default split ([GroupSplitRule]). */
    val canBeGroupDefault: Boolean
        get() = this == EQUAL || this == PERCENT || this == SHARES

    companion object {
        fun fromApi(value: String?): SplitMethod? = entries.firstOrNull { it.apiValue == value }
    }
}

/** Per-method input for [ExpenseSplitCalculator]. Map iteration order decides who gets leftover cents. */
sealed interface SplitInput {
    val method: SplitMethod

    data class Equal(val userIds: List<String>) : SplitInput {
        override val method get() = SplitMethod.EQUAL
    }

    data class Exact(val amountsCents: Map<String, Long>) : SplitInput {
        override val method get() = SplitMethod.EXACT
    }

    data class Percent(val percents: Map<String, BigDecimal>) : SplitInput {
        override val method get() = SplitMethod.PERCENT
    }

    data class Shares(val weights: Map<String, BigDecimal>) : SplitInput {
        override val method get() = SplitMethod.SHARES
    }

    /** Equal split of what remains after per-person corrections (in cents, may be negative). Keys are the participants. */
    data class Adjusted(val adjustmentsCents: Map<String, Long>) : SplitInput {
        override val method get() = SplitMethod.ADJUSTMENT
    }

    /** Receipt items; each item is split equally between its [ExpenseItem.userIds]. */
    data class Itemized(val items: List<ExpenseItem>) : SplitInput {
        override val method get() = SplitMethod.ITEMIZED
    }
}

/** One receipt position of an itemized expense. */
data class ExpenseItem(
    val name: String,
    val amountCents: Long,
    val userIds: List<String>
)

/** How much one person paid towards an expense paid by several people. */
data class PayerShare(val userId: String, val amountCents: Long)

/** One participant's part of an expense. [percent]/[weight]/[adjustment] keep the original input of the method. */
data class ExpenseShare(
    val userId: String,
    val amountCents: Long,
    val percent: BigDecimal? = null,
    val weight: BigDecimal? = null,
    val adjustment: Long? = null
)

sealed interface SplitError {
    data object InvalidTotal : SplitError
    data object NoParticipants : SplitError
    data class DuplicateParticipant(val userId: String) : SplitError
    data class NegativeValue(val userId: String) : SplitError
    data class ExactSumMismatch(val expectedCents: Long, val actualCents: Long) : SplitError
    data class PercentSumNot100(val actual: BigDecimal) : SplitError
    data object ZeroTotalWeight : SplitError
    data class NegativeShare(val userId: String) : SplitError
    data object NoItems : SplitError
    data class InvalidItem(val index: Int) : SplitError
    data class ItemWithoutParticipants(val index: Int) : SplitError
    data class ItemsSumMismatch(val expectedCents: Long, val actualCents: Long) : SplitError
}

sealed interface SplitResult {
    data class Success(val shares: List<ExpenseShare>) : SplitResult
    data class Failure(val error: SplitError) : SplitResult
}

/**
 * Divides an amount in cents between participants. Every successful result sums exactly to the total:
 * proportional methods floor each share and hand the leftover cents to the largest remainders
 * (ties go to the earlier participant).
 */
object ExpenseSplitCalculator {

    private val HUNDRED = BigDecimal(100)

    fun split(totalCents: Long, input: SplitInput): SplitResult {
        if (totalCents <= 0) return SplitResult.Failure(SplitError.InvalidTotal)
        return when (input) {
            is SplitInput.Equal -> splitEqual(totalCents, input.userIds)
            is SplitInput.Exact -> splitExact(totalCents, input.amountsCents)
            is SplitInput.Percent -> splitPercent(totalCents, input.percents)
            is SplitInput.Shares -> splitShares(totalCents, input.weights)
            is SplitInput.Adjusted -> splitAdjusted(totalCents, input.adjustmentsCents)
            is SplitInput.Itemized -> splitItemized(totalCents, input.items)
        }
    }

    /**
     * Validates who paid how much for an expense of [totalCents]: amounts must be non-negative and sum
     * to the total; zero amounts are dropped. Shares in the result are the payments.
     */
    fun validatePayers(totalCents: Long, amountsCents: Map<String, Long>): SplitResult =
        split(totalCents, SplitInput.Exact(amountsCents))

    private fun splitAdjusted(total: Long, adjustments: Map<String, Long>): SplitResult {
        if (adjustments.isEmpty()) return SplitResult.Failure(SplitError.NoParticipants)
        val remaining = total - adjustments.values.sum()
        val count = adjustments.size.toLong()
        val base = Math.floorDiv(remaining, count)
        val leftover = Math.floorMod(remaining, count)
        val shares = adjustments.entries.mapIndexed { index, (id, adjustment) ->
            ExpenseShare(id, base + (if (index < leftover) 1 else 0) + adjustment, adjustment = adjustment)
        }
        shares.firstOrNull { it.amountCents < 0 }?.let {
            return SplitResult.Failure(SplitError.NegativeShare(it.userId))
        }
        return SplitResult.Success(shares)
    }

    private fun splitItemized(total: Long, items: List<ExpenseItem>): SplitResult {
        if (items.isEmpty()) return SplitResult.Failure(SplitError.NoItems)
        items.forEachIndexed { index, item ->
            if (item.amountCents <= 0) return SplitResult.Failure(SplitError.InvalidItem(index))
            if (item.userIds.isEmpty()) return SplitResult.Failure(SplitError.ItemWithoutParticipants(index))
        }
        val sum = items.sumOf { it.amountCents }
        if (sum != total) return SplitResult.Failure(SplitError.ItemsSumMismatch(total, sum))

        // Each person's exact (fractional) part, then one largest-remainder pass over the whole total
        val weights = LinkedHashMap<String, BigDecimal>()
        items.forEach { item ->
            val people = item.userIds.distinct()
            val part = BigDecimal.valueOf(item.amountCents).divide(BigDecimal(people.size), 10, RoundingMode.HALF_EVEN)
            people.forEach { weights[it] = (weights[it] ?: BigDecimal.ZERO).add(part) }
        }
        val weightSum = weights.values.fold(BigDecimal.ZERO, BigDecimal::add)
        val cents = proportional(total, weights, weightSum)
        return SplitResult.Success(weights.keys.map { ExpenseShare(it, cents.getValue(it)) })
    }

    private fun splitEqual(total: Long, userIds: List<String>): SplitResult {
        if (userIds.isEmpty()) return SplitResult.Failure(SplitError.NoParticipants)
        userIds.groupingBy { it }.eachCount().entries.firstOrNull { it.value > 1 }?.let {
            return SplitResult.Failure(SplitError.DuplicateParticipant(it.key))
        }
        val base = total / userIds.size
        val leftover = total % userIds.size
        return SplitResult.Success(
            userIds.mapIndexed { index, id -> ExpenseShare(id, base + if (index < leftover) 1 else 0) }
        )
    }

    private fun splitExact(total: Long, amounts: Map<String, Long>): SplitResult {
        amounts.entries.firstOrNull { it.value < 0 }?.let {
            return SplitResult.Failure(SplitError.NegativeValue(it.key))
        }
        val positive = amounts.filterValues { it > 0 }
        if (positive.isEmpty()) return SplitResult.Failure(SplitError.NoParticipants)
        val sum = positive.values.sum()
        if (sum != total) return SplitResult.Failure(SplitError.ExactSumMismatch(total, sum))
        return SplitResult.Success(positive.map { (id, cents) -> ExpenseShare(id, cents) })
    }

    private fun splitPercent(total: Long, percents: Map<String, BigDecimal>): SplitResult {
        if (percents.isEmpty()) return SplitResult.Failure(SplitError.NoParticipants)
        percents.entries.firstOrNull { it.value.signum() < 0 }?.let {
            return SplitResult.Failure(SplitError.NegativeValue(it.key))
        }
        val sum = percents.values.fold(BigDecimal.ZERO, BigDecimal::add)
        if (sum.compareTo(HUNDRED) != 0) return SplitResult.Failure(SplitError.PercentSumNot100(sum))
        val positive = percents.filterValues { it.signum() > 0 }
        val cents = proportional(total, positive, HUNDRED)
        return SplitResult.Success(positive.keys.map { ExpenseShare(it, cents.getValue(it), percent = positive.getValue(it)) })
    }

    private fun splitShares(total: Long, weights: Map<String, BigDecimal>): SplitResult {
        if (weights.isEmpty()) return SplitResult.Failure(SplitError.NoParticipants)
        weights.entries.firstOrNull { it.value.signum() < 0 }?.let {
            return SplitResult.Failure(SplitError.NegativeValue(it.key))
        }
        val positive = weights.filterValues { it.signum() > 0 }
        if (positive.isEmpty()) return SplitResult.Failure(SplitError.ZeroTotalWeight)
        val totalWeight = positive.values.fold(BigDecimal.ZERO, BigDecimal::add)
        val cents = proportional(total, positive, totalWeight)
        return SplitResult.Success(positive.keys.map { ExpenseShare(it, cents.getValue(it), weight = positive.getValue(it)) })
    }

    /** Largest-remainder apportionment of [total] cents by [weights] / [weightSum]. */
    private fun proportional(total: Long, weights: Map<String, BigDecimal>, weightSum: BigDecimal): Map<String, Long> {
        val totalDecimal = BigDecimal.valueOf(total)
        val floors = LinkedHashMap<String, Long>()
        val remainders = LinkedHashMap<String, BigDecimal>()
        weights.forEach { (id, weight) ->
            val numerator = totalDecimal.multiply(weight)
            val floor = numerator.divide(weightSum, 0, RoundingMode.FLOOR)
            floors[id] = floor.longValueExact()
            remainders[id] = numerator.subtract(floor.multiply(weightSum))
        }
        var leftover = total - floors.values.sum()
        val order = weights.keys.toList()
        remainders.keys.sortedWith(compareByDescending<String> { remainders.getValue(it) }.thenBy { order.indexOf(it) })
            .forEach { id ->
                if (leftover <= 0) return@forEach
                floors[id] = floors.getValue(id) + 1
                leftover--
            }
        return floors
    }
}

/**
 * A validated expense ready to be saved; [shares] must sum to [amountCents].
 * [paidBy] is the (main) payer; [payers] lists every payer when several people paid (empty = [paidBy] paid all).
 * [items] are the receipt positions of an itemized split.
 */
data class NewExpense(
    val groupId: String,
    val title: String,
    val description: String,
    val amountCents: Long,
    val currency: String,
    val paidBy: String,
    val category: String,
    val splitMethod: SplitMethod,
    val shares: List<ExpenseShare>,
    val payers: List<PayerShare> = emptyList(),
    val items: List<ExpenseItem> = emptyList(),
    /**
     * "yyyy-MM-dd" when the expense happened. Null leaves it to the server: today for a new
     * expense, unchanged when editing (so the app works before supabase/expense_date.sql is run).
     */
    val expenseDate: String? = null
)

/**
 * A group's remembered way of splitting: [values] are the percentages (PERCENT), weights (SHARES)
 * or just the included members (EQUAL, value 1) keyed by user id.
 */
data class GroupSplitRule(
    val groupId: String,
    val method: SplitMethod,
    val values: Map<String, BigDecimal>
)

const val DEFAULT_EXPENSE_CATEGORY = "Inne"
const val MAX_EXPENSE_TITLE_LENGTH = 100

private val CATEGORY_EMOJI: Map<String, String> = linkedMapOf(
    "Zakupy" to "🛒",
    "Jedzenie" to "🍔",
    "Paliwo" to "⛽",
    "Bilety" to "🎟️",
    "Nocleg" to "🏠",
    "Transport" to "🚗",
    "Rozrywka" to "🎉",
    "Rachunki" to "🧾",
    "Czynsz" to "🔑",
    DEFAULT_EXPENSE_CATEGORY to "📦"
)

/** Categories offered when adding an expense (stored in expenses.category). */
val EXPENSE_CATEGORIES: List<String> = CATEGORY_EMOJI.keys.toList()

/** Emoji shown next to a category; unknown categories use the one of [DEFAULT_EXPENSE_CATEGORY]. */
fun categoryEmoji(category: String): String =
    CATEGORY_EMOJI[category] ?: CATEGORY_EMOJI.getValue(DEFAULT_EXPENSE_CATEGORY)
