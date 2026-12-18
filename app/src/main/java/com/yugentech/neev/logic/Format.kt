package com.yugentech.neev.logic

import java.math.BigDecimal
import java.math.RoundingMode
import java.text.NumberFormat
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs

private val india: Locale = Locale.forLanguageTag("en-IN")
private val dateFormat = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH)

/** Paise as rupees, e.g. ₹1,25,000 or ₹99.50. */
fun Long.asRupees(): String {
    val format = NumberFormat.getNumberInstance(india).apply {
        minimumFractionDigits = if (this@asRupees % 100 == 0L) 0 else 2
        maximumFractionDigits = 2
    }
    return (if (this < 0) "-₹" else "₹") + format.format(BigDecimal(abs(this)).movePointLeft(2))
}

/** Paise as plain text for an input field. */
fun Long.asInput(): String =
    if (this == 0L) "" else BigDecimal(this).movePointLeft(2).stripTrailingZeros().toPlainString()

private val amountPattern = Regex("\\d{1,11}(\\.\\d*)?")

/** Typed rupees to paise, commas allowed, or null when it isn't an amount below ₹10,000 crore. */
fun String.toPaise(): Long? = filterNot { it == ',' || it.isWhitespace() }
    .takeIf { amountPattern.matches(it) }
    ?.toBigDecimal()?.movePointRight(2)?.setScale(0, RoundingMode.HALF_UP)?.toLong()

fun Double.asQuantity(): String =
    BigDecimal(this).setScale(2, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString()

fun LocalDate.asText(): String = format(dateFormat)
