package com.yugentech.neev.ui.project

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.yugentech.neev.data.Task
import com.yugentech.neev.data.TaskProgress
import com.yugentech.neev.logic.ProjectData
import com.yugentech.neev.logic.asPercent
import com.yugentech.neev.logic.asQuantity
import com.yugentech.neev.logic.asText
import com.yugentech.neev.ui.shared.DateInput
import com.yugentech.neev.ui.shared.DimensionLine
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
import com.yugentech.neev.ui.shared.TextInput
import com.yugentech.neev.ui.shared.onSheet
import com.yugentech.neev.ui.theme.Neev
import java.time.LocalDate

private const val NEW = "new"

@Composable
fun TasksTab(data: ProjectData, viewModel: ProjectViewModel, modifier: Modifier) {
    var editingId by rememberSaveable { mutableStateOf<String?>(null) }
    var loggingId by rememberSaveable { mutableStateOf<String?>(null) }

    TabList(modifier) {
        item { PageTitle("Site", "Tasks") }
        item {
            val percent = "${data.overallProgress.asPercent()}%"
            Masthead {
                HeaderFigure("Planned work complete", Modifier.padding(horizontal = PageMargin)) {
                    Text(percent, style = MaterialTheme.typography.displaySmall)
                }
                DimensionLine(
                    data.overallProgress, "$percent complete",
                    Modifier.padding(horizontal = PageMargin, vertical = 4.dp),
                    mark = Neev.section.onFill, rule = Neev.section.onFill.copy(alpha = 0.5f)
                )
                HeaderFacts(
                    "Finished" to "${data.tasks.count { data.fraction(it) >= 1f }} of ${data.tasks.size}",
                    "Late" to data.tasks.count { data.fraction(it) < 1f && it.dueDate < LocalDate.now() }.toString(),
                    modifier = Modifier.padding(top = 6.dp)
                )
            }
        }
        item { SectionHeader("Tasks", "Add task") { editingId = NEW } }
        if (data.tasks.isEmpty()) {
            item { EmptyNote("Break the job into tasks with a planned quantity, then log work as it is done.") }
        }
        itemsIndexed(data.tasks, key = { _, task -> task.id }) { index, task ->
            TaskRow(
                task = task,
                done = data.done(task),
                fraction = data.fraction(task),
                onEdit = { editingId = task.id },
                onLog = { loggingId = task.id },
                modifier = Modifier.animateItem().onSheet(index, data.tasks.size)
            )
        }
    }

    editingId?.let { id ->
        // Held while the form is open, so it keeps its title as it slides away after a delete.
        val task = remember(id) { data.tasks.firstOrNull { it.id == id } }
        val delete: (() -> Unit)? = if (task != null) ({ viewModel.delete(task) }) else null
        TaskForm(data.project.id, task, onSave = viewModel::save, onDelete = delete, onDismiss = { editingId = null })
    }
    data.tasks.firstOrNull { it.id == loggingId }?.let { task ->
        ProgressForm(task, data.done(task), onSave = viewModel::save, onDismiss = { loggingId = null })
    }
}

@Composable
private fun TaskRow(
    task: Task,
    done: Double,
    fraction: Float,
    onEdit: () -> Unit,
    onLog: () -> Unit,
    modifier: Modifier
) {
    val late = fraction < 1f && task.dueDate.isBefore(LocalDate.now())
    val finished = fraction >= 1f
    val percent = "${fraction.asPercent()}%"
    val mark = when {
        late -> Neev.colors.oxide
        finished -> Neev.colors.settled
        else -> Neev.section.accent
    }
    Column(modifier) {
        Column(
            Modifier
                .clickable(onClickLabel = "Edit task", onClick = onEdit)
                .padding(start = SheetMargin, end = SheetMargin, top = 14.dp)
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Text(task.name, Modifier.weight(1f).alignByBaseline(), style = MaterialTheme.typography.titleMedium)
                Text(percent, Modifier.alignByBaseline(), style = MaterialTheme.typography.titleLarge, color = mark)
            }
            DimensionLine(fraction, "${task.name}, $percent complete", Modifier.padding(vertical = 6.dp), mark = mark)
        }
        Row(
            Modifier.fillMaxWidth().padding(start = SheetMargin, end = 8.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    "${done.asQuantity()} of ${task.plannedQuantity.asQuantity()} ${task.unit}",
                    style = MaterialTheme.typography.bodyMedium
                )
                Row(
                    Modifier.padding(top = 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val color = if (late || finished) mark else Neev.colors.inkSoft
                    Icon(
                        if (finished) Icons.Rounded.CheckCircle else Icons.Rounded.Schedule,
                        null, Modifier.size(16.dp), tint = color
                    )
                    Text(
                        when {
                            finished -> "Finished"
                            late -> "Late, was due ${task.dueDate.asText()}"
                            else -> "Due ${task.dueDate.asText()}"
                        },
                        style = MaterialTheme.typography.labelLarge,
                        color = color
                    )
                }
            }
            QuietButton("Log work", onClick = onLog)
        }
    }
}

@Composable
private fun TaskForm(
    projectId: String,
    task: Task?,
    onSave: (Task) -> Unit,
    onDelete: (() -> Unit)?,
    onDismiss: () -> Unit
) {
    var name by rememberSaveable { mutableStateOf(task?.name.orEmpty()) }
    var planned by rememberSaveable { mutableStateOf(task?.plannedQuantity?.asQuantity().orEmpty()) }
    var unit by rememberSaveable { mutableStateOf(task?.unit.orEmpty()) }
    var due by rememberSaveable { mutableStateOf(task?.dueDate ?: LocalDate.now().plusDays(7)) }
    val quantity = planned.toDoubleOrNull() ?: 0.0
    FormSheet(
        title = if (task == null) "Add task" else "Edit task",
        canSave = name.isNotBlank() && unit.isNotBlank() && quantity > 0,
        onSave = { close ->
            val start = task ?: Task(projectId = projectId, name = "", unit = "", plannedQuantity = 0.0, dueDate = due)
            onSave(start.copy(name = name.trim(), unit = unit.trim(), plannedQuantity = quantity, dueDate = due))
            close()
        },
        onDismiss = onDismiss,
        onDelete = onDelete,
        deleteLabel = "Delete task",
        deleteWarning = "The work logged on it is deleted too."
    ) {
        TextInput(name, { name = it }, "Task")
        NumberInput(planned, { planned = it }, "Planned quantity")
        TextInput(unit, { unit = it }, "Unit, such as sqft or nos")
        DateInput(due, "Due") { due = it }
    }
}

@Composable
private fun ProgressForm(task: Task, done: Double, onSave: (TaskProgress) -> Unit, onDismiss: () -> Unit) {
    var quantity by rememberSaveable { mutableStateOf("") }
    var date by rememberSaveable { mutableStateOf(LocalDate.now()) }
    var correcting by rememberSaveable { mutableStateOf(false) }
    val amount = quantity.toDoubleOrNull() ?: 0.0
    FormSheet(
        title = task.name,
        canSave = amount > 0 && (!correcting || amount <= done),
        onSave = { close ->
            onSave(
                TaskProgress(
                    projectId = task.projectId, taskId = task.id,
                    quantity = if (correcting) -amount else amount, date = date
                )
            )
            close()
        },
        onDismiss = onDismiss
    ) {
        Text("${done.asQuantity()} of ${task.plannedQuantity.asQuantity()} ${task.unit} done so far", color = Neev.colors.inkSoft)
        NumberInput(quantity, { quantity = it }, if (correcting) "Quantity to take off" else "Quantity done (${task.unit})")
        DateInput(date, "Date", latest = LocalDate.now()) { date = it }
        QuietButton(if (correcting) "Add work instead" else "Logged too much? Take some off") { correcting = !correcting }
    }
}
