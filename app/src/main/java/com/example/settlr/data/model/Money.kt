package com.example.settlr.data.model

import java.math.BigDecimal
import java.math.RoundingMode
import java.util.TimeZone

/** Largest amount accepted for a single expense: 9 999 999,99. */
const val MAX_EXPENSE_CENTS: Long = 999_999_999L

private val SPACES = Regex("[\\s\\u00A0\\u202F]")

/**
 * Parses user input such as "12", "12,5", "1 200,00" or "12.50" into a [BigDecimal].
 * Accepts only plain non-negative numbers with at most [maxScale] decimal places;
 * returns null for anything else (signs, letters, mixed separators, exponents).
 */
fun parseDecimalInput(text: String, maxScale: Int = 2): BigDecimal? {
    val clean = text.replace(SPACES, "").replace(',', '.')
    val fraction = if (maxScale > 0) "(\\.[0-9]{1,$maxScale})?" else ""
    if (!Regex("^[0-9]{1,12}$fraction$").matches(clean)) return null
    return BigDecimal(clean)
}

/** Parses an amount typed by the user into cents, or null when the text is not a valid amount. */
fun parseAmountToCents(text: String): Long? = parseDecimalInput(text, maxScale = 2)?.let(::decimalToCents)

/** Like [parseAmountToCents] but accepts a leading "+" or "-" (also the Unicode minus), e.g. "-15,50" -> -1550. */
fun parseSignedAmountToCents(text: String): Long? {
    val clean = text.replace(SPACES, "").replace('\u2212', '-')
    val negative = clean.startsWith("-")
    val unsigned = if (negative || clean.startsWith("+")) clean.drop(1) else clean
    val cents = parseAmountToCents(unsigned) ?: return null
    return if (negative) -cents else cents
}

fun centsToDecimal(cents: Long): BigDecimal = BigDecimal.valueOf(cents, 2)

fun decimalToCents(value: BigDecimal): Long =
    value.setScale(2, RoundingMode.HALF_UP).unscaledValue().longValueExact()

/** Formats cents as "1 200,00 zł" (Polish grouping and decimal comma). */
fun formatMoney(cents: Long, currency: String): String {
    val abs = Math.abs(cents)
    val whole = (abs / 100).toString().reversed().chunked(3).joinToString(" ").reversed()
    val fraction = (abs % 100).toString().padStart(2, '0')
    val sign = if (cents < 0) "-" else ""
    return "$sign$whole,$fraction ${formatCurrencySymbol(currency)}"
}

/** Like [formatMoney] with an explicit "+" for positive amounts: "+12,30 zł", "-5,00 zł", "0,00 zł". */
fun formatSignedMoney(cents: Long, currency: String): String =
    if (cents > 0) "+${formatMoney(cents, currency)}" else formatMoney(cents, currency)

/** [formatSignedMoney] for a balance kept as a Double in currency units. */
fun formatSignedMoney(amount: Double, currency: String): String = formatSignedMoney(Math.round(amount * 100), currency)

/** Days since 1970-01-01 for a proleptic Gregorian date (no java.time: minSdk 24). */
fun epochDayOf(year: Int, month: Int, day: Int): Long {
    val y = (if (month <= 2) year - 1 else year).toLong()
    val era = Math.floorDiv(y, 400L)
    val yearOfEra = y - era * 400
    val monthIndex = (month + 9) % 12
    val dayOfYear = (153 * monthIndex + 2) / 5 + day - 1
    val dayOfEra = yearOfEra * 365 + yearOfEra / 4 - yearOfEra / 100 + dayOfYear
    return era * 146097 + dayOfEra - 719468
}

/**
 * Converts an epoch day (days since 1970-01-01) back into (year, month 1..12, day 1..31) without java.time (minSdk 24).
 */
fun civilDateFromEpochDay(epochDay: Long): Triple<Int, Int, Int> {
    val z = epochDay + 719468L
    val era = Math.floorDiv(z, 146097L)
    val doe = z - era * 146097L
    val yoe = (doe - doe / 1460L + doe / 36524L - doe / 146096L) / 365L
    val y = yoe + era * 400L
    val doy = doe - (365L * yoe + yoe / 4L - yoe / 100L)
    val mp = (5L * doy + 2L) / 153L
    val d = (doy - (153L * mp + 2L) / 5L + 1L).toInt()
    val m = (mp + if (mp < 10L) 3L else -9L).toInt()
    val year = (y + if (m <= 2) 1L else 0L).toInt()
    return Triple(year, m, d)
}

/** "yyyy-MM-dd" for [epochDay], the format of SQL `date` values. */
fun isoDateOfEpochDay(epochDay: Long): String {
    val (year, month, day) = civilDateFromEpochDay(epochDay)
    return "%04d-%02d-%02d".format(java.util.Locale.US, year, month, day)
}

/** Epoch day of an ISO date or timestamp ("2026-11-20", "2026-11-20T10:00:00Z"); null when invalid. */
fun epochDayOfIsoDate(value: String?): Long? {
    val match = value?.let { ISO_DATE_PREFIX.find(it) } ?: return null
    val (y, m, d) = match.destructured
    if (m.toInt() !in 1..12 || d.toInt() !in 1..31) return null
    return epochDayOf(y.toInt(), m.toInt(), d.toInt())
}

/** Today's epoch day in the device time zone. */
fun currentEpochDay(nowMillis: Long = System.currentTimeMillis()): Long {
    val offset = TimeZone.getDefault().getOffset(nowMillis)
    return Math.floorDiv(nowMillis + offset, 86_400_000L)
}

private val ISO_DATE_PREFIX = Regex("^(\\d{4})-(\\d{2})-(\\d{2})")

/** Polish month names in the genitive ("25 listopada"). */
val POLISH_MONTH_GENITIVE = listOf(
    "stycznia", "lutego", "marca", "kwietnia", "maja", "czerwca",
    "lipca", "sierpnia", "września", "października", "listopada", "grudnia"
)

/** Polish weekday names, Monday first. */
val POLISH_WEEKDAY_NAMES = listOf(
    "Poniedziałek", "Wtorek", "Środa", "Czwartek", "Piątek", "Sobota", "Niedziela"
)

/** Index into [POLISH_WEEKDAY_NAMES] for [epochDay] (1970-01-01 was a Thursday). */
fun weekdayIndexOfEpochDay(epochDay: Long): Int = Math.floorMod(epochDay + 3L, 7L).toInt()

/**
 * Short label for an expense timestamp (e.g. "2026-11-05T10:00:00+00:00"), in the same words as the
 * Activity headers: "Dzisiaj", "Wczoraj", the weekday for the rest of the last week, otherwise
 * "25 listopada" (with the year when it is not the current one).
 * Uses the calendar date of the timestamp as stored by the server.
 */
fun formatExpenseDate(createdAt: String?, todayEpochDay: Long): String {
    val epochDay = epochDayOfIsoDate(createdAt) ?: return ""
    val (year, month, day) = civilDateFromEpochDay(epochDay)
    return when (todayEpochDay - epochDay) {
        0L -> "Dzisiaj"
        1L -> "Wczoraj"
        in 2L..6L -> POLISH_WEEKDAY_NAMES[weekdayIndexOfEpochDay(epochDay)]
        else -> {
            val currentYear = civilDateFromEpochDay(todayEpochDay).first
            val yearSuffix = if (year == currentYear) "" else " $year"
            "$day ${POLISH_MONTH_GENITIVE[month - 1]}$yearSuffix"
        }
    }
}
