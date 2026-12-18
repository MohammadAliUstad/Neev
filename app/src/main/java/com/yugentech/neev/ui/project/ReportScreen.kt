package com.yugentech.neev.ui.project

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.yugentech.neev.data.DayNote
import com.yugentech.neev.logic.ProjectData
import com.yugentech.neev.logic.dailyReport
import com.yugentech.neev.ui.shared.ActionButton
import com.yugentech.neev.ui.shared.AppBar
import com.yugentech.neev.ui.shared.DayStepper
import com.yugentech.neev.ui.shared.Masthead
import com.yugentech.neev.ui.shared.PageTitle
import com.yugentech.neev.ui.shared.QuietButton
import com.yugentech.neev.ui.shared.SheetMargin
import com.yugentech.neev.ui.shared.TextInput
import com.yugentech.neev.ui.shared.onSheet
import com.yugentech.neev.ui.shared.sharePdf
import com.yugentech.neev.ui.shared.shareText
import java.time.LocalDate
import kotlinx.coroutines.launch
import org.koin.androidx.compose.koinViewModel
import org.koin.core.parameter.parametersOf

@Composable
fun ReportScreen(
    projectId: String,
    onBack: () -> Unit,
    onOpenPhoto: (String) -> Unit,
    viewModel: ProjectViewModel = koinViewModel { parametersOf(projectId) }
) {
    val loaded by viewModel.data.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(viewModel) { viewModel.messages.collect { snackbar.showSnackbar(it) } }
    Scaffold(
        topBar = { AppBar(loaded?.project?.name.orEmpty(), onBack) },
        snackbarHost = { SnackbarHost(snackbar) }
    ) { padding ->
        loaded?.let { Report(it, viewModel, onOpenPhoto, Modifier.padding(padding)) }
    }
}

@Composable
private fun Report(data: ProjectData, viewModel: ProjectViewModel, onOpenPhoto: (String) -> Unit, modifier: Modifier) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var date by rememberSaveable { mutableStateOf(LocalDate.now()) }
    // Restarts for each date, so one day's note never carries over to another.
    var note by rememberSaveable(date) {
        mutableStateOf(data.notes.firstOrNull { it.date == date }?.text.orEmpty())
    }
    // Built from what is typed now, so the report never waits for the save.
    val report = data.copy(notes = listOf(DayNote(data.project.id, date, note))).dailyReport(date)

    Column(modifier.fillMaxSize().imePadding().verticalScroll(rememberScrollState())) {
        PageTitle("Daily", "Report")
        Masthead { DayStepper(date, latest = LocalDate.now()) { date = it } }
        DayPhotos(data, date, viewModel) { onOpenPhoto(it.id) }
        Column(
            Modifier.padding(vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Column(Modifier.onSheet().padding(SheetMargin)) {
                TextInput(
                    value = note,
                    onChange = { note = it; viewModel.save(DayNote(data.project.id, date, it)) },
                    label = "Notes: weather, visitors, delays",
                    singleLine = false
                )
            }
            Text(
                report,
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.onSheet().fillMaxWidth().padding(SheetMargin)
            )
            Column(Modifier.padding(horizontal = 12.dp)) {
                ActionButton("Share as PDF") { scope.launch { context.sharePdf(report, "${data.project.name} $date") } }
                QuietButton("Share as text", Modifier.fillMaxWidth()) { context.shareText(report) }
            }
        }
    }
}
