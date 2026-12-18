package com.yugentech.neev.ui.project

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material.icons.rounded.LocalShipping
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.yugentech.neev.data.Material
import com.yugentech.neev.data.MaterialMove
import com.yugentech.neev.data.MaterialRequest
import com.yugentech.neev.data.MoveType
import com.yugentech.neev.data.QUANTITY_TOLERANCE
import com.yugentech.neev.data.RequestStatus
import com.yugentech.neev.logic.ProjectData
import com.yugentech.neev.logic.asQuantity
import com.yugentech.neev.logic.asText
import com.yugentech.neev.ui.shared.Choices
import com.yugentech.neev.ui.shared.ConfirmDelete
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
import com.yugentech.neev.ui.theme.Neev
import java.time.LocalDate

private const val NEW = "new"
private const val RECENT = 20

val MaterialRequest.isOpen get() = status == RequestStatus.PENDING || status == RequestStatus.APPROVED

/** Used up. A material that was only just added has nothing to run out of. */
private fun ProjectData.isOut(material: Material) =
    stock(material) <= QUANTITY_TOLERANCE && moves.any { it.materialId == material.id }

@Composable
fun MaterialTab(data: ProjectData, viewModel: ProjectViewModel, modifier: Modifier) {
    var requestId by rememberSaveable { mutableStateOf<String?>(null) }
    var recording by rememberSaveable { mutableStateOf(false) }
    var editingId by rememberSaveable { mutableStateOf<String?>(null) }
    var deletingId by rememberSaveable { mutableStateOf<String?>(null) }
    var showFinished by rememberSaveable { mutableStateOf(false) }
    var allMoves by rememberSaveable { mutableStateOf(false) }
    val materials = data.materials.associateBy { it.id }
    val orders = data.requests.filter { it.isOpen }.sortedBy { it.neededBy }
    val moves = if (allMoves) data.moves else data.moves.take(RECENT)
    val hasMaterials = data.materials.isNotEmpty()

    fun amount(quantity: Double, materialId: String) =
        "${quantity.asQuantity()} ${materials[materialId]?.unit.orEmpty()}"

    val finishedOrders = data.requests.filterNot { it.isOpen }

    TabList(modifier) {
        item { PageTitle("Site", "Material") }
        item {
            Masthead {
                HeaderFigure("To order", Modifier.padding(horizontal = PageMargin)) {
                    Text(orders.size.toString(), style = MaterialTheme.typography.displaySmall)
                }
                HeaderFacts(
                    "Materials kept" to data.materials.size.toString(),
                    "Out of stock" to data.materials.count { data.isOut(it) }.toString(),
                    modifier = Modifier.padding(top = 10.dp)
                )
            }
        }
        item { SectionHeader("Stock on site", "Add material") { editingId = NEW } }
        if (!hasMaterials) item { EmptyNote("Add cement, steel, sand or anything else you keep count of.") }
        itemsIndexed(data.materials, key = { _, material -> material.id }) { index, material ->
            LedgerRow(
                material.name, amount(data.stock(material), material.id),
                Modifier.animateItem().onSheet(index, data.materials.size),
                leading = { MarkIcon(Icons.Rounded.Inventory2) },
                tag = if (data.isOut(material)) Tag("Out of stock", Tone.BAD) else null,
                onClick = { editingId = material.id }
            )
        }

        item { SectionHeader("To order", "Add to list", enabled = hasMaterials) { requestId = NEW } }
        if (orders.isEmpty()) item { EmptyNote("Nothing to order.") }
        itemsIndexed(orders, key = { _, order -> order.id }) { index, order ->
            Column(Modifier.animateItem().onSheet(index, orders.size)) {
                LedgerRow(
                    title = materials[order.materialId]?.name.orEmpty(),
                    figure = amount(order.quantity, order.materialId),
                    leading = { MarkIcon(Icons.Rounded.LocalShipping) },
                    tag = if (order.neededBy < LocalDate.now()) {
                        Tag("Late, needed by ${order.neededBy.asText()}", Tone.BAD)
                    } else {
                        Tag("Needed by ${order.neededBy.asText()}", Tone.WAITING)
                    },
                    onClick = { requestId = order.id }
                )
                Row(Modifier.padding(start = 60.dp, bottom = 4.dp)) {
                    // Requests made before this became a list still wait to be confirmed.
                    if (order.status == RequestStatus.PENDING) {
                        QuietButton("Confirm") { viewModel.save(order.copy(status = RequestStatus.APPROVED)) }
                    } else {
                        QuietButton("Mark received") { viewModel.receive(order) }
                    }
                    QuietButton("Remove", color = Neev.colors.oxide) {
                        viewModel.save(order.copy(status = RequestStatus.REJECTED))
                    }
                }
            }
        }
        if (finishedOrders.isNotEmpty()) item {
            QuietButton(if (showFinished) "Hide past orders" else "Show past orders", Modifier.padding(start = 8.dp)) {
                showFinished = !showFinished
            }
        }
        if (showFinished) itemsIndexed(finishedOrders, key = { _, order -> order.id }) { index, order ->
            LedgerRow(
                title = materials[order.materialId]?.name.orEmpty(),
                figure = amount(order.quantity, order.materialId),
                modifier = Modifier.animateItem().onSheet(index, finishedOrders.size),
                tag = if (order.status == RequestStatus.RECEIVED) Tag("Received", Tone.GOOD) else Tag("Removed", Tone.QUIET)
            )
        }

        item { SectionHeader("Received and used", "Record", enabled = hasMaterials) { recording = true } }
        if (data.moves.isEmpty()) item { EmptyNote("Nothing recorded yet. Tap an entry later to delete it.") }
        itemsIndexed(moves, key = { _, move -> move.id }) { index, move ->
            val received = move.type == MoveType.RECEIVED
            LedgerRow(
                title = materials[move.materialId]?.name.orEmpty(),
                figure = (if (received) "+" else "−") + amount(move.quantity, move.materialId),
                modifier = Modifier.animateItem().onSheet(index, moves.size),
                detail = "${move.type.label} · ${move.date.asText()}",
                figureColor = if (received) Neev.colors.settled else Neev.colors.oxide,
                leading = {
                    if (received) MarkIcon(Icons.Rounded.ArrowDownward, Neev.colors.settled)
                    else MarkIcon(Icons.Rounded.ArrowUpward, Neev.colors.oxide)
                },
                onClick = { deletingId = move.id }
            )
        }
        if (data.moves.size > RECENT) item {
            QuietButton(if (allMoves) "Show recent only" else "Show all ${data.moves.size}", Modifier.fillMaxWidth()) {
                allMoves = !allMoves
            }
        }
    }

    editingId?.let { id ->
        // Held while the form is open, so it keeps its title as it slides away after a delete.
        val material = remember(id) { data.materials.firstOrNull { it.id == id } }
        MaterialForm(data, material, viewModel) { editingId = null }
    }
    requestId?.let { id ->
        val request = remember(id) { data.requests.firstOrNull { it.id == id } }
        RequestForm(data, request, viewModel::save) { requestId = null }
    }
    if (recording) MoveForm(data, viewModel) { recording = false }
    data.moves.firstOrNull { it.id == deletingId }?.let { move ->
        ConfirmDelete(
            action = "Delete entry",
            warning = "${materials[move.materialId]?.name.orEmpty()}, ${amount(move.quantity, move.materialId)} " +
                "${move.type.label.lowercase()} on ${move.date.asText()}. The stock changes to match.",
            onConfirm = { viewModel.delete(move) },
            onDismiss = { deletingId = null }
        )
    }
}

@Composable
private fun MaterialForm(data: ProjectData, material: Material?, viewModel: ProjectViewModel, onDismiss: () -> Unit) {
    var name by rememberSaveable { mutableStateOf(material?.name.orEmpty()) }
    var unit by rememberSaveable { mutableStateOf(material?.unit.orEmpty()) }
    val used = material != null &&
        (data.moves.any { it.materialId == material.id } || data.requests.any { it.materialId == material.id })
    val delete: (() -> Unit)? = if (material != null && !used) ({ viewModel.delete(material) {} }) else null
    FormSheet(
        title = if (material == null) "Add material" else "Edit material",
        canSave = name.isNotBlank() && unit.isNotBlank(),
        onSave = { close ->
            val start = material ?: Material(projectId = data.project.id, name = "", unit = "")
            viewModel.save(start.copy(name = name.trim(), unit = unit.trim()))
            close()
        },
        onDismiss = onDismiss,
        onDelete = delete,
        deleteLabel = "Delete material"
    ) {
        TextInput(name, { name = it }, "Material")
        TextInput(unit, { unit = it }, "Unit, such as bags or kg")
        if (used) Text("It has entries or orders, so it can be renamed but not deleted.", color = Neev.colors.inkSoft)
    }
}

@Composable
private fun RequestForm(
    data: ProjectData,
    request: MaterialRequest?,
    onSave: (MaterialRequest) -> Unit,
    onDismiss: () -> Unit
) {
    var materialId by rememberSaveable { mutableStateOf(request?.materialId ?: data.materials.firstOrNull()?.id) }
    var quantity by rememberSaveable { mutableStateOf(request?.quantity?.asQuantity().orEmpty()) }
    var neededBy by rememberSaveable { mutableStateOf(request?.neededBy ?: LocalDate.now().plusDays(1)) }
    val material = data.materials.firstOrNull { it.id == materialId }
    val amount = quantity.toDoubleOrNull() ?: 0.0
    FormSheet(
        title = if (request == null) "Add to order list" else "Edit order",
        canSave = amount > 0 && material != null,
        onSave = { close ->
            material?.let {
                val start = request
                    ?: MaterialRequest(projectId = it.projectId, materialId = it.id, quantity = amount, neededBy = neededBy)
                onSave(
                    start.copy(
                        materialId = it.id, quantity = amount, neededBy = neededBy, status = RequestStatus.APPROVED
                    )
                )
            }
            close()
        },
        onDismiss = onDismiss
    ) {
        Picker("Material", data.materials, material, { it.name }) { materialId = it.id }
        NumberInput(quantity, { quantity = it }, "Quantity (${material?.unit.orEmpty()})")
        DateInput(neededBy, "Needed by") { neededBy = it }
    }
}

@Composable
private fun MoveForm(data: ProjectData, viewModel: ProjectViewModel, onDismiss: () -> Unit) {
    var materialId by rememberSaveable { mutableStateOf(data.materials.firstOrNull()?.id) }
    var type by rememberSaveable { mutableStateOf(MoveType.USED) }
    var quantity by rememberSaveable { mutableStateOf("") }
    var date by rememberSaveable { mutableStateOf(LocalDate.now()) }
    var saving by remember { mutableStateOf(false) }
    val material = data.materials.firstOrNull { it.id == materialId }
    val amount = quantity.toDoubleOrNull() ?: 0.0
    val stock = material?.let(data::stock) ?: 0.0
    // The sheet stays open while saving, when the new entry has already lowered the stock.
    val tooMuch = !saving && type == MoveType.USED && amount > stock + QUANTITY_TOLERANCE
    FormSheet(
        title = "Record material",
        canSave = amount > 0 && material != null && !tooMuch && !saving,
        onSave = { close ->
            material?.let {
                saving = true
                viewModel.save(
                    MaterialMove(projectId = it.projectId, materialId = it.id, type = type, quantity = amount, date = date)
                ) { saved -> if (saved) close() else saving = false }
            }
        },
        onDismiss = onDismiss
    ) {
        Choices(MoveType.entries, type, { it.label }) { type = it }
        Picker("Material", data.materials, material, { it.name }) { materialId = it.id }
        NumberInput(quantity, { quantity = it }, "Quantity (${material?.unit.orEmpty()})")
        Text(
            (if (tooMuch) "Only " else "") + "${stock.asQuantity()} ${material?.unit.orEmpty()} in stock",
            color = if (tooMuch) Neev.colors.oxide else Neev.colors.inkSoft
        )
        DateInput(date, "Date", latest = LocalDate.now()) { date = it }
    }
}
