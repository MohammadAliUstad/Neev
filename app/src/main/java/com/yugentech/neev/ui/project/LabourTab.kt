package com.yugentech.neev.ui.project

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.yugentech.neev.data.Attendance
import com.yugentech.neev.data.MoneyEntry
import com.yugentech.neev.data.MoneyType
import com.yugentech.neev.data.Presence
import com.yugentech.neev.data.Worker
import com.yugentech.neev.logic.ProjectData
import com.yugentech.neev.logic.asInput
import com.yugentech.neev.logic.asRupees
import com.yugentech.neev.logic.toPaise
import com.yugentech.neev.ui.shared.Avatar
import com.yugentech.neev.ui.shared.DateInput
import com.yugentech.neev.ui.shared.DayStepper
import com.yugentech.neev.ui.shared.EmptyNote
import com.yugentech.neev.ui.shared.FormSheet
import com.yugentech.neev.ui.shared.HeaderFacts
import com.yugentech.neev.ui.shared.HeaderFigure
import com.yugentech.neev.ui.shared.Masthead
import com.yugentech.neev.ui.shared.NumberInput
import com.yugentech.neev.ui.shared.PageMargin
import com.yugentech.neev.ui.shared.PageTitle
import com.yugentech.neev.ui.shared.QuietButton
import com.yugentech.neev.ui.shared.SectionHeader
import com.yugentech.neev.ui.shared.SheetMargin
import com.yugentech.neev.ui.shared.StampToggle
import com.yugentech.neev.ui.shared.TextInput
import com.yugentech.neev.ui.shared.dial
import com.yugentech.neev.ui.shared.onSheet
import com.yugentech.neev.ui.theme.Neev
import java.time.LocalDate

private const val NEW = "new"
private const val MAX_OVERTIME = 12

@Composable
fun LabourTab(data: ProjectData, viewModel: ProjectViewModel, modifier: Modifier) {
    var date by rememberSaveable { mutableStateOf(LocalDate.now()) }
    var editingId by rememberSaveable { mutableStateOf<String?>(null) }
    var showRemoved by rememberSaveable { mutableStateOf(false) }
    var payingId by rememberSaveable { mutableStateOf<String?>(null) }

    val marks = data.attendance.filter { it.date == date }.associateBy { it.workerId }
    // Someone removed from the site still shows on days they were marked, and while wages are due.
    val (listed, removed) = data.workers.partition { it.active || it.id in marks || data.wagesDue(it) != 0L }
    val workers = if (showRemoved) listed + removed else listed
    val present = marks.values.count { it.presence != Presence.ABSENT }

    TabList(modifier) {
        item { PageTitle("Site", "Labour") }
        item {
            Masthead {
                DayStepper(date, latest = LocalDate.now()) { date = it }
                HeaderFigure("On site", Modifier.padding(horizontal = PageMargin).padding(top = 4.dp)) {
                    Text(
                        "$present of ${data.workers.count { it.active }}",
                        style = MaterialTheme.typography.displaySmall
                    )
                }
                HeaderFacts(
                    "Wages due" to data.workers.sumOf { data.wagesDue(it).coerceAtLeast(0) }.asRupees(),
                    "Overtime" to "${marks.values.sumOf { it.overtimeHours }} h",
                    modifier = Modifier.padding(top = 10.dp)
                )
            }
        }
        item { SectionHeader("Muster roll", "Add worker") { editingId = NEW } }
        if (workers.isEmpty()) item { EmptyNote("Add the people working on this site to mark their attendance.") }
        itemsIndexed(workers, key = { _, worker -> worker.id }) { index, worker ->
            val mark = marks[worker.id]
            MusterRow(
                worker = worker,
                mark = mark,
                due = data.wagesDue(worker),
                onMark = { presence ->
                    when {
                        mark == null -> viewModel.save(
                            Attendance(worker.id, date, worker.projectId, presence, dailyWage = worker.dailyWage)
                        )
                        // Tapping the chosen one again clears a mistaken mark.
                        mark.presence == presence -> viewModel.clear(mark)
                        presence == Presence.ABSENT -> viewModel.save(mark.copy(presence = presence, overtimeHours = 0))
                        else -> viewModel.save(mark.copy(presence = presence))
                    }
                },
                onOvertime = viewModel::addOvertime,
                onEdit = { editingId = worker.id },
                onPay = { payingId = worker.id },
                modifier = Modifier.animateItem().onSheet(index, workers.size)
            )
        }
        if (removed.isNotEmpty()) item {
            QuietButton(if (showRemoved) "Hide removed workers" else "Show removed workers", Modifier.padding(start = 8.dp)) {
                showRemoved = !showRemoved
            }
        }
    }

    editingId?.let { id ->
        WorkerForm(
            projectId = data.project.id,
            worker = data.workers.firstOrNull { it.id == id },
            onSave = viewModel::save,
            onDismiss = { editingId = null }
        )
    }
    data.workers.firstOrNull { it.id == payingId }?.let { worker ->
        WageForm(worker, data.wagesDue(worker), onSave = viewModel::save, onDismiss = { payingId = null })
    }
}

/** One line of the muster roll. */
@Composable
private fun MusterRow(
    worker: Worker,
    mark: Attendance?,
    due: Long,
    onMark: (Presence) -> Unit,
    onOvertime: (Attendance, Int) -> Unit,
    onEdit: () -> Unit,
    onPay: () -> Unit,
    modifier: Modifier
) {
    val soft = Neev.colors.inkSoft
    Column(modifier.padding(bottom = 6.dp)) {
        Row(
            Modifier
                .fillMaxWidth()
                .clickable(onClickLabel = "Edit worker", onClick = onEdit)
                .padding(start = SheetMargin, end = SheetMargin, top = 14.dp, bottom = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Avatar(worker.name)
            Column(Modifier.weight(1f)) {
                Text(worker.name, style = MaterialTheme.typography.titleMedium)
                Text(
                    listOf(worker.trade, "${worker.dailyWage.asRupees()} a day", if (worker.active) "" else "Removed")
                        .filter { it.isNotBlank() }.joinToString(" · "),
                    style = MaterialTheme.typography.bodyMedium,
                    color = soft
                )
                if (due != 0L) {
                    Text(
                        if (due > 0) "${due.asRupees()} due" else "${(-due).asRupees()} paid in advance",
                        style = MaterialTheme.typography.titleSmall,
                        color = if (due > 0) Neev.colors.oxide else Neev.colors.settled
                    )
                }
            }
        }
        val stamps: @Composable () -> Unit = { StampToggle(worker.name, mark?.presence, onMark) }
        val pay: @Composable () -> Unit = { QuietButton("Pay wages", onClick = onPay) }
        // Lined up under the name. At large text sizes the two no longer fit side by side.
        if (LocalDensity.current.fontScale > 1.15f) {
            Column(Modifier.padding(horizontal = SheetMargin)) { stamps(); pay() }
        } else {
            Row(
                Modifier.fillMaxWidth().padding(start = 66.dp, end = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) { stamps(); pay() }
        }
        AnimatedVisibility(mark != null && mark.presence != Presence.ABSENT) {
            val hours = mark?.overtimeHours ?: 0
            Row(
                Modifier.fillMaxWidth().padding(start = 72.dp, end = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Overtime", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, color = soft)
                IconButton(onClick = { mark?.let { onOvertime(it, -1) } }, enabled = hours > 0) {
                    Icon(Icons.Rounded.Remove, "One hour less")
                }
                Text("$hours h", style = MaterialTheme.typography.titleSmall)
                IconButton(onClick = { mark?.let { onOvertime(it, 1) } }, enabled = hours < MAX_OVERTIME) {
                    Icon(Icons.Rounded.Add, "One hour more")
                }
            }
        }
    }
}

@Composable
private fun WorkerForm(projectId: String, worker: Worker?, onSave: (Worker) -> Unit, onDismiss: () -> Unit) {
    val context = LocalContext.current
    var name by rememberSaveable { mutableStateOf(worker?.name.orEmpty()) }
    var trade by rememberSaveable { mutableStateOf(worker?.trade.orEmpty()) }
    var phone by rememberSaveable { mutableStateOf(worker?.phone.orEmpty()) }
    var wage by rememberSaveable { mutableStateOf(worker?.dailyWage?.asInput().orEmpty()) }
    val paise = wage.toPaise() ?: 0L
    val remove: (() -> Unit)? =
        if (worker != null && worker.active) ({ onSave(worker.copy(active = false)) }) else null

    FormSheet(
        title = if (worker == null) "Add worker" else "Edit worker",
        canSave = name.isNotBlank() && paise > 0,
        onSave = { close ->
            val start = worker ?: Worker(projectId = projectId, name = "", dailyWage = 0)
            onSave(start.copy(name = name.trim(), trade = trade.trim(), phone = phone.trim(), dailyWage = paise, active = true))
            close()
        },
        onDismiss = onDismiss,
        onDelete = remove,
        deleteLabel = "Remove from site",
        deleteWarning = "Past attendance and wages are kept."
    ) {
        if (worker?.active == false) Text("Saving puts ${worker.name} back on this site.", color = Neev.colors.inkSoft)
        TextInput(name, { name = it }, "Name")
        TextInput(trade, { trade = it }, "Trade, such as mason or helper")
        NumberInput(wage, { wage = it }, "Daily wage (₹)")
        TextInput(phone, { phone = it }, "Phone", KeyboardType.Phone)
        if (worker != null && worker.phone.isNotBlank()) {
            QuietButton("Call ${worker.name}") { context.dial(worker.phone) }
        }
    }
}

@Composable
private fun WageForm(worker: Worker, due: Long, onSave: (MoneyEntry) -> Unit, onDismiss: () -> Unit) {
    var amount by rememberSaveable { mutableStateOf(due.coerceAtLeast(0).asInput()) }
    var date by rememberSaveable { mutableStateOf(LocalDate.now()) }
    val paise = amount.toPaise() ?: 0L
    FormSheet(
        title = "Pay ${worker.name}",
        canSave = paise > 0,
        onSave = { close ->
            onSave(
                MoneyEntry(
                    projectId = worker.projectId, type = MoneyType.WAGE,
                    amount = paise, date = date, workerId = worker.id
                )
            )
            close()
        },
        onDismiss = onDismiss
    ) {
        Text("Paying more than is due is kept as an advance.", color = Neev.colors.inkSoft)
        NumberInput(amount, { amount = it }, "Amount (₹)")
        DateInput(date, "Paid on", latest = LocalDate.now()) { date = it }
    }
}
