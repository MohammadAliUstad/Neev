package com.yugentech.neev.data

import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Relation
import java.time.LocalDate
import java.util.Locale

/** The user's own business, printed as the seller on every bill. There is only ever one row. */
@Entity(tableName = "business")
data class Business(
    @PrimaryKey val id: Int = 1,
    val name: String,
    val address: String = "",
    /** Empty when not registered for GST; bills are then made without tax. */
    val gstin: String = "",
    val state: String? = null
)

enum class BillType(val label: String, val prefix: String) { QUOTATION("Quotation", "QTN"), INVOICE("Invoice", "INV") }

/**
 * A quotation or invoice. The seller and buyer are copied in when it is saved,
 * so editing a party later doesn't change a bill already sent.
 */
@Entity(
    tableName = "bills",
    foreignKeys = [
        ForeignKey(Project::class, ["id"], ["projectId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(Party::class, ["id"], ["partyId"]),
        ForeignKey(Bill::class, ["id"], ["quotationId"], onDelete = ForeignKey.SET_NULL)
    ],
    indices = [
        Index("projectId"), Index("partyId"), Index("quotationId"),
        Index("type", "financialYear", "number", unique = true)
    ]
)
data class Bill(
    @PrimaryKey val id: String = newId(),
    val projectId: String,
    val partyId: String,
    val type: BillType,
    val number: String,
    val date: LocalDate,
    /** The year the financial year of [date] starts in, e.g. 2026 for 2026-27. */
    val financialYear: Int = date.financialYear,
    /** When a quotation expires or an invoice is due. */
    val lastDate: LocalDate,
    /** GST state code of the place of supply. */
    val placeOfSupply: String? = null,
    val notes: String = "",
    /** The quotation this invoice was made from. */
    val quotationId: String? = null,
    /** A cancelled invoice keeps its number but no longer counts as money owed. */
    val cancelled: Boolean = false,
    @Embedded(prefix = "seller_") val seller: BillSide,
    @Embedded(prefix = "buyer_") val buyer: BillSide,
    val createdAt: Long = System.currentTimeMillis()
)

/** One side of a bill, as it was when the bill was saved. */
data class BillSide(val name: String, val address: String = "", val gstin: String = "", val state: String? = null)

@Entity(
    tableName = "bill_items",
    foreignKeys = [ForeignKey(Bill::class, ["id"], ["billId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("billId")]
)
data class BillItem(
    @PrimaryKey val id: String = newId(),
    val billId: String,
    val position: Int,
    val description: String,
    val hsn: String = "",
    val quantity: Double,
    val unit: String = "",
    /** Paise per unit, before tax. */
    val rate: Long,
    val gstPercent: Double = 0.0
)

data class BillWithItems(
    @Embedded val bill: Bill,
    @Relation(parentColumn = "id", entityColumn = "billId") val unsortedItems: List<BillItem>
) {
    val items: List<BillItem> get() = unsortedItems.sortedBy { it.position }
}

/** India's financial year runs from April to March. */
val LocalDate.financialYear: Int get() = if (monthValue >= 4) year else year - 1

private val trailingDigits = Regex("\\d{1,9}$")

/**
 * A number to suggest for the next bill, following the highest one in [used], which holds the numbers
 * of the same type and financial year. Starts at e.g. INV/26-27/001. Once there are numbers like that,
 * only they count, so a single different one doesn't change the series.
 */
fun nextBillNumber(type: BillType, date: LocalDate, used: List<String>): String {
    val year = date.financialYear
    val series = "%s/%02d-%02d/".format(Locale.ENGLISH, type.prefix, year % 100, (year + 1) % 100)
    val last = used.filter { it.startsWith(series) }.ifEmpty { used }
        .filter { trailingDigits.containsMatchIn(it) }
        .maxByOrNull { trailingDigits.find(it)!!.value.toLong() }
    if (last == null) return series + "001"
    return trailingDigits.replace(last) { (it.value.toLong() + 1).toString().padStart(it.value.length, '0') }
}
