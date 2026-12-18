package com.yugentech.neev.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import java.time.LocalDate
import java.util.UUID

// All money is in paise, so totals never pick up rounding errors.

fun newId(): String = UUID.randomUUID().toString()

enum class ProjectStatus(val label: String) { ACTIVE("Active"), ON_HOLD("On hold"), DONE("Completed") }

@Entity(tableName = "projects")
data class Project(
    @PrimaryKey val id: String = newId(),
    val name: String,
    val client: String = "",
    val address: String = "",
    /** GST code of the state the site is in, which decides the tax on building work. */
    val siteState: String? = null,
    val contractValue: Long = 0,
    val startDate: LocalDate = LocalDate.now(),
    val status: ProjectStatus = ProjectStatus.ACTIVE,
    val createdAt: Long = System.currentTimeMillis()
)

enum class PartyType(val label: String) {
    CLIENT("Client"), SUPPLIER("Supplier"), SUBCONTRACTOR("Subcontractor"), OTHER("Other")
}

/** Anyone the business deals with. Parties are shared by all projects. */
@Entity(tableName = "parties")
data class Party(
    @PrimaryKey val id: String = newId(),
    val name: String,
    val phone: String = "",
    val type: PartyType = PartyType.SUPPLIER,
    @ColumnInfo(defaultValue = "") val address: String = "",
    @ColumnInfo(defaultValue = "") val gstin: String = "",
    /** GST state code. */
    val state: String? = null
)

@Entity(
    tableName = "workers",
    foreignKeys = [ForeignKey(Project::class, ["id"], ["projectId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("projectId")]
)
data class Worker(
    @PrimaryKey val id: String = newId(),
    val projectId: String,
    val name: String,
    val trade: String = "",
    val phone: String = "",
    val dailyWage: Long,
    /** False once removed from the site. The row stays, because past wages still count. */
    val active: Boolean = true
)

enum class Presence(val label: String, val days: Double) {
    PRESENT("Full", 1.0), HALF("Half", 0.5), ABSENT("Absent", 0.0)
}

@Entity(
    tableName = "attendance",
    primaryKeys = ["workerId", "date"],
    foreignKeys = [
        ForeignKey(Worker::class, ["id"], ["workerId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(Project::class, ["id"], ["projectId"], onDelete = ForeignKey.CASCADE)
    ],
    indices = [Index("projectId")]
)
data class Attendance(
    val workerId: String,
    val date: LocalDate,
    val projectId: String,
    val presence: Presence,
    val overtimeHours: Int = 0,
    /** The daily wage on that date, so a later raise doesn't change past pay. */
    val dailyWage: Long
)

enum class MoneyType(val label: String) {
    RECEIVED("Payment in"),
    PAID("Payment out"),
    EXPENSE("Site expense"),
    SALES_INVOICE("Sales invoice"),
    PURCHASE_BILL("Material bill"),
    SUBCONTRACT_BILL("Subcontractor bill"),
    WAGE("Wage payment")
}

@Entity(
    tableName = "money",
    foreignKeys = [
        ForeignKey(Project::class, ["id"], ["projectId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(Party::class, ["id"], ["partyId"]),
        ForeignKey(Worker::class, ["id"], ["workerId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(Bill::class, ["id"], ["billId"], onDelete = ForeignKey.CASCADE)
    ],
    indices = [Index("projectId"), Index("partyId"), Index("workerId"), Index("billId")]
)
data class MoneyEntry(
    @PrimaryKey val id: String = newId(),
    val projectId: String,
    val type: MoneyType,
    val amount: Long,
    /** The GST inside [amount] on an invoice. It is owed to the government, so it is never profit. */
    @ColumnInfo(defaultValue = "0") val tax: Long = 0,
    val date: LocalDate,
    val partyId: String? = null,
    val workerId: String? = null,
    /** Set when the entry belongs to an invoice. It then changes only through the invoice. */
    val billId: String? = null,
    val note: String = "",
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "materials",
    foreignKeys = [ForeignKey(Project::class, ["id"], ["projectId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("projectId")]
)
data class Material(
    @PrimaryKey val id: String = newId(),
    val projectId: String,
    val name: String,
    val unit: String
)

enum class MoveType(val label: String) { RECEIVED("Received"), USED("Used") }

@Entity(
    tableName = "material_moves",
    foreignKeys = [
        ForeignKey(Project::class, ["id"], ["projectId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(Material::class, ["id"], ["materialId"], onDelete = ForeignKey.CASCADE)
    ],
    indices = [Index("projectId"), Index("materialId")]
)
data class MaterialMove(
    @PrimaryKey val id: String = newId(),
    val projectId: String,
    val materialId: String,
    val type: MoveType,
    val quantity: Double,
    val date: LocalDate,
    val createdAt: Long = System.currentTimeMillis()
)

enum class RequestStatus(val label: String) {
    PENDING("Waiting for approval"), APPROVED("Approved"), REJECTED("Rejected"), RECEIVED("Received")
}

@Entity(
    tableName = "material_requests",
    foreignKeys = [
        ForeignKey(Project::class, ["id"], ["projectId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(Material::class, ["id"], ["materialId"], onDelete = ForeignKey.CASCADE)
    ],
    indices = [Index("projectId"), Index("materialId")]
)
data class MaterialRequest(
    @PrimaryKey val id: String = newId(),
    val projectId: String,
    val materialId: String,
    val quantity: Double,
    val neededBy: LocalDate,
    val status: RequestStatus = RequestStatus.PENDING,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "tasks",
    foreignKeys = [ForeignKey(Project::class, ["id"], ["projectId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("projectId")]
)
data class Task(
    @PrimaryKey val id: String = newId(),
    val projectId: String,
    val name: String,
    val unit: String,
    val plannedQuantity: Double,
    val dueDate: LocalDate,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "task_progress",
    foreignKeys = [
        ForeignKey(Project::class, ["id"], ["projectId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(Task::class, ["id"], ["taskId"], onDelete = ForeignKey.CASCADE)
    ],
    indices = [Index("projectId"), Index("taskId")]
)
data class TaskProgress(
    @PrimaryKey val id: String = newId(),
    val projectId: String,
    val taskId: String,
    val quantity: Double,
    val date: LocalDate
)

/** What the site engineer writes about a day. The rest of the daily report is worked out. */
@Entity(
    tableName = "day_notes",
    primaryKeys = ["projectId", "date"],
    foreignKeys = [ForeignKey(Project::class, ["id"], ["projectId"], onDelete = ForeignKey.CASCADE)]
)
data class DayNote(val projectId: String, val date: LocalDate, val text: String)

/** A picture of the site on a day. The image is a file in [PhotoStore]. */
@Entity(
    tableName = "photos",
    foreignKeys = [ForeignKey(Project::class, ["id"], ["projectId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("projectId")]
)
data class SitePhoto(
    @PrimaryKey val id: String = newId(),
    val projectId: String,
    val date: LocalDate,
    val fileName: String,
    val caption: String = "",
    val createdAt: Long = System.currentTimeMillis()
)
