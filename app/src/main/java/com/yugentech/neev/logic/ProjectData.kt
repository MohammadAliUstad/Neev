package com.yugentech.neev.logic

import com.yugentech.neev.data.Attendance
import com.yugentech.neev.data.DayNote
import com.yugentech.neev.data.Material
import com.yugentech.neev.data.MaterialMove
import com.yugentech.neev.data.MaterialRequest
import com.yugentech.neev.data.MoneyEntry
import com.yugentech.neev.data.MoneyType
import com.yugentech.neev.data.MoveType
import com.yugentech.neev.data.Party
import com.yugentech.neev.data.Presence
import com.yugentech.neev.data.Project
import com.yugentech.neev.data.SitePhoto
import com.yugentech.neev.data.Task
import com.yugentech.neev.data.TaskProgress
import com.yugentech.neev.data.Worker
import java.time.LocalDate
import kotlin.math.roundToInt
import kotlin.math.roundToLong

const val HOURS_PER_DAY = 8

/** Everything recorded for one project, and the figures worked out from it. */
data class ProjectData(
    val project: Project,
    val parties: List<Party> = emptyList(),
    val money: List<MoneyEntry> = emptyList(),
    val workers: List<Worker> = emptyList(),
    val attendance: List<Attendance> = emptyList(),
    val materials: List<Material> = emptyList(),
    val moves: List<MaterialMove> = emptyList(),
    val requests: List<MaterialRequest> = emptyList(),
    val tasks: List<Task> = emptyList(),
    val progress: List<TaskProgress> = emptyList(),
    val notes: List<DayNote> = emptyList(),
    val photos: List<SitePhoto> = emptyList()
) {
    /** Everything billed to clients, with GST: what they have to pay. */
    val invoiced get() = money.total(MoneyType.SALES_INVOICE)

    /** What was earned from those invoices. The GST in them goes to the government. */
    val invoicedBeforeGst get() = money.filter { it.type == MoneyType.SALES_INVOICE }.sumOf { it.amount - it.tax }
    val received get() = money.total(MoneyType.RECEIVED)
    val materialCost get() = money.total(MoneyType.PURCHASE_BILL)
    val subcontractCost get() = money.total(MoneyType.SUBCONTRACT_BILL)
    val otherCost get() = money.total(MoneyType.EXPENSE)

    /** Wages earned, paid or not. Wage payments are cash out, not a second cost. */
    val labourCost get() = attendance.sumOf { it.pay }
    val totalCost get() = materialCost + subcontractCost + otherCost + labourCost
    val profit get() = invoicedBeforeGst - totalCost
    val cashInHand get() = money.cashBalance()

    fun wagesDue(worker: Worker): Long =
        attendance.filter { it.workerId == worker.id }.sumOf { it.pay } -
            money.filter { it.workerId == worker.id && it.type == MoneyType.WAGE }.sumOf { it.amount }

    fun stock(material: Material): Double = moves.filter { it.materialId == material.id }
        .sumOf { if (it.type == MoveType.RECEIVED) it.quantity else -it.quantity }

    /** Work done on the task, up to and including [until]. */
    fun done(task: Task, until: LocalDate = LocalDate.MAX): Double =
        progress.filter { it.taskId == task.id && it.date <= until }.sumOf { it.quantity }

    fun fraction(task: Task, until: LocalDate = LocalDate.MAX): Float = task.fractionOf(done(task, until))

    val overallProgress: Float get() = overallProgress(tasks, progress)
}

private fun Task.fractionOf(done: Double): Float =
    if (plannedQuantity <= 0) 0f else (done / plannedQuantity).toFloat().coerceIn(0f, 1f)

/** The average completion of [tasks], each counting the same. */
fun overallProgress(tasks: List<Task>, progress: List<TaskProgress>): Float {
    if (tasks.isEmpty()) return 0f
    val byTask = progress.groupBy { it.taskId }
    return tasks.map { task -> task.fractionOf(byTask[task.id].orEmpty().sumOf { it.quantity }) }.average().toFloat()
}

/** Pay for the day. Overtime is paid at the normal hourly rate of an 8-hour day; absence pays nothing. */
val Attendance.pay: Long
    get() = if (presence == Presence.ABSENT) 0
    else (dailyWage * (presence.days + overtimeHours.toDouble() / HOURS_PER_DAY)).roundToLong()

/** A fraction as a whole percentage, which only reaches 100 once the work is complete. */
fun Float.asPercent(): Int = if (this >= 1f) 100 else (this * 100).roundToInt().coerceAtMost(99)

fun List<MoneyEntry>.total(type: MoneyType): Long = filter { it.type == type }.sumOf { it.amount }

/** Money that has changed hands. Bills and invoices don't count until they are paid. */
fun List<MoneyEntry>.cashBalance(): Long =
    total(MoneyType.RECEIVED) - total(MoneyType.PAID) - total(MoneyType.EXPENSE) - total(MoneyType.WAGE)

/** How an entry moves a party's balance: above zero means they owe us, below means we owe them. */
val MoneyEntry.partyEffect: Long
    get() = when (type) {
        MoneyType.SALES_INVOICE, MoneyType.PAID -> amount
        MoneyType.RECEIVED, MoneyType.PURCHASE_BILL, MoneyType.SUBCONTRACT_BILL -> -amount
        MoneyType.EXPENSE, MoneyType.WAGE -> 0
    }
