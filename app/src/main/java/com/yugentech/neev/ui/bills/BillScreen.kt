package com.yugentech.neev.ui.bills

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.yugentech.neev.data.BillType
import com.yugentech.neev.logic.BillDocument
import com.yugentech.neev.logic.BillKind
import com.yugentech.neev.logic.LineItem
import com.yugentech.neev.logic.asQuantity
import com.yugentech.neev.logic.asRateText
import com.yugentech.neev.logic.asRupees
import com.yugentech.neev.logic.asText
import com.yugentech.neev.logic.grandTotal
import com.yugentech.neev.logic.toDocument
import com.yugentech.neev.logic.totals
import com.yugentech.neev.ui.project.TabList
import com.yugentech.neev.ui.shared.ActionButton
import com.yugentech.neev.ui.shared.AnimatedRupees
import com.yugentech.neev.ui.shared.AppBar
import com.yugentech.neev.ui.shared.BarButton
import com.yugentech.neev.ui.shared.BlockMargin
import com.yugentech.neev.ui.shared.ConfirmDelete
import com.yugentech.neev.ui.shared.EmptyNote
import com.yugentech.neev.ui.shared.HeaderFacts
import com.yugentech.neev.ui.shared.HeaderFigure
import com.yugentech.neev.ui.shared.LedgerRow
import com.yugentech.neev.ui.shared.MarkIcon
import com.yugentech.neev.ui.shared.Masthead
import com.yugentech.neev.ui.shared.PageMargin
import com.yugentech.neev.ui.shared.PageTitle
import com.yugentech.neev.ui.shared.QuietButton
import com.yugentech.neev.ui.shared.SectionHeader
import com.yugentech.neev.ui.shared.onSheet
import com.yugentech.neev.ui.shared.shareBill
import com.yugentech.neev.ui.theme.Neev
import kotlinx.coroutines.launch
import org.koin.androidx.compose.koinViewModel
import org.koin.core.parameter.parametersOf

/** One saved quotation or invoice. */
@Composable
fun BillScreen(
    projectId: String,
    billId: String,
    onBack: () -> Unit,
    onEdit: () -> Unit,
    onMakeInvoice: () -> Unit,
    onOpenBill: (String) -> Unit,
    viewModel: BillsViewModel = koinViewModel { parametersOf(projectId) }
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val loaded by viewModel.data.collectAsStateWithLifecycle()
    var removing by rememberSaveable { mutableStateOf(false) }
    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(viewModel) { viewModel.messages.collect { snackbar.showSnackbar(it) } }

    val saved = loaded?.bills?.firstOrNull { it.bill.id == billId }

    Scaffold(
        topBar = {
            AppBar(loaded?.project?.name.orEmpty(), onBack) {
                if (saved != null && !saved.bill.cancelled) BarButton("Edit", onClick = onEdit)
            }
        },
        snackbarHost = { SnackbarHost(snackbar) }
    ) { padding ->
        if (saved == null) return@Scaffold
        val bill = saved.bill
        val isInvoice = bill.type == BillType.INVOICE
        val document = remember(saved) { saved.toDocument() }
        val items = document.items
        val invoice = loaded?.bills?.firstOrNull { it.bill.quotationId == bill.id && !it.bill.cancelled }?.bill

        TabList(Modifier.fillMaxSize().padding(padding)) {
            item { PageTitle(document.title, bill.number) }
            item {
                Masthead {
                    HeaderFigure(bill.buyer.name, Modifier.padding(horizontal = PageMargin)) {
                        AnimatedRupees(document.grandTotal(), color = Neev.section.onFill)
                    }
                    HeaderFacts(
                        "Date" to bill.date.asText(),
                        document.untilLabel to bill.lastDate.asText(),
                        modifier = Modifier.padding(top = 10.dp)
                    )
                }
            }
            item {
                Column(Modifier.padding(top = 8.dp)) {
                    if (bill.cancelled) {
                        EmptyNote("Cancelled. It keeps its number, but no longer counts as money owed to you.")
                    } else {
                        ActionButton("Share as PDF", Modifier.padding(horizontal = BlockMargin)) {
                            scope.launch { context.shareBill(document) }
                        }
                    }
                    if (invoice != null) {
                        LedgerRow(
                            "Invoice ${invoice.number}", "", Modifier.padding(top = 8.dp).onSheet(),
                            detail = "Made from this quotation",
                            leading = { MarkIcon(Icons.Rounded.Description) }, onClick = { onOpenBill(invoice.id) }
                        )
                    } else if (!isInvoice) {
                        QuietButton(
                            "Turn into an invoice", Modifier.fillMaxWidth().padding(horizontal = BlockMargin),
                            onClick = onMakeInvoice
                        )
                    }
                }
            }

            item { SectionHeader("Items") }
            itemsIndexed(items) { index, line ->
                LedgerRow(
                    title = line.description,
                    figure = line.taxable.asRupees(),
                    modifier = Modifier.onSheet(index, items.size),
                    detail = itemDetail(line, document.charged)
                )
            }
            billTotals(document)
            if (bill.notes.isNotBlank()) {
                item { SectionHeader("Notes") }
                item { EmptyNote(bill.notes) }
            }
            if (!bill.cancelled) item {
                QuietButton(
                    if (isInvoice) "Cancel invoice" else "Delete quotation",
                    Modifier.fillMaxWidth().padding(top = 16.dp),
                    color = Neev.colors.oxide
                ) { removing = true }
            }
        }
        if (removing) {
            ConfirmDelete(
                action = if (isInvoice) "Cancel invoice" else "Delete quotation",
                warning = if (isInvoice) {
                    "It stays on record with its number, but stops counting as money owed. This can't be undone. " +
                        "If you already reported it for GST, ask your accountant about a credit note."
                } else {
                    "This can't be undone."
                },
                onConfirm = { if (isInvoice) viewModel.cancelInvoice(bill) else viewModel.deleteQuotation(bill, onBack) },
                onDismiss = { removing = false },
                dismissLabel = "Keep it"
            )
        }
    }
}

fun itemDetail(line: LineItem, charged: Boolean): String {
    val quantity = "${line.quantity.asQuantity()} ${line.unit}".trim()
    return "$quantity at ${line.rate.asRupees()}" + if (charged) " · GST ${line.gstPercent.asRateText()}" else ""
}

/** The amounts under a bill's items, down to what is payable. */
fun LazyListScope.billTotals(document: BillDocument) {
    val totals = document.totals()
    val lines = buildList {
        if (document.charged) {
            add("Before tax" to totals.taxable)
            if (document.interState) {
                add("IGST" to totals.igst)
            } else {
                add("CGST" to totals.cgst)
                add(document.stateTaxLabel to totals.sgst)
            }
        }
        if (totals.roundOff != 0L) add("Round-off" to totals.roundOff)
    }
    item { SectionHeader("Total") }
    itemsIndexed(lines) { index, (label, amount) ->
        LedgerRow(label, amount.asRupees(), Modifier.onSheet(index, lines.size + 1))
    }
    item {
        LedgerRow(
            if (document.kind == BillKind.INVOICE) "Total to pay" else "Total",
            totals.total.asRupees(), Modifier.onSheet(lines.size, lines.size + 1),
            figureColor = Neev.section.accent
        )
    }
}
