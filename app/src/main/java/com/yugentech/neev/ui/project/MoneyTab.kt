package com.yugentech.neev.ui.project

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.yugentech.neev.data.MoneyEntry
import com.yugentech.neev.data.MoneyType
import com.yugentech.neev.export.moneyCsv
import com.yugentech.neev.logic.ProjectData
import com.yugentech.neev.logic.asInput
import com.yugentech.neev.logic.asRupees
import com.yugentech.neev.logic.asText
import com.yugentech.neev.logic.toPaise
import com.yugentech.neev.ui.parties.PartyForm
import com.yugentech.neev.ui.shared.AnimatedRupees
import com.yugentech.neev.ui.shared.Choices
import com.yugentech.neev.ui.shared.DateInput
import com.yugentech.neev.ui.shared.EmptyNote
import com.yugentech.neev.ui.shared.FormSheet
import com.yugentech.neev.ui.shared.HeaderFacts
import com.yugentech.neev.ui.shared.HeaderFigure
import com.yugentech.neev.ui.shared.LedgerRow
import com.yugentech.neev.ui.shared.MarkIcon
import com.yugentech.neev.ui.shared.Masthead
import com.yugentech.neev.ui.shared.NumberInput
import com.yugentech.neev.ui.shared.PageMargin
import com.yugentech.neev.ui.shared.PageTitle
import com.yugentech.neev.ui.shared.Picker
import com.yugentech.neev.ui.shared.QuietButton
import com.yugentech.neev.ui.shared.SectionHeader
import com.yugentech.neev.ui.shared.Tag
import com.yugentech.neev.ui.shared.TextInput
import com.yugentech.neev.ui.shared.Tone
import com.yugentech.neev.ui.shared.onSheet
import com.yugentech.neev.ui.shared.shareCsv
import com.yugentech.neev.ui.theme.Neev
import java.time.LocalDate
import kotlinx.coroutines.launch

private const val NEW = "new"

/** Bills and payments mean nothing without knowing whose they are. */
private val MoneyType.needsParty: Boolean get() = this != MoneyType.EXPENSE && this != MoneyType.WAGE

/** Whether cash came in or went out. Bills and invoices have no sign until they are paid. */
private val MoneyType.sign: String
    get() = when (this) {
        MoneyType.RECEIVED -> "+"
        MoneyType.PAID, MoneyType.EXPENSE, MoneyType.WAGE -> "−"
        MoneyType.SALES_INVOICE, MoneyType.PURCHASE_BILL, MoneyType.SUBCONTRACT_BILL -> ""
    }

@Composable
fun MoneyTab(data: ProjectData, viewModel: ProjectViewModel, onOpenBill: (String) -> Unit, modifier: Modifier) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var filter by rememberSaveable { mutableStateOf<MoneyType?>(null) }
    var editingId by rememberSaveable { mutableStateOf<String?>(null) }
    val parties = data.parties.associateBy { it.id }
    val workers = data.workers.associateBy { it.id }
    val days = data.money.filter { filter == null || it.type == filter }.groupBy { it.date }
    val filters: List<MoneyType?> = listOf(null) + MoneyType.entries

    TabList(modifier) {
        item { PageTitle("Site", "Money") }
        item {
            Masthead {
                HeaderFigure("Cash in hand", Modifier.padding(horizontal = PageMargin)) {
                    AnimatedRupees(data.cashInHand, color = Neev.section.onFill)
                }
                HeaderFacts(
                    "Money in" to data.received.asRupees(),
                    "Money out" to (data.received - data.cashInHand).asRupees(),
                    modifier = Modifier.padding(top = 10.dp)
                )
            }
        }
        item { SectionHeader("Entries", "Add entry") { editingId = NEW } }
        item {
            Choices(filters, filter, { it?.label ?: "All" }, edge = 12.dp) { filter = it }
        }
        if (days.isEmpty()) item { EmptyNote("No entries here yet.") }
        days.forEach { (date, entries) ->
            item(key = date.toEpochDay()) {
                Text(
                    date.asText(),
                    style = MaterialTheme.typography.bodyMedium,
                    color = Neev.colors.inkSoft,
                    modifier = Modifier.animateItem().padding(start = PageMargin, top = 18.dp, bottom = 6.dp)
                )
            }
            itemsIndexed(entries, key = { _, entry -> entry.id }) { index, entry ->
                val who = entry.partyId?.let { parties[it]?.name } ?: entry.workerId?.let { workers[it]?.name }
                LedgerRow(
                    title = who ?: entry.note.ifBlank { entry.type.label },
                    figure = entry.type.sign + entry.amount.asRupees(),
                    modifier = Modifier.animateItem().onSheet(index, entries.size),
                    detail = listOf(entry.type.label, if (who != null) entry.note else "")
                        .filter { it.isNotBlank() }.joinToString(" · "),
                    figureColor = when (entry.type.sign) {
                        "+" -> Neev.colors.settled
                        "−" -> Neev.colors.oxide
                        else -> Neev.colors.ink
                    },
                    leading = {
                        when (entry.type.sign) {
                            "+" -> MarkIcon(Icons.Rounded.ArrowDownward, Neev.colors.settled)
                            "−" -> MarkIcon(Icons.Rounded.ArrowUpward, Neev.colors.oxide)
                            else -> MarkIcon(Icons.Rounded.Description, Neev.colors.inkSoft)
                        }
                    },
                    tag = if (entry.billId != null) Tag("From an invoice", Tone.QUIET) else null,
                    // An invoice's entry changes only through the invoice.
                    onClick = { if (entry.billId == null) editingId = entry.id else onOpenBill(entry.billId) }
                )
            }
        }
        if (data.money.isNotEmpty()) item {
            QuietButton("Export all entries as a spreadsheet", Modifier.fillMaxWidth().padding(top = 16.dp)) {
                scope.launch { context.shareCsv(moneyCsv(data), "${data.project.name} money") }
            }
        }
    }

    editingId?.let { id ->
        // Held while the form is open, so it keeps its title as it slides away after a delete.
        val entry = remember(id) { data.money.firstOrNull { it.id == id } }
        MoneyForm(data, entry, viewModel) { editingId = null }
    }
}

@Composable
private fun MoneyForm(data: ProjectData, entry: MoneyEntry?, viewModel: ProjectViewModel, onDismiss: () -> Unit) {
    var type by rememberSaveable { mutableStateOf(entry?.type ?: MoneyType.EXPENSE) }
    var amount by rememberSaveable { mutableStateOf(entry?.amount?.asInput().orEmpty()) }
    var partyId by rememberSaveable { mutableStateOf(entry?.partyId) }
    var note by rememberSaveable { mutableStateOf(entry?.note.orEmpty()) }
    var date by rememberSaveable { mutableStateOf(entry?.date ?: LocalDate.now()) }
    var addingParty by rememberSaveable { mutableStateOf(false) }
    val paise = amount.toPaise() ?: 0L
    val delete: (() -> Unit)? = if (entry != null) ({ viewModel.delete(entry) }) else null

    FormSheet(
        title = if (entry == null) "Add entry" else "Edit entry",
        canSave = paise > 0 && (!type.needsParty || partyId != null),
        onSave = { close ->
            val start = entry ?: MoneyEntry(projectId = data.project.id, type = type, amount = 0, date = date)
            viewModel.save(
                start.copy(
                    type = type, amount = paise, date = date, note = note.trim(),
                    partyId = if (type.needsParty) partyId else null
                )
            )
            close()
        },
        onDismiss = onDismiss,
        onDelete = delete
    ) {
        // Wages are paid from the Labour tab, where the worker is known.
        if (type != MoneyType.WAGE) {
            Picker("Type", MoneyType.entries - MoneyType.WAGE, type, { it.label }) { type = it }
        }
        NumberInput(amount, { amount = it }, "Amount (₹)")
        if (type.needsParty) {
            if (data.parties.isNotEmpty()) {
                Picker("Party", data.parties, data.parties.firstOrNull { it.id == partyId }, { it.name }) { partyId = it.id }
            }
            QuietButton("Add a party") { addingParty = true }
        }
        TextInput(note, { note = it }, "Note")
        DateInput(date, "Date") { date = it }
    }
    if (addingParty) {
        PartyForm(null, onSave = { viewModel.save(it); partyId = it.id }, onDismiss = { addingParty = false })
    }
}
