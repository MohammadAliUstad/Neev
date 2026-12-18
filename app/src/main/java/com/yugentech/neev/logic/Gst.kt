package com.yugentech.neev.logic

import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate
import kotlin.math.abs

// GST for quotations and invoices. All money is in paise, as everywhere else in the app.
//
// Rules relied on:
// - CGST Rules, rule 46: what a tax invoice must show (supplier and recipient GSTIN, a serial number of
//   at most 16 characters using letters, digits, "-" and "/", HSN or SAC, taxable value, rate and amount
//   of each tax, and the place of supply with its state name).
// - IGST Act, section 12(3): for services directly in relation to immovable property, such as
//   construction, the place of supply is where the property is, not where the buyer is registered.
// - Supply within one state or union territory is charged CGST plus SGST (or UTGST in a union territory
//   without a legislature); supply across states is charged IGST.
// - A supplier without GST registration can't issue a tax invoice or charge GST.

enum class BillKind(val label: String) { QUOTATION("Quotation"), INVOICE("Invoice") }

/**
 * The GST rates offered when adding a line, from 22 September 2025: nil, the merit rate 5%,
 * the standard rate 18% (works contracts, cement, steel, most building materials and services)
 * and the special rate 40%. The 12% and 28% slabs were removed then. A line can still carry any
 * other rate, for the few goods with their own (such as 0.25%, 1.5% and 3% on stones and gold).
 */
val gstRates: List<Double> = listOf(0.0, 5.0, 18.0, 40.0)

/**
 * The financial year a date falls in, as used in invoice series: "2026-27" for 17 December 2026.
 * Rule 46(b) asks for invoice numbers that are consecutive and unique within a financial year.
 */
fun financialYear(date: LocalDate): String {
    val start = if (date.monthValue >= 4) date.year else date.year - 1
    return "$start-" + ((start + 1) % 100).toString().padStart(2, '0')
}

/** A state or union territory with its GST code. [utgst] where the state share is UTGST rather than SGST. */
class GstState(val code: String, val name: String, val utgst: Boolean = false)

val gstStates: List<GstState> = listOf(
    GstState("01", "Jammu and Kashmir"),
    GstState("02", "Himachal Pradesh"),
    GstState("03", "Punjab"),
    GstState("04", "Chandigarh", utgst = true),
    GstState("05", "Uttarakhand"),
    GstState("06", "Haryana"),
    GstState("07", "Delhi"),
    GstState("08", "Rajasthan"),
    GstState("09", "Uttar Pradesh"),
    GstState("10", "Bihar"),
    GstState("11", "Sikkim"),
    GstState("12", "Arunachal Pradesh"),
    GstState("13", "Nagaland"),
    GstState("14", "Manipur"),
    GstState("15", "Mizoram"),
    GstState("16", "Tripura"),
    GstState("17", "Meghalaya"),
    GstState("18", "Assam"),
    GstState("19", "West Bengal"),
    GstState("20", "Jharkhand"),
    GstState("21", "Odisha"),
    GstState("22", "Chhattisgarh"),
    GstState("23", "Madhya Pradesh"),
    GstState("24", "Gujarat"),
    GstState("26", "Dadra and Nagar Haveli and Daman and Diu", utgst = true),
    GstState("27", "Maharashtra"),
    GstState("29", "Karnataka"),
    GstState("30", "Goa"),
    GstState("31", "Lakshadweep", utgst = true),
    GstState("32", "Kerala"),
    GstState("33", "Tamil Nadu"),
    GstState("34", "Puducherry"),
    GstState("35", "Andaman and Nicobar Islands", utgst = true),
    GstState("36", "Telangana"),
    GstState("37", "Andhra Pradesh"),
    GstState("38", "Ladakh", utgst = true),
    GstState("97", "Other Territory", utgst = true)
)

fun gstState(code: String): GstState? = gstStates.firstOrNull { it.code == code }

/** A seller or buyer. [stateCode] is a GST state code such as "29"; it comes from the GSTIN when there is one. */
data class BillParty(
    val name: String,
    val address: String = "",
    val gstin: String = "",
    val stateCode: String = gstin.take(2)
)

/** One line of a quotation or invoice. [rate] is the price of one [unit] in paise, before GST. */
data class LineItem(
    val description: String,
    val hsn: String = "",
    val quantity: Double,
    val unit: String = "",
    val rate: Long,
    val gstPercent: Double = 18.0
) {
    /** Quantity times rate, to the nearest paisa. */
    val taxable: Long
        get() = BigDecimal.valueOf(quantity).multiply(BigDecimal.valueOf(rate))
            .setScale(0, RoundingMode.HALF_UP).toLong()
}

data class BillDocument(
    val kind: BillKind,
    val number: String,
    val date: LocalDate,
    /** Valid until, for a quotation; due by, for an invoice. */
    val until: LocalDate? = null,
    val seller: BillParty,
    val buyer: BillParty,
    /** The state code where the supply is made. For building work, where the site is. */
    val placeOfSupply: String = buyer.stateCode,
    val items: List<LineItem>,
    val notes: String = ""
) {
    /** GST is charged only by a registered seller. */
    val charged: Boolean get() = seller.gstin.isNotBlank()

    val interState: Boolean get() = seller.stateCode != placeOfSupply

    val title: String
        get() = when {
            kind == BillKind.QUOTATION -> "Quotation"
            charged -> "Tax Invoice"
            else -> "Invoice"
        }

    val untilLabel: String get() = if (kind == BillKind.QUOTATION) "Valid until" else "Due by"

    /** The name of the state share of the tax at the place of supply. */
    val stateTaxLabel: String get() = if (gstState(placeOfSupply)?.utgst == true) "UTGST" else "SGST"
}

/** The tax on all lines that share one GST rate. */
data class TaxGroup(val percent: Double, val taxable: Long, val cgst: Long, val sgst: Long, val igst: Long) {
    val tax: Long get() = cgst + sgst + igst
}

data class BillTotals(val groups: List<TaxGroup>, val roundOff: Long) {
    val taxable: Long get() = groups.sumOf { it.taxable }
    val cgst: Long get() = groups.sumOf { it.cgst }
    val sgst: Long get() = groups.sumOf { it.sgst }
    val igst: Long get() = groups.sumOf { it.igst }
    val tax: Long get() = cgst + sgst + igst
    val beforeRounding: Long get() = taxable + tax

    /** The amount payable, a whole number of rupees. */
    val total: Long get() = beforeRounding + roundOff
}

/**
 * Tax is worked out once per rate on the sum of its lines, so many small lines don't add up rounding.
 * Within a state the tax is split in two equal halves, each rounded to the paisa.
 */
fun BillDocument.totals(): BillTotals {
    val groups = items.groupBy { if (charged) it.gstPercent else 0.0 }
        .toSortedMap()
        .map { (percent, lines) ->
            val taxable = lines.sumOf { it.taxable }
            when {
                !charged || percent == 0.0 -> TaxGroup(percent, taxable, 0, 0, 0)
                interState -> TaxGroup(percent, taxable, 0, 0, percentOf(taxable, percent))
                else -> percentOf(taxable, percent / 2).let { half -> TaxGroup(percent, taxable, half, half, 0) }
            }
        }
    val before = groups.sumOf { it.taxable + it.tax }
    return BillTotals(groups, roundOff = roundToRupee(before) - before)
}

/** The amount payable in paise, rounded to the rupee: what an invoice records when it is saved. */
fun BillDocument.grandTotal(): Long = totals().total

private fun percentOf(paise: Long, percent: Double): Long =
    BigDecimal(paise).multiply(BigDecimal.valueOf(percent)).movePointLeft(2)
        .setScale(0, RoundingMode.HALF_UP).toLong()

/** To the nearest rupee, with 50 paise going up. */
fun roundToRupee(paise: Long): Long =
    BigDecimal(paise).movePointLeft(2).setScale(0, RoundingMode.HALF_UP).movePointRight(2).toLong()

/** Paise as an amount for a bill, without the rupee sign: 1,25,000.00 or -0.40. Grouped the Indian way on every device. */
fun Long.asBillAmount(): String {
    val plain = BigDecimal(this).movePointLeft(2).abs().setScale(2).toPlainString()
    val rupees = plain.substringBefore('.')
    val grouped = if (rupees.length <= 3) rupees else {
        val head = rupees.dropLast(3)
        head.reversed().chunked(2).joinToString(",").reversed() + "," + rupees.takeLast(3)
    }
    return (if (this < 0) "-" else "") + grouped + "." + plain.substringAfter('.')
}

/** A GST rate as written on a bill: 18%, 2.5%. */
fun Double.asRateText(): String = BigDecimal.valueOf(this).stripTrailingZeros().toPlainString() + "%"

// GSTIN

private const val GSTIN_CHARS = "0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZ"

/** State code, PAN, entity number, the letter Z, and a check character. */
private val gstinPattern = Regex("[0-9]{2}[A-Z]{5}[0-9]{4}[A-Z][1-9A-Z]Z[0-9A-Z]")

/** As typed, without spaces and in capitals. */
fun normalizeGstin(text: String): String = text.filterNot { it.isWhitespace() }.uppercase()

/** The 15th character of a GSTIN, worked out from the first 14 (a Luhn check in base 36). */
fun gstinCheckChar(first14: String): Char {
    var sum = 0
    first14.forEachIndexed { index, char ->
        val product = GSTIN_CHARS.indexOf(char) * (if (index % 2 == 0) 1 else 2)
        sum += product / 36 + product % 36
    }
    return GSTIN_CHARS[(36 - sum % 36) % 36]
}

/** True for a regular taxpayer's GSTIN with a known state code and a correct check character. */
fun isValidGstin(gstin: String): Boolean =
    gstinPattern.matches(gstin) && gstState(gstin.take(2)) != null && gstinCheckChar(gstin.take(14)) == gstin[14]

private val billNumberPattern = Regex("[A-Za-z0-9/-]{1,16}")

/** Rule 46(b): at most 16 characters, letters, digits, "-" and "/" only. */
fun isValidBillNumber(number: String): Boolean = billNumberPattern.matches(number)

// Amount in words

private val ONES = listOf(
    "", "One", "Two", "Three", "Four", "Five", "Six", "Seven", "Eight", "Nine", "Ten",
    "Eleven", "Twelve", "Thirteen", "Fourteen", "Fifteen", "Sixteen", "Seventeen", "Eighteen", "Nineteen"
)
private val TENS = listOf("", "", "Twenty", "Thirty", "Forty", "Fifty", "Sixty", "Seventy", "Eighty", "Ninety")

private fun below100(n: Int): String =
    if (n < 20) ONES[n] else TENS[n / 10] + if (n % 10 != 0) "-" + ONES[n % 10] else ""

private fun below1000(n: Int): String = listOfNotNull(
    if (n >= 100) ONES[n / 100] + " Hundred" else null,
    (n % 100).takeIf { it > 0 }?.let(::below100)
).joinToString(" ")

/** A whole number in Indian style: thousand, lakh, crore; above 99 crore the crores are counted on. */
private fun indianWords(n: Long): String {
    if (n == 0L) return "Zero"
    val crore = n / 1_00_00_000
    val rest = n % 1_00_00_000
    return listOfNotNull(
        if (crore > 0) indianWords(crore) + " Crore" else null,
        (rest / 1_00_000).toInt().takeIf { it > 0 }?.let { below100(it) + " Lakh" },
        (rest % 1_00_000 / 1000).toInt().takeIf { it > 0 }?.let { below100(it) + " Thousand" },
        (rest % 1000).toInt().takeIf { it > 0 }?.let(::below1000)
    ).joinToString(" ")
}

/** Paise in words for a bill: "Rupees One Lakh Twenty-Five Thousand Only". */
fun Long.inWords(): String {
    val amount = abs(this)
    val paise = (amount % 100).toInt()
    val words = buildString {
        append("Rupees ").append(indianWords(amount / 100))
        if (paise > 0) append(" and ").append(below100(paise)).append(" Paise")
        append(" Only")
    }
    return if (this < 0) "Minus $words" else words
}
