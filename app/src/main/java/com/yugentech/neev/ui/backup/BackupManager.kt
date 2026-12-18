package com.yugentech.neev.ui.backup

import android.content.Context
import android.net.Uri
import android.util.Log
import com.yugentech.neev.data.AppDatabase
import com.yugentech.neev.data.RestoreResult
import com.yugentech.neev.data.discardStagedRestore
import com.yugentech.neev.data.restartApp
import com.yugentech.neev.data.scheduleRestore
import com.yugentech.neev.data.stageRestore
import com.yugentech.neev.data.writeBackup
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

sealed interface BackupState {
    data object Idle : BackupState
    data object BackingUp : BackupState
    data object Checking : BackupState

    /** The checked backup is being put in place, or thrown away. */
    data object Finishing : BackupState

    /** A checked backup, waiting for the user to confirm that it replaces everything. */
    data class Confirm(val backup: RestoreResult.Ready) : BackupState

    /** Something to tell the user, as a full sentence. */
    data class Message(val text: String, val failed: Boolean) : BackupState
}

/**
 * One for the whole app, so a backup carries on when its screen is closed, its result is still there
 * on coming back, and two never run at once.
 */
class BackupManager(
    private val context: Context,
    private val database: AppDatabase,
    private val appScope: CoroutineScope
) {
    private val mutableState = MutableStateFlow<BackupState>(BackupState.Idle)
    val state: StateFlow<BackupState> = mutableState.asStateFlow()

    fun backUp(to: Uri) = start(
        BackupState.BackingUp, onError = "Couldn't save the backup. Check the free space, or choose another place."
    ) {
        writeBackup(context, database, to)
        BackupState.Message("Backed up. Keep the file somewhere other than this phone.", failed = false)
    }

    fun check(from: Uri) = start(BackupState.Checking, onError = "Couldn't read that backup. Your data is unchanged.") {
        when (val result = stageRestore(context, from)) {
            is RestoreResult.Ready -> BackupState.Confirm(result)
            is RestoreResult.Refused -> BackupState.Message(result.reason, failed = true)
        }
    }

    /** Replaces everything on the phone with the checked backup. The app restarts. */
    fun restore() = start(BackupState.Finishing, onError = NOT_RESTORED) {
        if (withContext(Dispatchers.IO) { scheduleRestore(context) }) {
            withContext(Dispatchers.Main) { restartApp(context) }
            // Only reached when the app couldn't restart itself. The restore is ready and happens at the next start.
            BackupState.Message("Close Neev and open it again to finish restoring.", failed = false)
        } else {
            BackupState.Message(NOT_RESTORED, failed = true)
        }
    }

    fun cancelRestore() = start(BackupState.Finishing, onError = "Couldn't clear the backup. Your data is unchanged.") {
        withContext(Dispatchers.IO) { discardStagedRestore(context) }
        BackupState.Idle
    }

    /** Clears a message the user has seen. */
    fun dismiss() {
        val now = mutableState.value
        if (now is BackupState.Message) mutableState.compareAndSet(now, BackupState.Idle)
    }

    /** Runs [work] unless something is already running, and shows the state it ends in, or [onError] if it fails. */
    private fun start(busy: BackupState, onError: String, work: suspend () -> BackupState) {
        val now = mutableState.value
        if (now is BackupState.BackingUp || now is BackupState.Checking || now is BackupState.Finishing) return
        if (!mutableState.compareAndSet(now, busy)) return
        appScope.launch {
            mutableState.value = try {
                work()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Files, the database and the app that holds the file can each fail in their own way.
                Log.w("Backup", "Failed", e)
                BackupState.Message(onError, failed = true)
            }
        }
    }

    private companion object {
        const val NOT_RESTORED = "Couldn't restore. Your data is unchanged."
    }
}
