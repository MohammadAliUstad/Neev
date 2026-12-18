package com.yugentech.neev.ui.project

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Assignment
import androidx.compose.material.icons.rounded.Apartment
import androidx.compose.material.icons.rounded.Checklist
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Engineering
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.yugentech.neev.data.Presence
import com.yugentech.neev.logic.ProjectData
import com.yugentech.neev.logic.asPercent
import com.yugentech.neev.logic.asRupees
import com.yugentech.neev.ui.projects.ProjectForm
import com.yugentech.neev.ui.shared.AnimatedRupees
import com.yugentech.neev.ui.shared.AppBar
import com.yugentech.neev.ui.shared.BarButton
import com.yugentech.neev.ui.shared.BlockMargin
import com.yugentech.neev.ui.shared.BottomTabs
import com.yugentech.neev.ui.shared.BuildingSection
import com.yugentech.neev.ui.shared.Cost
import com.yugentech.neev.ui.shared.CostBreakdown
import com.yugentech.neev.ui.shared.DimensionLine
import com.yugentech.neev.ui.shared.HeaderFigure
import com.yugentech.neev.ui.shared.LedgerRow
import com.yugentech.neev.ui.shared.MarkIcon
import com.yugentech.neev.ui.shared.Masthead
import com.yugentech.neev.ui.shared.PageMargin
import com.yugentech.neev.ui.shared.PageTitle
import com.yugentech.neev.ui.shared.Risen
import com.yugentech.neev.ui.shared.SectionHeader
import com.yugentech.neev.ui.shared.Sliding
import com.yugentech.neev.ui.shared.Tile
import com.yugentech.neev.ui.shared.onSheet
import com.yugentech.neev.ui.shared.sharedTitle
import com.yugentech.neev.ui.theme.InSection
import com.yugentech.neev.ui.theme.Neev
import com.yugentech.neev.ui.theme.Section
import java.time.LocalDate
import org.koin.androidx.compose.koinViewModel
import org.koin.core.parameter.parametersOf

private enum class ProjectTab(val label: String, val icon: ImageVector, val section: Section) {
    OVERVIEW("Overview", Icons.Rounded.Apartment, Section.OVERVIEW),
    LABOUR("Labour", Icons.Rounded.Engineering, Section.LABOUR),
    MONEY("Money", Icons.Rounded.Payments, Section.MONEY),
    MATERIAL("Material", Icons.Rounded.Inventory2, Section.MATERIAL),
    TASKS("Tasks", Icons.Rounded.Checklist, Section.TASKS)
}

@Composable
fun ProjectScreen(
    projectId: String,
    onBack: () -> Unit,
    onOpenReport: () -> Unit,
    onOpenPhotos: () -> Unit,
    onOpenBills: () -> Unit,
    onOpenBill: (String) -> Unit,
    viewModel: ProjectViewModel = koinViewModel { parametersOf(projectId) }
) {
    val loaded by viewModel.data.collectAsStateWithLifecycle()
    var tab by rememberSaveable { mutableStateOf(ProjectTab.OVERVIEW) }
    var editing by rememberSaveable { mutableStateOf(false) }
    val snackbar = remember { SnackbarHostState() }
    // Keeps each tab's date, filter and scroll position while another tab is open.
    val tabStates = rememberSaveableStateHolder()
    LaunchedEffect(viewModel) { viewModel.messages.collect { snackbar.showSnackbar(it) } }

    InSection(tab.section) {
        Scaffold(
            topBar = {
                AppBar(loaded?.project?.name.orEmpty(), onBack, sharedTitle(loaded?.project?.name, "project/$projectId")) {
                    BarButton("Edit", enabled = loaded != null) { editing = true }
                }
            },
            bottomBar = { BottomTabs(ProjectTab.entries, tab, { it.label }, { it.icon }, { it.section }) { tab = it } },
            snackbarHost = { SnackbarHost(snackbar) }
        ) { padding ->
            loaded?.let { data ->
                Sliding(tab, Modifier.fillMaxSize().padding(padding)) { shown ->
                    tabStates.SaveableStateProvider(shown) { InSection(shown.section) {
                        val modifier = Modifier.fillMaxSize()
                        when (shown) {
                            ProjectTab.OVERVIEW -> OverviewTab(data, onOpenReport, onOpenPhotos, onOpenBills, { tab = it }, modifier)
                            ProjectTab.LABOUR -> LabourTab(data, viewModel, modifier)
                            ProjectTab.MONEY -> MoneyTab(data, viewModel, onOpenBill, modifier)
                            ProjectTab.MATERIAL -> MaterialTab(data, viewModel, modifier)
                            ProjectTab.TASKS -> TasksTab(data, viewModel, modifier)
                        }
                    } }
                }
            }
        }

        val project = loaded?.project
        if (editing && project != null) {
            ProjectForm(
                project = project,
                onSave = viewModel::save,
                onDismiss = { editing = false },
                onDelete = { viewModel.delete(project, onDone = onBack) }
            )
        }
    }
}

/** The scrolling list every tab is built on. */
@Composable
fun TabList(modifier: Modifier, content: LazyListScope.() -> Unit) {
    LazyColumn(modifier = modifier, contentPadding = PaddingValues(bottom = 32.dp), content = content)
}

@Composable
private fun OverviewTab(
    data: ProjectData,
    onOpenReport: () -> Unit,
    onOpenPhotos: () -> Unit,
    onOpenBills: () -> Unit,
    onOpenTab: (ProjectTab) -> Unit,
    modifier: Modifier
) {
    val colors = Neev.colors
    val today = LocalDate.now()
    val percent = "${data.overallProgress.asPercent()}% of planned work complete"
    val crew = data.workers.count { it.active }
    val present = data.attendance.count { it.date == today && it.presence != Presence.ABSENT }
    val due = data.workers.sumOf { data.wagesDue(it).coerceAtLeast(0) }
    val late = data.tasks.count { data.fraction(it) < 1f && it.dueDate < today }
    val toOrder = data.requests.count { it.isOpen }

    TabList(modifier) {
        item { PageTitle("Site", "Overview") }
        item {
            Masthead {
                HeaderFigure("Cash in hand", Modifier.padding(horizontal = PageMargin)) {
                    AnimatedRupees(data.cashInHand, color = Neev.section.onFill)
                }
                BuildingSection(
                    data.overallProgress,
                    Modifier.fillMaxWidth().height(150.dp).padding(horizontal = PageMargin).padding(top = 12.dp),
                    ink = Neev.section.onFill, planned = Neev.section.onFill.copy(alpha = 0.5f), rising = Risen
                )
                Column(Modifier.padding(horizontal = PageMargin).padding(top = 10.dp)) {
                    DimensionLine(
                        data.overallProgress, percent,
                        mark = Neev.section.onFill, rule = Neev.section.onFill.copy(alpha = 0.5f)
                    )
                    Text(
                        if (data.tasks.isEmpty()) "Add tasks to see the building go up" else percent,
                        style = MaterialTheme.typography.bodyMedium,
                        color = Neev.section.onFillSoft
                    )
                }
            }
        }
        item { SectionHeader("Today") }
        item {
            TileRow(
                {
                    val wages = if (due > 0) ", ${due.asRupees()} wages due" else ""
                    Tile(Section.LABOUR, ProjectTab.LABOUR.icon, "$present of $crew", "on site$wages", it, large = true) {
                        onOpenTab(ProjectTab.LABOUR)
                    }
                },
                {
                    val toCollect = (data.invoiced - data.received).coerceAtLeast(0)
                    Tile(Section.MONEY, ProjectTab.MONEY.icon, toCollect.asRupees(), "to collect", it, large = true) {
                        onOpenTab(ProjectTab.MONEY)
                    }
                }
            )
            TileRow(
                {
                    val label = if (late == 1) "task late" else "tasks late"
                    Tile(Section.TASKS, ProjectTab.TASKS.icon, "$late", label, it) { onOpenTab(ProjectTab.TASKS) }
                },
                {
                    Tile(Section.MATERIAL, ProjectTab.MATERIAL.icon, "$toOrder", "to order", it) {
                        onOpenTab(ProjectTab.MATERIAL)
                    }
                },
                {
                    val photos = data.photos.size
                    val label = if (photos == 1) "photo" else "photos"
                    Tile(Section.REPORTS, Icons.Rounded.PhotoLibrary, "$photos", label, it, onClick = onOpenPhotos)
                }
            )
        }

        item { SectionHeader("Paperwork") }
        item {
            InSection(Section.REPORTS) {
                LedgerRow(
                    "Daily report", "", Modifier.onSheet(0, 2), detail = "Write today's note and share it",
                    leading = { MarkIcon(Icons.AutoMirrored.Rounded.Assignment) }, onClick = onOpenReport
                )
            }
        }
        item {
            InSection(Section.MONEY) {
                LedgerRow(
                    "Quotations and invoices", "", Modifier.onSheet(1, 2), detail = "Make a bill and share it as a PDF",
                    leading = { MarkIcon(Icons.Rounded.Description) }, onClick = onOpenBills
                )
            }
        }

        item { SectionHeader("Costs") }
        item {
            CostBreakdown(
                listOf(
                    Cost("Labour, including unpaid wages", data.labourCost, colors.costs.labour),
                    Cost("Material", data.materialCost, colors.costs.material),
                    Cost("Subcontractors", data.subcontractCost, colors.costs.subcontract),
                    Cost("Other site expenses", data.otherCost, colors.costs.other)
                ),
                Modifier.onSheet()
            )
        }

        item { SectionHeader("Profit and loss") }
        item {
            LedgerRow(
                "Invoiced, before GST", data.invoicedBeforeGst.asRupees(), Modifier.onSheet(0, 4),
                detail = if (data.project.contractValue > 0) "Contract value ${data.project.contractValue.asRupees()}" else ""
            )
        }
        item { LedgerRow("Costs", "−" + data.totalCost.asRupees(), Modifier.onSheet(1, 4)) }
        item {
            LedgerRow(
                title = if (data.profit >= 0) "Profit so far" else "Loss so far",
                figure = data.profit.asRupees(),
                modifier = Modifier.onSheet(2, 4),
                figureColor = if (data.profit >= 0) colors.settled else colors.oxide
            )
        }
        item { LedgerRow("Received from client", data.received.asRupees(), Modifier.onSheet(3, 4)) }
    }
}

/** Tiles side by side, or under each other at large text sizes. */
@Composable
private fun TileRow(vararg tiles: @Composable (Modifier) -> Unit) {
    val space = Arrangement.spacedBy(8.dp)
    val modifier = Modifier.fillMaxWidth().padding(start = BlockMargin, end = BlockMargin, bottom = 8.dp)
    if (LocalDensity.current.fontScale > 1.3f) {
        Column(modifier, verticalArrangement = space) { tiles.forEach { it(Modifier.fillMaxWidth()) } }
    } else {
        Row(modifier.height(IntrinsicSize.Min), horizontalArrangement = space) {
            tiles.forEach { it(Modifier.weight(1f).fillMaxHeight()) }
        }
    }
}
