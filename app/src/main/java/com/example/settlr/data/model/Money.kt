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

/** Today's epoch day in the device time zone. */
fun currentEpochDay(nowMillis: Long = System.currentTimeMillis()): Long {
    val offset = TimeZone.getDefault().getOffset(nowMillis)
    return Math.floorDiv(nowMillis + offset, 86_400_000L)
}

private val ISO_DATE_PREFIX = Regex("^(\\d{4})-(\\d{2})-(\\d{2})")

/**
 * Short label for an expense timestamp (e.g. "2026-11-05T10:00:00+00:00"):
 * "Dzisiaj", "Wczoraj", "N dni temu" for the last week, otherwise "dd.MM.yyyy".
 * Uses the calendar date of the timestamp as stored by the server.
 */
fun formatExpenseDate(createdAt: String?, todayEpochDay: Long): String {
    val match = createdAt?.let { ISO_DATE_PREFIX.find(it) } ?: return ""
    val (y, m, d) = match.destructured
    val year = y.toInt()
    val month = m.toInt()
    val day = d.toInt()
    if (month !in 1..12 || day !in 1..31) return ""

    return when (val daysAgo = todayEpochDay - epochDayOf(year, month, day)) {
        0L -> "Dzisiaj"
        1L -> "Wczoraj"
        in 2L..6L -> "$daysAgo dni temu"
        else -> "$d.$m.$y"
    }
}

/**
 * Baseline exchange rates normalized to PLN (1 unit of currency = X units of PLN).
 * Covers only the three currencies supported by the app (see SUPPORTED_CURRENCIES).
 * Allows bidirectional conversion between any pair: USD ↔ EUR, PLN ↔ EUR, USD ↔ PLN.
 */
private val BASE_EXCHANGE_RATES_TO_PLN: Map<String, Double> = mapOf(
    "PLN" to 1.0,
    "EUR" to 4.30,
    "USD" to 4.00
)

/**
 * Converts a monetary amount in cents between the three supported currencies
 * (PLN, USD, EUR) using fixed, hardcoded baseline exchange rates.
 * Returns [amountCents] unchanged for same-currency or unknown currency codes.
 */
fun convertCurrency(amountCents: Long, fromCurrency: String, toCurrency: String): Long {
    val from = fromCurrency.trim().uppercase()
    val to = toCurrency.trim().uppercase()
    if (from == to || amountCents == 0L) return amountCents

    val rateFromToPln = BASE_EXCHANGE_RATES_TO_PLN[from] ?: 1.0
    val rateToFromPln = BASE_EXCHANGE_RATES_TO_PLN[to] ?: 1.0

    // Amount in base reference (PLN) = amountCents * rateFromToPln
    // Amount in target currency = amountInPln / rateToFromPln
    val amountInPln = amountCents * rateFromToPln
    val converted = amountInPln / rateToFromPln
    return Math.round(converted)
}
