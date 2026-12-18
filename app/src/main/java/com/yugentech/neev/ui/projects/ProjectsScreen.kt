package com.yugentech.neev.ui.projects

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Apartment
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.yugentech.neev.data.Project
import com.yugentech.neev.data.ProjectStatus
import com.yugentech.neev.data.SiteRepository
import com.yugentech.neev.data.sampleProject
import com.yugentech.neev.logic.asInput
import com.yugentech.neev.logic.asPercent
import com.yugentech.neev.logic.asRupees
import com.yugentech.neev.logic.cashBalance
import com.yugentech.neev.logic.gstStates
import com.yugentech.neev.logic.overallProgress
import com.yugentech.neev.logic.toPaise
import com.yugentech.neev.ui.shared.ActionButton
import com.yugentech.neev.ui.shared.AnimatedRupees
import com.yugentech.neev.ui.shared.AppBar
import com.yugentech.neev.ui.shared.BarButton
import com.yugentech.neev.ui.shared.BuildingSection
import com.yugentech.neev.ui.shared.Choices
import com.yugentech.neev.ui.shared.DateInput
import com.yugentech.neev.ui.shared.DimensionLine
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
import com.yugentech.neev.ui.shared.Risen
import com.yugentech.neev.ui.shared.SectionHeader
import com.yugentech.neev.ui.shared.Tag
import com.yugentech.neev.ui.shared.TagLabel
import com.yugentech.neev.ui.shared.TextInput
import com.yugentech.neev.ui.shared.Tone
import com.yugentech.neev.ui.shared.onSheet
import com.yugentech.neev.ui.shared.pressScale
import com.yugentech.neev.ui.shared.sharedText
import com.yugentech.neev.ui.theme.InSection
import com.yugentech.neev.ui.theme.Neev
import com.yugentech.neev.ui.theme.Section
import com.yugentech.neev.ui.theme.figures
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.koin.androidx.compose.koinViewModel

data class ProjectRow(val project: Project, val cash: Long, val progress: Float)

class ProjectsViewModel(private val repository: SiteRepository) : ViewModel() {

    /** Null until the first load, so the empty message doesn't flash. */
    val rows: StateFlow<List<ProjectRow>?> =
        combine(
            repository.dao.projects(), repository.dao.allMoney(),
            repository.dao.allTasks(), repository.dao.allProgress()
        ) { projects, money, tasks, progress ->
            val moneyOf = money.groupBy { it.projectId }
            val tasksOf = tasks.groupBy { it.projectId }
            val progressOf = progress.groupBy { it.projectId }
            projects.map {
                ProjectRow(
                    project = it,
                    cash = moneyOf[it.id].orEmpty().cashBalance(),
                    progress = overallProgress(tasksOf[it.id].orEmpty(), progressOf[it.id].orEmpty())
                )
            }.sortedBy { it.project.status }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun save(project: Project) {
        viewModelScope.launch { repository.dao.save(project) }
    }

    /** Adds the sample project if it isn't there yet. [onDone] gets its id, ready to open. */
    fun addSample(onDone: (String) -> Unit) {
        viewModelScope.launch {
            val sample = withContext(Dispatchers.Default) { sampleProject(LocalDate.now()) }
            repository.dao.addSample(sample)
            onDone(sample.project.id)
        }
    }
}

@Composable
fun ProjectsScreen(
    onOpenProject: (String) -> Unit,
    onOpenParties: () -> Unit,
    onOpenBackup: () -> Unit,
    viewModel: ProjectsViewModel = koinViewModel()
) {
    val rows by viewModel.rows.collectAsStateWithLifecycle()
    var adding by rememberSaveable { mutableStateOf(false) }

    val openSample = { viewModel.addSample(onDone = onOpenProject) }

    Scaffold(
        topBar = {
            AppBar("") {
                BarButton("Parties", onClick = onOpenParties)
                MoreMenu(openSample, onOpenBackup)
            }
        },
        bottomBar = {
            ActionButton(
                "New project",
                Modifier.navigationBarsPadding().padding(horizontal = 12.dp, vertical = 12.dp)
            ) { adding = true }
        }
    ) { padding ->
        LazyColumn(Modifier.fillMaxSize().padding(padding), contentPadding = PaddingValues(bottom = 16.dp)) {
            val projects = rows ?: return@LazyColumn
            item { PageTitle("Your", "Projects") }
            item {
                Masthead {
                    if (projects.isEmpty()) {
                        BuildingSection(
                            0f,
                            Modifier.fillMaxWidth().height(200.dp).padding(horizontal = PageMargin),
                            ink = Neev.section.onFill, planned = Neev.section.onFill.copy(alpha = 0.6f)
                        )
                    } else {
                        HeaderFigure("Cash in hand, all projects", Modifier.padding(horizontal = PageMargin)) {
                            AnimatedRupees(projects.sumOf { it.cash }, color = Neev.section.onFill)
                        }
                        val active = projects.filter { it.project.status == ProjectStatus.ACTIVE }
                        HeaderFacts(
                            "Active" to "${active.size} of ${projects.size}",
                            "Average progress" to
                                if (active.isEmpty()) "–" else "${active.map { it.progress }.average().toFloat().asPercent()}%",
                            modifier = Modifier.padding(top = 14.dp)
                        )
                    }
                }
            }
            if (projects.isEmpty()) {
                item {
                    Column(Modifier.padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        EmptyNote("Add your first site to start marking attendance, stock and payments.")
                        InSection(Section.PARTIES) {
                            LedgerRow(
                                "Try a sample project", "", Modifier.onSheet(),
                                detail = "A half-built house, filled in so you can look around. Delete it whenever you like.",
                                leading = { MarkIcon(Icons.Rounded.Apartment) }, onClick = openSample
                            )
                        }
                    }
                }
            } else {
                item { SectionHeader("Sites") }
            }
            items(projects, key = { it.project.id }) { row ->
                ProjectSheet(row, Modifier.animateItem()) { onOpenProject(row.project.id) }
            }
        }
    }
    if (adding) ProjectForm(null, onSave = viewModel::save, onDismiss = { adding = false })
}

@Composable
private fun MoreMenu(onSample: () -> Unit, onBackup: () -> Unit) {
    var open by rememberSaveable { mutableStateOf(false) }
    Box {
        IconButton(onClick = { open = true }) { Icon(Icons.Rounded.MoreVert, "More") }
        DropdownMenu(open, onDismissRequest = { open = false }, shape = MaterialTheme.shapes.medium) {
            DropdownMenuItem(
                text = { Text("Open the sample project", style = MaterialTheme.typography.bodyLarge) },
                onClick = { open = false; onSample() }
            )
            DropdownMenuItem(
                text = { Text("Back up or restore", style = MaterialTheme.typography.bodyLarge) },
                onClick = { open = false; onBackup() }
            )
        }
    }
}

private val ProjectStatus.tag: Tag
    get() = Tag(
        label,
        when (this) {
            ProjectStatus.ACTIVE -> Tone.GOOD
            ProjectStatus.ON_HOLD -> Tone.WAITING
            ProjectStatus.DONE -> Tone.QUIET
        }
    )

@Composable
private fun ProjectSheet(row: ProjectRow, modifier: Modifier, onClick: () -> Unit) {
    val project = row.project
    val soft = Neev.colors.inkSoft
    val percent = "${row.progress.asPercent()}%"
    val where = listOf(project.client, project.address).filter { it.isNotBlank() }.joinToString(" · ")
    val source = remember { MutableInteractionSource() }
    val section = Neev.section
    Row(
        modifier
            .padding(bottom = 8.dp)
            .pressScale(source)
            .onSheet()
            .clickable(source, ripple(), role = Role.Button, onClick = onClick)
            .height(IntrinsicSize.Min)
    ) {
        Box(Modifier.fillMaxHeight().background(section.fill).padding(14.dp), contentAlignment = Alignment.BottomCenter) {
            BuildingSection(
                row.progress, Modifier.size(width = 64.dp, height = 96.dp), floors = 3,
                ink = section.onFill, planned = section.onFill.copy(alpha = 0.5f), rising = Risen
            )
        }
        Column(Modifier.weight(1f).padding(14.dp)) {
            Text(
                project.name,
                Modifier.sharedText("project/${project.id}"),
                style = MaterialTheme.typography.titleLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (where.isNotEmpty()) {
                Text(
                    where, style = MaterialTheme.typography.bodyMedium, color = soft,
                    maxLines = 1, overflow = TextOverflow.Ellipsis
                )
            }
            TagLabel(project.status.tag, Modifier.padding(top = 4.dp))
            DimensionLine(row.progress, "$percent complete", Modifier.padding(top = 8.dp, bottom = 2.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("$percent built", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, color = soft)
                Text(
                    "${row.cash.asRupees()} in hand",
                    style = MaterialTheme.typography.bodyMedium.figures,
                    color = if (row.cash < 0) Neev.colors.oxide else Neev.colors.settled
                )
            }
        }
    }
}

@Composable
fun ProjectForm(
    project: Project?,
    onSave: (Project) -> Unit,
    onDismiss: () -> Unit,
    onDelete: (() -> Unit)? = null
) {
    var name by rememberSaveable { mutableStateOf(project?.name.orEmpty()) }
    var client by rememberSaveable { mutableStateOf(project?.client.orEmpty()) }
    var address by rememberSaveable { mutableStateOf(project?.address.orEmpty()) }
    var siteState by rememberSaveable { mutableStateOf(project?.siteState) }
    var value by rememberSaveable { mutableStateOf(project?.contractValue?.asInput().orEmpty()) }
    var startDate by rememberSaveable { mutableStateOf(project?.startDate ?: LocalDate.now()) }
    var status by rememberSaveable { mutableStateOf(project?.status ?: ProjectStatus.ACTIVE) }

    FormSheet(
        title = if (project == null) "New project" else "Edit project",
        canSave = name.isNotBlank(),
        onSave = { close ->
            onSave(
                (project ?: Project(name = "")).copy(
                    name = name.trim(), client = client.trim(), address = address.trim(), siteState = siteState,
                    contractValue = value.toPaise() ?: 0, startDate = startDate, status = status
                )
            )
            close()
        },
        onDismiss = onDismiss,
        onDelete = onDelete,
        deleteLabel = "Delete project",
        deleteWarning = "Its attendance, money, material and task records are deleted too. This can't be undone."
    ) {
        TextInput(name, { name = it }, "Project name")
        TextInput(client, { client = it }, "Client name")
        TextInput(address, { address = it }, "Site address")
        Picker("State the site is in", gstStates, gstStates.firstOrNull { it.code == siteState }, { it.name }) {
            siteState = it.code
        }
        NumberInput(value, { value = it }, "Contract value (₹)")
        DateInput(startDate, "Started") { startDate = it }
        Choices(ProjectStatus.entries, status, { it.label }) { status = it }
    }
}
