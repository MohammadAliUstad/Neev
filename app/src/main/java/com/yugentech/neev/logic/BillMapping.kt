package com.yugentech.neev.logic

import com.yugentech.neev.data.Bill
import com.yugentech.neev.data.BillItem
import com.yugentech.neev.data.BillSide
import com.yugentech.neev.data.BillType
import com.yugentech.neev.data.BillWithItems
import com.yugentech.neev.data.Business
import com.yugentech.neev.data.Party
import com.yugentech.neev.data.newId
import java.time.LocalDate

private const val DAYS_TO_PAY = 15L

fun Business.asSide() = BillSide(name, address, gstin, state)

fun Party.asSide() = BillSide(name, address, gstin, state)

/** The bill in the form the tax figures and the PDF are worked out from. */
fun Bill.toDocument(items: List<BillItem>): BillDocument {
    val from = seller.toBillParty()
    val to = buyer.toBillParty()
    return BillDocument(
        kind = if (type == BillType.INVOICE) BillKind.INVOICE else BillKind.QUOTATION,
        number = number,
        date = date,
        until = lastDate,
        seller = from,
        buyer = to,
        placeOfSupply = placeOfSupply ?: to.stateCode.ifEmpty { from.stateCode },
        items = items.map { LineItem(it.description, it.hsn, it.quantity, it.unit, it.rate, it.gstPercent) },
        notes = notes
    )
}

fun BillWithItems.toDocument(): BillDocument = bill.toDocument(items)

private fun BillSide.toBillParty() = BillParty(name, address, gstin, stateCode = state ?: gstin.take(2))

/** A new invoice, not yet saved, for the work in this quotation. */
fun BillWithItems.asInvoice(number: String, today: LocalDate): BillWithItems {
    val invoice = bill.copy(
        id = newId(), type = BillType.INVOICE, number = number, date = today,
        lastDate = today.plusDays(DAYS_TO_PAY), quotationId = bill.id, createdAt = System.currentTimeMillis()
    )
    return BillWithItems(invoice, items.map { it.copy(id = newId(), billId = invoice.id) })
}
