package com.yugentech.neev.ui.project

import android.database.SQLException
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.yugentech.neev.data.Attendance
import com.yugentech.neev.data.DayNote
import com.yugentech.neev.data.Material
import com.yugentech.neev.data.MaterialMove
import com.yugentech.neev.data.MaterialRequest
import com.yugentech.neev.data.MoneyEntry
import com.yugentech.neev.data.Party
import com.yugentech.neev.data.PhotoStore
import com.yugentech.neev.data.Project
import com.yugentech.neev.data.SiteDao
import com.yugentech.neev.data.SitePhoto
import com.yugentech.neev.data.SiteRepository
import com.yugentech.neev.data.Task
import com.yugentech.neev.data.TaskProgress
import com.yugentech.neev.data.Worker
import com.yugentech.neev.logic.ProjectData
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File
import java.io.IOException
import java.time.LocalDate

class ProjectViewModel(
    private val projectId: String,
    private val repository: SiteRepository,
    private val photoStore: PhotoStore,
    private val appScope: CoroutineScope
) : ViewModel() {

    val data: StateFlow<ProjectData?> = repository.projectData(projectId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val messageChannel = Channel<String>(Channel.BUFFERED)

    /** One-off messages, for when something couldn't be saved. */
    val messages: Flow<String> = messageChannel.receiveAsFlow()

    fun save(project: Project): Unit = write { it.save(project) }

    /** [onDone] runs once the project is gone, so leaving the screen can't cancel the delete. */
    fun delete(project: Project, onDone: () -> Unit): Unit = write {
        val files = it.photoFiles(project.id)
        it.delete(project)
        photoStore.delete(files)
        onDone()
    }

    fun save(party: Party): Unit = write { it.save(party) }

    fun save(entry: MoneyEntry): Unit = write { it.save(entry) }
    fun delete(entry: MoneyEntry): Unit = write { it.delete(entry) }

    fun save(worker: Worker): Unit = write { it.save(worker) }
    fun save(attendance: Attendance): Unit = write { it.save(attendance) }
    fun clear(attendance: Attendance): Unit = write { it.delete(attendance) }

    /** Adds [hours] of overtime to a saved mark, or takes them off when negative. */
    fun addOvertime(mark: Attendance, hours: Int): Unit = write { it.addOvertime(mark.workerId, mark.date, hours) }

    /** [onDone] gets false when the material has movements or requests, and so was kept. */
    fun delete(material: Material, onDone: (Boolean) -> Unit): Unit = write { onDone(it.deleteMaterialIfUnused(material)) }

    /** [onDone] gets false when nothing was saved, usually because there isn't enough stock. */
    fun save(move: MaterialMove, onDone: (Boolean) -> Unit): Unit =
        write(onError = { onDone(false) }) { onDone(it.saveMoveIfInStock(move)) }

    fun save(material: Material): Unit = write { it.save(material) }

    fun delete(move: MaterialMove): Unit = write {
        if (!it.deleteMoveIfUnused(move)) messageChannel.send("Not deleted: some of this material has been used")
    }

    fun save(request: MaterialRequest): Unit = write { it.save(request) }
    fun receive(request: MaterialRequest): Unit = write { it.receive(request, LocalDate.now()) }

    fun save(task: Task): Unit = write { it.save(task) }
    fun delete(task: Task): Unit = write { it.delete(task) }
    fun save(progress: TaskProgress): Unit = write { it.save(progress) }

    fun save(note: DayNote): Unit = write { it.save(note) }

    fun photoFile(photo: SitePhoto): File = photoStore.file(photo)

    /** Copies the pictures into the app and adds them to [date], even if the screen is closed meanwhile. */
    fun addPhotos(sources: List<Uri>, date: LocalDate) {
        appScope.launch {
            val failed = sources.count { !addPhoto(it, date) }
            if (failed > 0) {
                messageChannel.send("$failed of ${sources.size} photos couldn't be added. Check that the phone has free space.")
            }
        }
    }

    private suspend fun addPhoto(source: Uri, date: LocalDate): Boolean {
        val fileName = try {
            photoStore.add(source)
        } catch (_: IOException) {
            return false
        }
        return try {
            repository.dao.save(SitePhoto(projectId = projectId, date = date, fileName = fileName))
            true
        } catch (_: SQLException) {
            photoStore.delete(listOf(fileName))
            false
        }
    }

    /** Saves a changed caption. */
    fun save(photo: SitePhoto): Unit = write { it.save(photo) }

    fun delete(photo: SitePhoto): Unit = write {
        it.delete(photo)
        photoStore.delete(listOf(photo.fileName))
    }

    private fun write(onError: () -> Unit = {}, action: suspend (SiteDao) -> Unit) {
        viewModelScope.launch {
            try {
                action(repository.dao)
            } catch (_: SQLException) {
                // Such as a payment for a party that was deleted while the form was open.
                onError()
                messageChannel.send("Couldn't save that. Please try again.")
            }
        }
    }
}
