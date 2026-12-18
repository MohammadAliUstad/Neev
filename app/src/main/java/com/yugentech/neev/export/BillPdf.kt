package com.yugentech.neev.export

import android.content.Context
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import com.yugentech.neev.logic.BillDocument
import com.yugentech.neev.logic.BillKind
import com.yugentech.neev.logic.BillParty
import com.yugentech.neev.logic.BillTotals
import com.yugentech.neev.logic.asBillAmount
import com.yugentech.neev.logic.asQuantity
import com.yugentech.neev.logic.asRateText
import com.yugentech.neev.logic.asText
import com.yugentech.neev.logic.gstState
import com.yugentech.neev.logic.inWords
import com.yugentech.neev.logic.totals
import java.io.File

// A4 in PostScript points.
private const val SHEET_WIDTH = 595
private const val SHEET_HEIGHT = 842
private const val EDGE = 36f
private const val FOOTER_SPACE = 24f
private const val CELL_PAD = 4f
private const val LIGHT_FILL = 0xFFEEF1F4.toInt()
private const val HAIRLINE = 0xFFB8C0CC.toInt()

/**
 * Writes a quotation or invoice to a PDF in the cache folder "reports", which the app's FileProvider
 * shares. The item table carries on over as many pages as it needs, with its header on each page.
 * Without a seller GSTIN there are no tax columns and it is not called a tax invoice.
 */
fun writeBillPdf(context: Context, document: BillDocument): File {
    val file = File(reportsDir(context), exportFileName("${document.title} ${document.number}", "pdf"))
    val pdf = PdfDocument()
    try {
        Sheet(pdf, "${document.title} ${document.number}").apply {
            newPage()
            heading(document)
            items(document)
            val totals = document.totals()
            if (document.charged) taxSummary(document, totals)
            totalsBlock(document, totals)
            closing(document, totals)
            finish()
        }
        file.outputStream().use { pdf.writeTo(it) }
    } finally {
        pdf.close()
    }
    return file
}

private class Styles {
    val title = billPaint(20f, bold = true)
    val bold = billPaint(10f, bold = true)
    val body = billPaint(10f)
    val small = billPaint(8.5f, color = Color.DKGRAY)
    val fill = Paint().apply { color = LIGHT_FILL; style = Paint.Style.FILL }
    val line = Paint().apply { color = HAIRLINE; strokeWidth = 0.6f }
}

/** [splits]: the column whose text may carry on over a page break, such as a long description. */
private class TableColumn(val title: String, val width: Float, val right: Boolean = false, val splits: Boolean = false)

private class Sheet(val pdf: PdfDocument, val footer: String) {
    val styles = Styles()
    val width = SHEET_WIDTH - 2 * EDGE
    private var page: PdfDocument.Page? = null
    private var pageNumber = 0
    var y = 0f

    val canvas get() = page!!.canvas

    fun newPage() {
        finish()
        pageNumber++
        page = pdf.startPage(PdfDocument.PageInfo.Builder(SHEET_WIDTH, SHEET_HEIGHT, pageNumber).create())
        y = EDGE
    }

    fun finish() {
        page?.let {
            val text = "$footer · Page $pageNumber"
            it.canvas.drawText(text, EDGE, SHEET_HEIGHT - EDGE + 12f, styles.small)
            pdf.finishPage(it)
        }
        page = null
    }

    fun fits(height: Float) = y + height <= SHEET_HEIGHT - EDGE - FOOTER_SPACE

    /** Starts a new page unless [height] still fits on this one. */
    fun room(height: Float) {
        if (!fits(height)) newPage()
    }

    /** Lines of text from [x], wrapped to [maxWidth], moving down the page. */
    fun text(value: String, style: Paint, x: Float = EDGE, maxWidth: Float = width, right: Boolean = false) {
        value.lines().flatMap { wrapText(it, style, maxWidth) }.forEach { line ->
            room(style.fontSpacing)
            y += style.fontSpacing
            val left = if (right) x + maxWidth - style.measureText(line) else x
            canvas.drawText(line, left, y - style.descent(), style)
        }
    }

    fun gap(points: Float) {
        y += points
    }

    fun rule() {
        canvas.drawLine(EDGE, y, EDGE + width, y, styles.line)
    }

    private fun wrapCells(columns: List<TableColumn>, cells: List<String>, style: Paint): List<List<String>> =
        columns.zip(cells) { column, cell -> wrapText(cell, style, column.width - 2 * CELL_PAD) }

    private fun rowHeight(lines: List<List<String>>, style: Paint) =
        lines.maxOf { it.size.coerceAtLeast(1) } * style.fontSpacing + 2 * CELL_PAD

    /** How many lines of [style] still fit in a row on this page. */
    private fun linesLeft(style: Paint): Int =
        ((SHEET_HEIGHT - EDGE - FOOTER_SPACE - y - 2 * CELL_PAD) / style.fontSpacing).toInt()

    /** Draws one row of already wrapped cells, with a hairline under it. */
    private fun drawRow(columns: List<TableColumn>, lines: List<List<String>>, style: Paint, shaded: Boolean = false) {
        val height = rowHeight(lines, style)
        if (shaded) canvas.drawRect(EDGE, y, EDGE + width, y + height, styles.fill)
        var x = EDGE
        columns.zip(lines).forEach { (column, cell) ->
            cell.forEachIndexed { index, line ->
                val baseline = y + CELL_PAD + (index + 1) * style.fontSpacing - style.descent()
                val left = if (column.right) x + column.width - CELL_PAD - style.measureText(line) else x + CELL_PAD
                canvas.drawText(line, left, baseline, style)
            }
            x += column.width
        }
        y += height
        canvas.drawLine(EDGE, y, EDGE + width, y, styles.line)
    }

    /**
     * A table whose header is drawn again at the top of each page it runs on to. A row moves whole to the
     * next page when it fits there; a row taller than a page is split, with the figures in its first part.
     * No row is ever left out.
     */
    fun table(columns: List<TableColumn>, rows: List<List<String>>) {
        val header = wrapCells(columns, columns.map { it.title }, styles.bold)
        val body = styles.body
        val newPageLines =
            ((SHEET_HEIGHT - 2 * EDGE - FOOTER_SPACE - rowHeight(header, styles.bold) - 2 * CELL_PAD) / body.fontSpacing).toInt()

        fun continueOnNewPage() {
            newPage()
            drawRow(columns, header, styles.bold, shaded = true)
        }

        // Keep the header with at least one line of the first row.
        room(rowHeight(header, styles.bold) + body.fontSpacing + 2 * CELL_PAD)
        drawRow(columns, header, styles.bold, shaded = true)
        rows.forEach { cells ->
            var lines = wrapCells(columns, cells, body)
            while (true) {
                val needed = lines.maxOf { it.size.coerceAtLeast(1) }
                val left = linesLeft(body)
                if (needed <= left) {
                    drawRow(columns, lines, body)
                    break
                }
                // The figures, and anything else that doesn't split, must all go in the first part.
                val whole = columns.indices.filter { !columns[it].splits }.maxOfOrNull { lines[it].size } ?: 0
                // At the top of a page there is nowhere better to go, so the row splits there.
                if (left < newPageLines && (needed <= newPageLines || left < maxOf(whole, 1))) {
                    continueOnNewPage()
                    continue
                }
                drawRow(columns, lines.map { it.take(left) }, body)
                lines = lines.map { it.drop(left) }
                continueOnNewPage()
            }
        }
    }
}

private fun Sheet.heading(document: BillDocument) {
    val half = width / 2 - 8f
    val top = y
    text(document.title.uppercase(), styles.title)
    gap(6f)
    party(document.seller, x = EDGE, maxWidth = half, showState = document.charged)
    val leftEnd = y

    // Number and dates on the right, level with the title.
    y = top
    val right = EDGE + width / 2 + 8f
    listOfNotNull(
        "No. ${document.number}",
        "Date ${document.date.asText()}",
        document.until?.let { "${document.untilLabel} ${it.asText()}" }
    ).forEach { text(it, styles.body, x = right, maxWidth = half, right = true) }
    y = maxOf(y, leftEnd) + 10f
    rule()
    gap(8f)

    val toTop = y
    text(if (document.kind == BillKind.QUOTATION) "Quotation for" else "Bill to", styles.small, maxWidth = half)
    party(document.buyer, x = EDGE, maxWidth = half, showState = true)
    val buyerEnd = y
    if (document.charged) {
        y = toTop
        val place = gstState(document.placeOfSupply)
        text("Place of supply", styles.small, x = right, maxWidth = half, right = true)
        text(
            place?.let { "${it.name} (${it.code})" } ?: document.placeOfSupply,
            styles.body, x = right, maxWidth = half, right = true
        )
    }
    y = maxOf(y, buyerEnd) + 12f
}

private fun Sheet.party(party: BillParty, x: Float, maxWidth: Float, showState: Boolean) {
    text(party.name, styles.bold, x = x, maxWidth = maxWidth)
    if (party.address.isNotBlank()) text(party.address, styles.body, x = x, maxWidth = maxWidth)
    if (party.gstin.isNotBlank()) text("GSTIN ${party.gstin}", styles.body, x = x, maxWidth = maxWidth)
    if (showState) {
        gstState(party.stateCode)?.let { text("State ${it.name} (${it.code})", styles.body, x = x, maxWidth = maxWidth) }
    }
}

private fun Sheet.items(document: BillDocument) {
    val fixed = if (document.charged) {
        listOf(
            TableColumn("#", 24f, right = true),
            TableColumn("HSN/SAC", 56f),
            TableColumn("Qty", 64f, right = true),
            TableColumn("Rate", 72f, right = true),
            TableColumn("GST", 40f, right = true),
            TableColumn("Taxable value", 84f, right = true)
        )
    } else {
        listOf(
            TableColumn("#", 24f, right = true),
            TableColumn("Qty", 72f, right = true),
            TableColumn("Rate", 84f, right = true),
            TableColumn("Amount", 92f, right = true)
        )
    }
    val description = TableColumn("Description", width - fixed.sumOf { it.width.toDouble() }.toFloat(), splits = true)
    val columns = listOf(fixed[0], description) + fixed.drop(1)

    val rows = document.items.mapIndexed { index, item ->
        val quantity = "${item.quantity.asQuantity()} ${item.unit}".trim()
        if (document.charged) {
            listOf(
                "${index + 1}", item.description, item.hsn, quantity,
                item.rate.asBillAmount(), item.gstPercent.asRateText(), item.taxable.asBillAmount()
            )
        } else {
            listOf("${index + 1}", item.description, quantity, item.rate.asBillAmount(), item.taxable.asBillAmount())
        }
    }
    table(columns, rows)
    gap(12f)
}

private fun Sheet.taxSummary(document: BillDocument, totals: BillTotals) {
    val inter = document.interState
    val stateTax = document.stateTaxLabel
    val columns = buildList {
        add(TableColumn("GST rate", 70f, right = true))
        add(TableColumn("Taxable value", 110f, right = true))
        if (inter) add(TableColumn("IGST", 100f, right = true))
        else {
            add(TableColumn("CGST", 90f, right = true))
            add(TableColumn(stateTax, 90f, right = true))
        }
        add(TableColumn("Total tax", 100f, right = true))
    }
    val rows = totals.groups.map { group ->
        buildList {
            add(group.percent.asRateText())
            add(group.taxable.asBillAmount())
            if (inter) add(group.igst.asBillAmount())
            else {
                add(group.cgst.asBillAmount())
                add(group.sgst.asBillAmount())
            }
            add(group.tax.asBillAmount())
        }
    }
    table(columns, rows)
    gap(12f)
}

private fun Sheet.totalsBlock(document: BillDocument, totals: BillTotals) {
    val lines = buildList {
        if (document.charged) {
            add("Taxable value" to totals.taxable)
            if (document.interState) add("IGST" to totals.igst)
            else {
                add("CGST" to totals.cgst)
                add(document.stateTaxLabel to totals.sgst)
            }
        } else {
            add("Subtotal" to totals.taxable)
        }
        if (totals.roundOff != 0L) add("Round off" to totals.roundOff)
    }
    val labelWidth = 120f
    val amountWidth = 100f
    val left = EDGE + width - labelWidth - amountWidth
    room((lines.size + 2) * styles.body.fontSpacing + 8f)
    lines.forEach { (label, amount) -> totalLine(label, amount.asBillAmount(), left, labelWidth, amountWidth, styles.body) }
    gap(4f)
    canvas.drawLine(left, y, EDGE + width, y, styles.line)
    totalLine("Total", "₹ " + totals.total.asBillAmount(), left, labelWidth, amountWidth, styles.bold)
    gap(10f)
}

private fun Sheet.totalLine(label: String, amount: String, left: Float, labelWidth: Float, amountWidth: Float, style: Paint) {
    y += style.fontSpacing
    val baseline = y - style.descent()
    canvas.drawText(label, left, baseline, style)
    canvas.drawText(amount, left + labelWidth + amountWidth - style.measureText(amount), baseline, style)
}

private fun Sheet.closing(document: BillDocument, totals: BillTotals) {
    text("Amount in words", styles.small)
    text(totals.total.inWords(), styles.body)
    if (document.notes.isNotBlank()) {
        gap(10f)
        text("Notes", styles.small)
        text(document.notes, styles.body)
    }
    gap(28f)
    room(3 * styles.body.fontSpacing)
    val half = width / 2
    text("For ${document.seller.name}", styles.bold, x = EDGE + half, maxWidth = half, right = true)
    gap(28f)
    text("Authorised signatory", styles.small, x = EDGE + half, maxWidth = half, right = true)
}

private fun billPaint(size: Float, bold: Boolean = false, color: Int = Color.BLACK) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
    textSize = size
    this.color = color
    typeface = Typeface.create(Typeface.SANS_SERIF, if (bold) Typeface.BOLD else Typeface.NORMAL)
}

/** Splits a line into pieces that fit [width], between words where it can, inside a word when it must. */
private fun wrapText(line: String, paint: Paint, width: Float): List<String> {
    val lines = mutableListOf<String>()
    var current = ""
    for (word in line.split(' ').filter { it.isNotEmpty() }) {
        val candidate = if (current.isEmpty()) word else "$current $word"
        if (paint.measureText(candidate) <= width) {
            current = candidate
            continue
        }
        if (current.isNotEmpty()) lines += current
        current = word
        while (paint.measureText(current) > width) {
            val fits = paint.breakText(current, true, width, null).coerceAtLeast(1)
            lines += current.substring(0, fits)
            current = current.substring(fits)
        }
    }
    if (current.isNotEmpty()) lines += current
    return lines
}
