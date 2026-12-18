package com.yugentech.neev.ui.bills

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.yugentech.neev.data.Bill
import com.yugentech.neev.data.BillItem
import com.yugentech.neev.data.BillSide
import com.yugentech.neev.data.BillType
import com.yugentech.neev.data.BillWithItems
import com.yugentech.neev.data.Business
import com.yugentech.neev.data.PartyType
import com.yugentech.neev.data.financialYear
import com.yugentech.neev.data.newId
import com.yugentech.neev.logic.LineItem
import com.yugentech.neev.logic.asInput
import com.yugentech.neev.logic.asInvoice
import com.yugentech.neev.logic.asQuantity
import com.yugentech.neev.logic.asRateText
import com.yugentech.neev.logic.asRupees
import com.yugentech.neev.logic.asSide
import com.yugentech.neev.logic.grandTotal
import com.yugentech.neev.logic.gstRates
import com.yugentech.neev.logic.gstStates
import com.yugentech.neev.logic.isValidBillNumber
import com.yugentech.neev.logic.toDocument
import com.yugentech.neev.logic.toPaise
import com.yugentech.neev.ui.parties.PartyForm
import com.yugentech.neev.ui.project.TabList
import com.yugentech.neev.ui.shared.ActionButton
import com.yugentech.neev.ui.shared.AppBar
import com.yugentech.neev.ui.shared.BlockMargin
import com.yugentech.neev.ui.shared.Choices
import com.yugentech.neev.ui.shared.ConfirmDelete
import com.yugentech.neev.ui.shared.DateInput
import com.yugentech.neev.ui.shared.EmptyNote
import com.yugentech.neev.ui.shared.FormSheet
import com.yugentech.neev.ui.shared.LedgerRow
import com.yugentech.neev.ui.shared.NumberInput
import com.yugentech.neev.ui.shared.PageMargin
import com.yugentech.neev.ui.shared.PageTitle
import com.yugentech.neev.ui.shared.Picker
import com.yugentech.neev.ui.shared.QuietButton
import com.yugentech.neev.ui.shared.SectionHeader
import com.yugentech.neev.ui.shared.SheetMargin
import com.yugentech.neev.ui.shared.TextInput
import com.yugentech.neev.ui.shared.onSheet
import com.yugentech.neev.ui.theme.Neev
import java.io.Serializable
import java.time.LocalDate
import org.koin.androidx.compose.koinViewModel
import org.koin.core.parameter.parametersOf

private const val NEW_LINE = -1
private const val MAX_DESCRIPTION = 500

/** In paise. Far above any real bill, and low enough for the totals to be added up safely. */
private const val MAX_AMOUNT = 1e15
private const val DAYS_VALID = 15L

/** From ₹50,000, a tax invoice to an unregistered buyer must carry their address and state. */
private const val BUYER_DETAILS_FROM = 50_000_00L

/** An item as typed. Text stays text until the bill is saved, so nothing is lost on rotation. */
private data class LineDraft(
    val description: String = "",
    val hsn: String = "",
    val quantity: String = "",
    val unit: String = "",
    val rate: String = "",
    val gstPercent: String = "18"
) : Serializable {
    private val rough: Double get() = (quantity.toDoubleOrNull() ?: 0.0) * (rate.toPaise() ?: 0L)

    val amount: Long get() = if (rough < MAX_AMOUNT) toItem("", 0).run { LineItem("", "", quantity, "", rate) }.taxable else 0L

    fun isComplete(charged: Boolean) = description.isNotBlank() && amount > 0 &&
        (!charged || (gstPercent.toDoubleOrNull() ?: -1.0) in 0.0..100.0)

    fun toItem(billId: String, position: Int) = BillItem(
        billId = billId, position = position, description = description, hsn = hsn,
        quantity = quantity.toDoubleOrNull() ?: 0.0, unit = unit, rate = rate.toPaise() ?: 0L,
        gstPercent = gstPercent.toDoubleOrNull() ?: 0.0
    )
}

private fun BillItem.toDraft() =
    LineDraft(description, hsn, quantity.asQuantity(), unit, rate.asInput(), gstPercent.asQuantity())

private val yearPair = Regex("(?<!\\d)(\\d{2})-(\\d{2})(?!\\d)")

/** Points out a number such as INV/26-27/005 on a date in another financial year. */
private fun otherYear(number: String, date: LocalDate): String? {
    val (from, to) = yearPair.find(number)?.destructured ?: return null
    val year = date.financialYear % 100
    if ((from.toInt() + 1) % 100 != to.toInt() || from.toInt() == year) return null
    return "This number is for $from-$to, but the date falls in another financial year."
}

/**
 * Writes a bill. With [billId] it edits that one or, with [asInvoice], starts an invoice from that
 * quotation. Without it, it starts a new bill of [type].
 */
@Composable
fun BillFormScreen(
    projectId: String,
    type: BillType?,
    billId: String?,
    asInvoice: Boolean,
    onBack: () -> Unit,
    onSaved: (String) -> Unit,
    viewModel: BillsViewModel = koinViewModel { parametersOf(projectId) }
) {
    val loaded by viewModel.data.collectAsStateWithLifecycle()
    var businessSaved by rememberSaveable { mutableStateOf(false) }
    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(viewModel) { viewModel.messages.collect { snackbar.showSnackbar(it) } }
    // Followed as state, so a save that ends after the phone was rotated still closes the form.
    val savedId by viewModel.savedBillId.collectAsStateWithLifecycle()
    LaunchedEffect(savedId) {
        savedId?.let {
            viewModel.savedShown()
            onSaved(it)
        }
    }

    val data = loaded
    val business = data?.business
    val source = data?.bills?.firstOrNull { it.bill.id == billId }
    if (data == null || business == null || (billId != null && source == null)) {
        Scaffold(topBar = { AppBar("", onBack) }, snackbarHost = { SnackbarHost(snackbar) }) { Box(Modifier.padding(it)) }
        // A bill can't be made without a seller, so their details come first.
        if (data != null && business == null && !businessSaved) {
            BusinessForm(
                null,
                onSave = { businessSaved = true; viewModel.save(it) },
                onDismiss = { if (!businessSaved) onBack() }
            )
        }
    } else {
        // Held as it was when the form opened, so a change elsewhere doesn't move it underneath.
        val start = remember {
            if (asInvoice) source?.asInvoice("", LocalDate.now()) else source
        }
        BillForm(
            data = data,
            business = business,
            start = start,
            type = start?.bill?.type ?: type ?: BillType.INVOICE,
            isNew = billId == null || asInvoice,
            viewModel = viewModel,
            snackbar = snackbar,
            onBack = onBack
        )
    }
}

@Composable
private fun BillForm(
    data: BillsData,
    business: Business,
    start: BillWithItems?,
    type: BillType,
    isNew: Boolean,
    viewModel: BillsViewModel,
    snackbar: SnackbarHostState,
    onBack: () -> Unit
) {
    val isInvoice = type == BillType.INVOICE
    // An edited bill keeps the details it was sent with.
    val sent = start?.bill?.takeUnless { isNew }
    val seller = sent?.seller ?: business.asSide()
    val charged = seller.gstin.isNotBlank()
    val today = LocalDate.now()

    val id = rememberSaveable { start?.bill?.id ?: newId() }
    var number by rememberSaveable { mutableStateOf(start?.bill?.number.orEmpty()) }
    // A number the user typed, or one already on the bill, is never replaced by a suggestion.
    var ownNumber by rememberSaveable { mutableStateOf(!isNew) }
    var date by rememberSaveable { mutableStateOf(start?.bill?.date ?: today) }
    var lastDate by rememberSaveable { mutableStateOf(start?.bill?.lastDate ?: today.plusDays(DAYS_VALID)) }
    var buyerId by rememberSaveable { mutableStateOf(start?.bill?.partyId) }
    var buyerChanged by rememberSaveable { mutableStateOf(false) }
    var place by rememberSaveable { mutableStateOf(start?.bill?.placeOfSupply ?: data.project.siteState) }
    var lines by rememberSaveable { mutableStateOf(start?.items.orEmpty().map { it.toDraft() }) }
    var notes by rememberSaveable { mutableStateOf(start?.bill?.notes.orEmpty()) }
    var changed by rememberSaveable { mutableStateOf(false) }
    var lineIndex by rememberSaveable { mutableStateOf<Int?>(null) }
    // The party being edited, or an empty string for a new one.
    var partyFormId by rememberSaveable { mutableStateOf<String?>(null) }
    var leaving by rememberSaveable { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }

    LaunchedEffect(date.financialYear) {
        if (!ownNumber) {
            val suggested = viewModel.suggestNumber(type, date)
            // Checked again, as the user may have typed one meanwhile.
            if (!ownNumber) number = suggested
        }
    }
    BackHandler(enabled = changed) { leaving = true }

    val buyer = data.parties.firstOrNull { it.id == buyerId }
    val buyerSide = sent?.buyer?.takeUnless { buyerChanged } ?: buyer?.asSide() ?: BillSide("")
    val bill = Bill(
        id = id, projectId = data.project.id, partyId = buyerId.orEmpty(), type = type, number = number.trim(),
        date = date, lastDate = lastDate, placeOfSupply = place.takeIf { charged }, notes = notes.trim(),
        quotationId = start?.bill?.quotationId, seller = seller, buyer = buyerSide,
        createdAt = start?.bill?.createdAt ?: System.currentTimeMillis()
    )
    val items = lines.mapIndexed { index, line -> line.toItem(id, index) }
    val document = bill.toDocument(items)

    val needsBuyerDetails = isInvoice && charged && buyer != null && buyerSide.gstin.isBlank() &&
        (buyerSide.address.isBlank() || buyerSide.state == null) && document.grandTotal() >= BUYER_DETAILS_FROM
    val missing = when {
        buyer == null -> "Choose who the bill is for."
        charged && place == null -> "Choose the state the site is in. It decides the GST."
        !isValidBillNumber(bill.number) -> "The number can have up to 16 letters, digits, - and /."
        lines.isEmpty() -> "Add at least one item."
        lines.any { !it.isComplete(charged) } -> "Fill in the rate and GST on every item."
        needsBuyerDetails -> "GST rules ask for the buyer's address and state on an invoice of ₹50,000 or more."
        else -> null
    }

    Scaffold(
        topBar = { AppBar(data.project.name, onBack = { if (changed) leaving = true else onBack() }) },
        // Above the keyboard, which is often still open when Save is tapped.
        snackbarHost = { SnackbarHost(snackbar, Modifier.imePadding()) }
    ) { padding ->
        TabList(Modifier.fillMaxSize().padding(padding).imePadding()) {
            item { PageTitle(if (isNew) "New" else "Edit", type.label) }
            item {
                Column(Modifier.onSheet().padding(SheetMargin), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Picker(
                        "Bill to", data.parties.sortedBy { it.type != PartyType.CLIENT }, buyer, { it.name }
                    ) { if (it.id != buyerId) buyerChanged = true; buyerId = it.id; changed = true }
                    Row {
                        QuietButton("Add a party") { partyFormId = "" }
                        if (buyer != null) QuietButton("Edit details") { partyFormId = buyer.id }
                    }
                    if (charged) {
                        Picker(
                            "State the site is in", gstStates, gstStates.firstOrNull { it.code == place }, { it.name }
                        ) { place = it.code; changed = true }
                    }
                    TextInput(number, { number = it; ownNumber = true; changed = true }, "Number")
                    otherYear(number, date)?.let { Text(it, color = Neev.colors.caution) }
                    DateInput(date, "Date", latest = if (isInvoice) today else null) {
                        date = it
                        lastDate = maxOf(lastDate, it)
                        changed = true
                    }
                    DateInput(lastDate, document.untilLabel) { lastDate = maxOf(it, date); changed = true }
                }
            }
            item { SectionHeader("Items", "Add item") { lineIndex = NEW_LINE } }
            if (lines.isEmpty()) item { EmptyNote("Add each kind of work or material with its quantity and rate.") }
            itemsIndexed(document.items) { index, line ->
                LedgerRow(
                    title = line.description,
                    figure = line.taxable.asRupees(),
                    modifier = Modifier.onSheet(index, document.items.size),
                    detail = itemDetail(line, charged),
                    onClick = { lineIndex = index }
                )
            }
            if (lines.isNotEmpty()) billTotals(document)
            item {
                Column(Modifier.padding(top = 20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Column(Modifier.onSheet().padding(SheetMargin)) {
                        TextInput(
                            notes, { notes = it; changed = true }, "Notes, such as payment terms", singleLine = false
                        )
                    }
                    if (missing != null) {
                        Text(missing, Modifier.padding(horizontal = PageMargin), color = Neev.colors.inkSoft)
                    }
                    ActionButton(
                        "Save ${type.label.lowercase()}", Modifier.padding(horizontal = BlockMargin),
                        enabled = missing == null && !saving
                    ) {
                        saving = true
                        // The view model reports a saved bill through savedBillId, and says why when it isn't saved.
                        viewModel.save(bill, items) { saving = false }
                    }
                }
            }
        }
    }

    lineIndex?.let { index ->
        LineForm(
            line = lines.getOrNull(index),
            charged = charged,
            onSave = { line ->
                lines = if (index == NEW_LINE) lines + line else lines.mapIndexed { i, old -> if (i == index) line else old }
                changed = true
            },
            onDelete = { lines = lines.filterIndexed { i, _ -> i != index }; changed = true },
            onDismiss = { lineIndex = null }
        )
    }
    partyFormId?.let { partyId ->
        PartyForm(
            data.parties.firstOrNull { it.id == partyId },
            onSave = { viewModel.save(it); buyerId = it.id; buyerChanged = true; changed = true },
            onDismiss = { partyFormId = null }
        )
    }
    if (leaving) {
        ConfirmDelete(
            action = "Discard changes",
            warning = "What you typed on this bill is lost.",
            onConfirm = onBack,
            onDismiss = { leaving = false },
            dismissLabel = "Keep writing"
        )
    }
}

@Composable
private fun LineForm(
    line: LineDraft?,
    charged: Boolean,
    onSave: (LineDraft) -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit
) {
    val isNew = rememberSaveable { line == null }
    var draft by rememberSaveable { mutableStateOf(line ?: LineDraft()) }
    FormSheet(
        title = if (isNew) "Add item" else "Edit item",
        canSave = draft.isComplete(charged),
        onSave = { close ->
            onSave(draft.copy(description = draft.description.trim(), hsn = draft.hsn.trim(), unit = draft.unit.trim()))
            close()
        },
        onDismiss = onDismiss,
        onDelete = if (isNew) null else onDelete,
        deleteLabel = "Remove item",
        deleteWarning = "It's taken off this bill."
    ) {
        TextInput(
            draft.description, { draft = draft.copy(description = it.take(MAX_DESCRIPTION)) }, "Work or material",
            singleLine = false
        )
        NumberInput(draft.quantity, { draft = draft.copy(quantity = it) }, "Quantity")
        TextInput(draft.unit, { draft = draft.copy(unit = it) }, "Unit, such as sqft or nos")
        NumberInput(draft.rate, { draft = draft.copy(rate = it) }, if (charged) "Rate before GST (₹)" else "Rate (₹)")
        if (charged) {
            NumberInput(draft.gstPercent, { draft = draft.copy(gstPercent = it) }, "GST rate (%)")
            Choices(gstRates, draft.gstPercent.toDoubleOrNull(), { it?.asRateText().orEmpty() }) {
                draft = draft.copy(gstPercent = it?.asQuantity().orEmpty())
            }
            TextInput(draft.hsn, { draft = draft.copy(hsn = it) }, "HSN or SAC code", KeyboardType.Number)
        }
        Text("Amount ${draft.amount.asRupees()}", color = Neev.colors.inkSoft)
    }
}
