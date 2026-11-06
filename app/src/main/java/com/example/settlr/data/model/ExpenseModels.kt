package com.example.settlr.data.model

import java.math.BigDecimal
import java.math.RoundingMode

/** How an expense amount is divided between participants. [apiValue] is stored in expenses.split_method. */
enum class SplitMethod(val apiValue: String) {
    EQUAL("equal"),
    EXACT("exact"),
    PERCENT("percent"),
    SHARES("shares");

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
}

/** One participant's part of an expense. [percent]/[weight] keep the original input for PERCENT/SHARES. */
data class ExpenseShare(
    val userId: String,
    val amountCents: Long,
    val percent: BigDecimal? = null,
    val weight: BigDecimal? = null
)

sealed interface SplitError {
    data object InvalidTotal : SplitError
    data object NoParticipants : SplitError
    data class DuplicateParticipant(val userId: String) : SplitError
    data class NegativeValue(val userId: String) : SplitError
    data class ExactSumMismatch(val expectedCents: Long, val actualCents: Long) : SplitError
    data class PercentSumNot100(val actual: BigDecimal) : SplitError
    data object ZeroTotalWeight : SplitError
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
        }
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

/** A validated expense ready to be saved; [shares] must sum to [amountCents]. */
data class NewExpense(
    val groupId: String,
    val title: String,
    val description: String,
    val amountCents: Long,
    val currency: String,
    val paidBy: String,
    val category: String,
    val splitMethod: SplitMethod,
    val shares: List<ExpenseShare>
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
