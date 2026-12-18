package com.yugentech.neev.export

import android.content.Context
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import java.io.File

// A4 in PostScript points.
private const val PAGE_WIDTH = 595
private const val PAGE_HEIGHT = 842
private const val MARGIN = 48f

/**
 * Writes a daily report (from ProjectData.dailyReport) to a PDF in the cache folder "reports",
 * which the app's FileProvider shares. The first line is the project name, the second the date,
 * and lines in capitals are section headings.
 */
fun writeReportPdf(context: Context, report: String, fileName: String): File {
    val file = File(reportsDir(context), exportFileName(fileName, "pdf"))

    val title = paint(18f, bold = true)
    val subtitle = paint(11f, color = Color.DKGRAY)
    val heading = paint(12f, bold = true)
    val body = paint(11f)
    val width = PAGE_WIDTH - 2 * MARGIN

    val document = PdfDocument()
    try {
        var pageNumber = 0
        var page: PdfDocument.Page? = null
        var y = 0f

        fun newPage() {
            page?.let { document.finishPage(it) }
            pageNumber++
            page = document.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNumber).create())
            y = MARGIN
        }

        fun draw(line: String, style: Paint, spaceBefore: Float = 0f) {
            val height = style.fontSpacing
            if (page == null || y + spaceBefore + height > PAGE_HEIGHT - MARGIN) newPage() else y += spaceBefore
            y += height
            page!!.canvas.drawText(line, MARGIN, y - style.descent(), style)
        }

        newPage()
        var pendingGap = 0f
        report.lines().forEachIndexed { index, raw ->
            val line = raw.trimEnd()
            if (line.isBlank()) {
                pendingGap = body.fontSpacing * 0.6f
                return@forEachIndexed
            }
            val style = when {
                index == 0 -> title
                index == 1 -> subtitle
                isHeading(line) -> heading
                else -> body
            }
            val gap = if (style == heading) maxOf(pendingGap, body.fontSpacing * 0.6f) else pendingGap
            wrap(line, style, width).forEachIndexed { i, part -> draw(part, style, if (i == 0) gap else 0f) }
            pendingGap = if (index == 1) body.fontSpacing * 0.4f else 0f
        }
        page?.let { document.finishPage(it) }

        file.outputStream().use { document.writeTo(it) }
    } finally {
        document.close()
    }
    return file
}

private fun isHeading(line: String) = line.any { it.isLetter() } && line == line.uppercase()

private fun paint(size: Float, bold: Boolean = false, color: Int = Color.BLACK) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
    textSize = size
    this.color = color
    typeface = Typeface.create(Typeface.SANS_SERIF, if (bold) Typeface.BOLD else Typeface.NORMAL)
}

/** Splits a line into pieces that fit [width], breaking between words, or inside a word too long for a line. */
private fun wrap(line: String, paint: Paint, width: Float): List<String> {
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
