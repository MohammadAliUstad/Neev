package com.yugentech.neev.ui.backup

import android.content.ActivityNotFoundException
import android.widget.Toast
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.yugentech.neev.data.RestoreResult
import com.yugentech.neev.logic.asText
import com.yugentech.neev.ui.project.TabList
import com.yugentech.neev.ui.shared.ActionButton
import com.yugentech.neev.ui.shared.AppBar
import com.yugentech.neev.ui.shared.BlockMargin
import com.yugentech.neev.ui.shared.EmptyNote
import com.yugentech.neev.ui.shared.MarkIcon
import com.yugentech.neev.ui.shared.Masthead
import com.yugentech.neev.ui.shared.PageMargin
import com.yugentech.neev.ui.shared.PageTitle
import com.yugentech.neev.ui.shared.QuietButton
import com.yugentech.neev.ui.shared.SectionHeader
import com.yugentech.neev.ui.shared.SheetMargin
import com.yugentech.neev.ui.shared.onSheet
import com.yugentech.neev.ui.theme.Neev
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import org.koin.compose.koinInject

private const val ZIP = "application/zip"

/** Some file managers list a zip as plain binary data. */
private val backupTypes = arrayOf(ZIP, "application/octet-stream")

/** Saves everything in the app to one file, and brings it back from one. */
@Composable
fun BackupScreen(onBack: () -> Unit, backups: BackupManager = koinInject()) {
    val context = LocalContext.current
    val state by backups.state.collectAsStateWithLifecycle()
    val activity = LocalActivity.current
    // A result stays through a rotation, and is cleared when the screen is closed.
    DisposableEffect(Unit) {
        onDispose { if (activity?.isChangingConfigurations != true) backups.dismiss() }
    }
    val busy = when (state) {
        BackupState.BackingUp, BackupState.Checking, BackupState.Finishing -> true
        BackupState.Idle, is BackupState.Confirm, is BackupState.Message -> false
    }

    val saving = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(ZIP)) { file ->
        if (file != null) backups.backUp(file)
    }
    val choosing = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { file ->
        if (file != null) backups.check(file)
    }
    fun openPicker(launch: () -> Unit) {
        try {
            launch()
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(context, "No app found to choose a file with", Toast.LENGTH_SHORT).show()
        }
    }

    Scaffold(topBar = { AppBar("", onBack) }) { padding ->
        TabList(Modifier.fillMaxSize().padding(padding)) {
            item { PageTitle("Your", "Backup") }
            item {
                Masthead {
                    Column(
                        Modifier.padding(horizontal = PageMargin),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text("Everything is kept only on this phone", style = MaterialTheme.typography.headlineSmall)
                        Text(
                            "If the phone is lost or Neev is removed, a backup is the only way to get your projects back.",
                            color = Neev.section.onFillSoft
                        )
                    }
                }
            }
            item { Progress(state) }
            item { SectionHeader("Back up") }
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    EmptyNote(
                        "Saves every project, bill and photo in one file. Keep it on a computer or in your cloud storage. " +
                            "Anyone who has the file can read it."
                    )
                    ActionButton("Back up now", Modifier.padding(horizontal = BlockMargin), enabled = !busy) {
                        openPicker { saving.launch("neev-backup-${LocalDate.now()}.zip") }
                    }
                }
            }
            item { SectionHeader("Restore") }
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    EmptyNote("Brings back everything from a backup file, in place of what is on this phone now.")
                    QuietButton(
                        "Choose a backup file", Modifier.fillMaxWidth().padding(horizontal = BlockMargin), enabled = !busy
                    ) { openPicker { choosing.launch(backupTypes) } }
                }
            }
        }
    }

    (state as? BackupState.Confirm)?.let { found ->
        ConfirmRestore(found.backup, onConfirm = backups::restore, onDismiss = backups::cancelRestore)
    }
}

/** What is happening now, or how it ended. Read out by TalkBack when it changes. */
@Composable
private fun Progress(state: BackupState) {
    val text = when (state) {
        BackupState.BackingUp -> "Backing up. With many photos this can take a few minutes, so keep Neev open."
        BackupState.Checking -> "Checking the file. Nothing on this phone has changed."
        BackupState.Finishing -> "Finishing. Keep Neev open."
        is BackupState.Message -> state.text
        BackupState.Idle, is BackupState.Confirm -> return
    }
    Row(
        Modifier
            .padding(top = 8.dp)
            .onSheet()
            .fillMaxWidth()
            .padding(SheetMargin)
            .semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        when {
            state !is BackupState.Message -> CircularProgressIndicator(Modifier.size(42.dp), color = Neev.section.accent)
            state.failed -> MarkIcon(Icons.Rounded.ErrorOutline, Neev.colors.oxide)
            else -> MarkIcon(Icons.Rounded.CheckCircle, Neev.colors.settled)
        }
        Text(text, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
    }
}

/**
 * Not [ConfirmDelete], which dismisses before it confirms: here that would throw away the checked
 * backup just before it is needed.
 */
@Composable
private fun ConfirmRestore(backup: RestoreResult.Ready, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    val made = if (backup.madeAt > 0) {
        val day = Instant.ofEpochMilli(backup.madeAt).atZone(ZoneId.systemDefault()).toLocalDate()
        "was made on ${day.asText()} and "
    } else {
        ""
    }
    val projects = if (backup.projects == 1) "1 project" else "${backup.projects} projects"
    val photos = if (backup.photos == 1) "1 photo" else "${backup.photos} photos"
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Replace everything?") },
        text = {
            Text(
                "This backup ${made}has $projects and $photos. Everything in Neev on this phone now " +
                    "will be replaced by it, and can't be brought back unless you have backed it up."
            )
        },
        confirmButton = { QuietButton("Replace and restart", color = Neev.colors.oxide, onClick = onConfirm) },
        dismissButton = { QuietButton("Keep what's here", onClick = onDismiss) },
        shape = MaterialTheme.shapes.large
    )
}
