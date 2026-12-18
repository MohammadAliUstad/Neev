package com.yugentech.neev.ui.bills

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Storefront
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.yugentech.neev.data.Bill
import com.yugentech.neev.data.BillType
import com.yugentech.neev.logic.asRupees
import com.yugentech.neev.logic.asText
import com.yugentech.neev.logic.grandTotal
import com.yugentech.neev.logic.toDocument
import com.yugentech.neev.logic.totals
import com.yugentech.neev.ui.project.TabList
import com.yugentech.neev.ui.shared.AnimatedRupees
import com.yugentech.neev.ui.shared.AppBar
import com.yugentech.neev.ui.shared.EmptyNote
import com.yugentech.neev.ui.shared.HeaderFacts
import com.yugentech.neev.ui.shared.HeaderFigure
import com.yugentech.neev.ui.shared.LedgerRow
import com.yugentech.neev.ui.shared.MarkIcon
import com.yugentech.neev.ui.shared.Masthead
import com.yugentech.neev.ui.shared.PageMargin
import com.yugentech.neev.ui.shared.PageTitle
import com.yugentech.neev.ui.shared.SectionHeader
import com.yugentech.neev.ui.shared.Tag
import com.yugentech.neev.ui.shared.Tone
import com.yugentech.neev.ui.shared.onSheet
import com.yugentech.neev.ui.theme.Neev
import java.time.LocalDate
import org.koin.androidx.compose.koinViewModel
import org.koin.core.parameter.parametersOf

/** A project's quotations and invoices. */
@Composable
fun BillsScreen(
    projectId: String,
    onBack: () -> Unit,
    onOpenBill: (String) -> Unit,
    onNewBill: (BillType) -> Unit,
    viewModel: BillsViewModel = koinViewModel { parametersOf(projectId) }
) {
    val loaded by viewModel.data.collectAsStateWithLifecycle()
    var editingBusiness by rememberSaveable { mutableStateOf(false) }
    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(viewModel) { viewModel.messages.collect { snackbar.showSnackbar(it) } }

    Scaffold(
        topBar = { AppBar(loaded?.project?.name.orEmpty(), onBack) },
        snackbarHost = { SnackbarHost(snackbar) }
    ) { padding ->
        val data = loaded ?: return@Scaffold
        val business = data.business
        val totals = remember(data.bills) { data.bills.associate { it.bill.id to it.toDocument().grandTotal() } }
        val (invoices, quotations) = data.bills.partition { it.bill.type == BillType.INVOICE }
        val standing = invoices.filterNot { it.bill.cancelled }
        val invoiced = standing.mapNotNull { it.bill.quotationId }.toSet()

        TabList(Modifier.fillMaxSize().padding(padding)) {
            item { PageTitle("Site", "Bills") }
            item {
                Masthead {
                    HeaderFigure("Invoiced", Modifier.padding(horizontal = PageMargin)) {
                        AnimatedRupees(standing.sumOf { totals.getValue(it.bill.id) }, color = Neev.section.onFill)
                    }
                    HeaderFacts(
                        "Invoices" to standing.size.toString(),
                        "Quotations" to quotations.size.toString(),
                        modifier = Modifier.padding(top = 10.dp)
                    )
                }
            }
            item {
                Column(Modifier.padding(top = 8.dp)) {
                    LedgerRow(
                        title = business?.name ?: "Add your business details",
                        figure = "",
                        modifier = Modifier.onSheet(),
                        detail = when {
                            business == null -> "Printed at the top of every bill"
                            business.gstin.isEmpty() -> "Your business, not registered for GST"
                            else -> "Your business, GSTIN ${business.gstin}"
                        },
                        leading = { MarkIcon(Icons.Rounded.Storefront) },
                        onClick = { editingBusiness = true }
                    )
                }
            }
            item { SectionHeader("Invoices", "New invoice") { onNewBill(BillType.INVOICE) } }
            if (invoices.isEmpty()) {
                item { EmptyNote("Bill the client for work done. Each invoice is added to Money too.") }
            }
            itemsIndexed(invoices, key = { _, saved -> saved.bill.id }) { index, saved ->
                BillRow(
                    saved.bill, totals.getValue(saved.bill.id),
                    if (saved.bill.cancelled) Tag("Cancelled", Tone.QUIET) else null,
                    Modifier.animateItem().onSheet(index, invoices.size), onOpenBill
                )
            }
            item { SectionHeader("Quotations", "New quotation") { onNewBill(BillType.QUOTATION) } }
            if (quotations.isEmpty()) {
                item { EmptyNote("Send the client a price first, then turn it into an invoice.") }
            }
            itemsIndexed(quotations, key = { _, saved -> saved.bill.id }) { index, saved ->
                val until = saved.bill.lastDate
                BillRow(
                    saved.bill, totals.getValue(saved.bill.id),
                    when {
                        saved.bill.id in invoiced -> Tag("Invoiced", Tone.GOOD)
                        until < LocalDate.now() -> Tag("Expired ${until.asText()}", Tone.WAITING)
                        else -> Tag("Valid until ${until.asText()}", Tone.QUIET)
                    },
                    Modifier.animateItem().onSheet(index, quotations.size), onOpenBill
                )
            }
        }
        if (editingBusiness) {
            BusinessForm(business, onSave = viewModel::save, onDismiss = { editingBusiness = false })
        }
    }
}

@Composable
private fun BillRow(bill: Bill, total: Long, tag: Tag?, modifier: Modifier, onOpen: (String) -> Unit) {
    LedgerRow(
        title = bill.buyer.name,
        figure = total.asRupees(),
        modifier = modifier,
        detail = "${bill.number} · ${bill.date.asText()}",
        figureColor = if (bill.cancelled) Neev.colors.inkSoft else Neev.colors.ink,
        tag = tag,
        leading = { MarkIcon(Icons.Rounded.Description) },
        onClick = { onOpen(bill.id) }
    )
}
