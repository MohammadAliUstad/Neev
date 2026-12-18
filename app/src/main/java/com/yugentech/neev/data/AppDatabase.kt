package com.yugentech.neev.data

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Delete
import androidx.room.Query
import androidx.room.RoomDatabase
import androidx.room.Transaction
import androidx.room.TypeConverter
import androidx.room.TypeConverters
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow
import java.time.LocalDate

class Converters {
    @TypeConverter
    fun toEpochDay(date: LocalDate): Long = date.toEpochDay()

    @TypeConverter
    fun fromEpochDay(day: Long): LocalDate = LocalDate.ofEpochDay(day)
}

@Dao
interface SiteDao {
    @Query("SELECT * FROM projects ORDER BY createdAt DESC")
    fun projects(): Flow<List<Project>>

    @Query("SELECT * FROM projects WHERE id = :id")
    fun project(id: String): Flow<Project?>

    @Query("SELECT * FROM parties ORDER BY name COLLATE NOCASE")
    fun parties(): Flow<List<Party>>

    @Query("SELECT * FROM money ORDER BY date DESC, createdAt DESC")
    fun allMoney(): Flow<List<MoneyEntry>>

    @Query("SELECT * FROM money WHERE projectId = :projectId ORDER BY date DESC, createdAt DESC")
    fun money(projectId: String): Flow<List<MoneyEntry>>

    @Query("SELECT * FROM workers WHERE projectId = :projectId ORDER BY name COLLATE NOCASE")
    fun workers(projectId: String): Flow<List<Worker>>

    @Query("SELECT * FROM attendance WHERE projectId = :projectId")
    fun attendance(projectId: String): Flow<List<Attendance>>

    @Query("SELECT * FROM materials WHERE projectId = :projectId ORDER BY name COLLATE NOCASE")
    fun materials(projectId: String): Flow<List<Material>>

    @Query("SELECT * FROM material_moves WHERE projectId = :projectId ORDER BY date DESC, createdAt DESC")
    fun moves(projectId: String): Flow<List<MaterialMove>>

    @Query("SELECT * FROM material_requests WHERE projectId = :projectId ORDER BY createdAt DESC")
    fun requests(projectId: String): Flow<List<MaterialRequest>>

    @Query("SELECT * FROM tasks WHERE projectId = :projectId ORDER BY dueDate, createdAt")
    fun tasks(projectId: String): Flow<List<Task>>

    @Query("SELECT * FROM task_progress WHERE projectId = :projectId")
    fun progress(projectId: String): Flow<List<TaskProgress>>

    @Query("SELECT * FROM tasks")
    fun allTasks(): Flow<List<Task>>

    @Query("SELECT * FROM task_progress")
    fun allProgress(): Flow<List<TaskProgress>>

    @Query("SELECT * FROM day_notes WHERE projectId = :projectId")
    fun notes(projectId: String): Flow<List<DayNote>>

    @Query("SELECT * FROM photos WHERE projectId = :projectId ORDER BY date DESC, createdAt DESC")
    fun photos(projectId: String): Flow<List<SitePhoto>>

    @Query("SELECT fileName FROM photos WHERE projectId = :projectId")
    suspend fun photoFiles(projectId: String): List<String>

    @Upsert suspend fun save(photo: SitePhoto)
    @Delete suspend fun delete(photo: SitePhoto)

    @Upsert suspend fun save(project: Project)
    @Upsert suspend fun save(party: Party)
    @Upsert suspend fun save(entry: MoneyEntry)
    @Upsert suspend fun save(worker: Worker)
    @Upsert suspend fun save(attendance: Attendance)
    @Upsert suspend fun save(material: Material)
    @Upsert suspend fun save(move: MaterialMove)
    @Upsert suspend fun save(request: MaterialRequest)
    @Upsert suspend fun save(task: Task)
    @Upsert suspend fun save(progress: TaskProgress)
    @Upsert suspend fun save(note: DayNote)

    @Query("SELECT COUNT(*) FROM projects WHERE id = :id")
    suspend fun projectCount(id: String): Int

    /** Adds the sample project, unless it is already there, so that nobody's changes to it are lost. */
    @Transaction
    suspend fun addSample(sample: SampleProject) {
        if (projectCount(sample.project.id) > 0) return
        save(sample.project)
        sample.parties.forEach { save(it) }
        sample.workers.forEach { save(it) }
        sample.materials.forEach { save(it) }
        sample.tasks.forEach { save(it) }
        sample.attendance.forEach { save(it) }
        sample.money.forEach { save(it) }
        sample.moves.forEach { save(it) }
        sample.requests.forEach { save(it) }
        sample.progress.forEach { save(it) }
        sample.notes.forEach { save(it) }
    }

    @Delete suspend fun delete(project: Project)
    @Delete suspend fun deleteParty(party: Party)
    @Delete suspend fun delete(entry: MoneyEntry)
    @Delete suspend fun delete(attendance: Attendance)
    @Delete suspend fun delete(move: MaterialMove)
    @Delete suspend fun delete(task: Task)

    /** Changes overtime in one step, so quick taps all count. Stays between 0 and 12 hours. */
    @Query(
        "UPDATE attendance SET overtimeHours = MAX(0, MIN(12, overtimeHours + :hours)) " +
            "WHERE workerId = :workerId AND date = :date AND presence != 'ABSENT'"
    )
    suspend fun addOvertime(workerId: String, date: LocalDate, hours: Int)

    @Delete suspend fun deleteMaterial(material: Material)

    @Query(
        "SELECT (SELECT COUNT(*) FROM material_moves WHERE materialId = :materialId) + " +
            "(SELECT COUNT(*) FROM material_requests WHERE materialId = :materialId)"
    )
    suspend fun materialUseCount(materialId: String): Int

    /** Deletes the material unless something was recorded for it. Returns whether it was deleted. */
    @Transaction
    suspend fun deleteMaterialIfUnused(material: Material): Boolean {
        if (materialUseCount(material.id) > 0) return false
        deleteMaterial(material)
        return true
    }

    @Query(
        "SELECT (SELECT COUNT(*) FROM money WHERE partyId = :partyId) + " +
            "(SELECT COUNT(*) FROM bills WHERE partyId = :partyId)"
    )
    suspend fun partyUseCount(partyId: String): Int

    /** Deletes the party unless an entry or bill still names it. Returns whether it was deleted. */
    @Transaction
    suspend fun deletePartyIfUnused(party: Party): Boolean {
        if (partyUseCount(party.id) > 0) return false
        deleteParty(party)
        return true
    }

    @Query(
        "SELECT COALESCE(SUM(CASE WHEN type = 'RECEIVED' THEN quantity ELSE -quantity END), 0) " +
            "FROM material_moves WHERE materialId = :materialId AND id != :moveId"
    )
    suspend fun stockWithout(moveId: String, materialId: String): Double

    /** Saves a new or edited move unless stock would fall below zero. Returns whether it was saved. */
    @Transaction
    suspend fun saveMoveIfInStock(move: MaterialMove): Boolean {
        val change = if (move.type == MoveType.RECEIVED) move.quantity else -move.quantity
        if (stockWithout(move.id, move.materialId) + change < -QUANTITY_TOLERANCE) return false
        save(move)
        return true
    }

    /** Deletes the move unless material from it has already been used. */
    @Transaction
    suspend fun deleteMoveIfUnused(move: MaterialMove): Boolean {
        if (stockWithout(move.id, move.materialId) < -QUANTITY_TOLERANCE) return false
        delete(move)
        return true
    }

    @Query("UPDATE material_requests SET status = 'RECEIVED' WHERE id = :id AND status = 'APPROVED'")
    suspend fun markReceived(id: String): Int

    /** Closes an approved request and adds it to stock. A second tap does nothing. */
    @Transaction
    suspend fun receive(request: MaterialRequest, date: LocalDate) {
        if (markReceived(request.id) == 0) return
        save(
            MaterialMove(
                projectId = request.projectId,
                materialId = request.materialId,
                type = MoveType.RECEIVED,
                quantity = request.quantity,
                date = date
            )
        )
    }
}

/** Quantities are decimals, so 0.1 + 0.2 must still cover 0.3. */
const val QUANTITY_TOLERANCE = 0.0001

@Database(
    entities = [
        Project::class, Party::class, Worker::class, Attendance::class, MoneyEntry::class,
        Material::class, MaterialMove::class, MaterialRequest::class,
        Task::class, TaskProgress::class, DayNote::class, SitePhoto::class,
        Business::class, Bill::class, BillItem::class
    ],
    version = NEEV_DATABASE_VERSION,
    // No migrations while Neev is in development: a schema change starts with an empty database.
    exportSchema = false
)
@TypeConverters(Converters::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun siteDao(): SiteDao
    abstract fun billDao(): BillDao
}
