package com.yugentech.neev.export

import com.yugentech.neev.data.MoneyEntry
import com.yugentech.neev.data.Party
import com.yugentech.neev.logic.ProjectData
import com.yugentech.neev.logic.partyEffect
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate
import java.time.format.DateTimeFormatter

private val csvDate: DateTimeFormatter = DateTimeFormatter.ISO_LOCAL_DATE
private const val NEWLINE = "\r\n"

/** A project's money entries, oldest first: date, type, party or worker, note, amount. */
fun moneyCsv(data: ProjectData): String {
    val parties = data.parties.associateBy { it.id }
    val workers = data.workers.associateBy { it.id }
    val rows = data.money.sortedWith(compareBy({ it.date }, { it.createdAt })).map { entry ->
        val name = entry.partyId?.let { parties[it]?.name }
            ?: entry.workerId?.let { workers[it]?.name }
            ?: ""
        listOf(
            entry.date.asCsvDate(),
            text(entry.type.label),
            text(name),
            text(entry.note),
            entry.amount.asCsvAmount()
        )
    }
    return csv(listOf("Date", "Type", "Name", "Note", "Amount"), rows)
}

/**
 * Every entry with [party] across all projects, oldest first, with the balance after each one.
 * A balance above zero means the party owes us; below zero means we owe them.
 */
fun partyStatementCsv(party: Party, entries: List<MoneyEntry>, projectNames: Map<String, String>): String {
    var balance = 0L
    val rows = entries.filter { it.partyId == party.id }
        .sortedWith(compareBy({ it.date }, { it.createdAt }))
        .map { entry ->
            balance += entry.partyEffect
            listOf(
                entry.date.asCsvDate(),
                text(projectNames[entry.projectId].orEmpty()),
                text(entry.type.label),
                text(entry.note),
                entry.amount.asCsvAmount(),
                balance.asCsvAmount()
            )
        }
    return csv(listOf("Date", "Project", "Type", "Note", "Amount", "Balance"), rows)
}

/** Paise as plain rupees with two decimals, e.g. 125000.00 or -99.50. */
internal fun Long.asCsvAmount(): String =
    BigDecimal(this).movePointLeft(2).setScale(2, RoundingMode.UNNECESSARY).toPlainString()

internal fun LocalDate.asCsvDate(): String = format(csvDate)

/**
 * A cell typed by a user. Spreadsheets run a cell starting with = + - or @ as a formula,
 * so such text is prefixed with an apostrophe to keep it as text. Not for amounts.
 */
internal fun text(value: String): String =
    if (value.isNotEmpty() && value[0] in "=+-@\t\r") "'$value" else value

/** Quotes a field that holds a comma, a quote or a line break. */
internal fun quote(field: String): String =
    if (field.any { it == ',' || it == '"' || it == '\n' || it == '\r' }) "\"" + field.replace("\"", "\"\"") + "\""
    else field

private fun csv(header: List<String>, rows: List<List<String>>): String =
    (listOf(header) + rows).joinToString(NEWLINE, postfix = NEWLINE) { row -> row.joinToString(",") { quote(it) } }
