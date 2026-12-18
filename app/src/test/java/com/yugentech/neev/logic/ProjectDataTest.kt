package com.yugentech.neev.logic

import com.yugentech.neev.data.Attendance
import com.yugentech.neev.data.DayNote
import com.yugentech.neev.data.MoneyEntry
import com.yugentech.neev.data.MoneyType
import com.yugentech.neev.data.Presence
import com.yugentech.neev.data.Project
import com.yugentech.neev.data.Task
import com.yugentech.neev.data.TaskProgress
import com.yugentech.neev.data.Worker
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class ProjectDataTest {
    private val day = LocalDate.of(2026, 12, 16)
    private val project = Project(id = "p", name = "Villa")
    private val worker = Worker(id = "w", projectId = "p", name = "Ravi", trade = "Mason", dailyWage = 80_000)

    private fun mark(presence: Presence, overtime: Int = 0) =
        Attendance("w", day, "p", presence, overtime, dailyWage = 80_000)

    private fun entry(type: MoneyType, amount: Long, workerId: String? = null) =
        MoneyEntry(projectId = "p", type = type, amount = amount, date = day, workerId = workerId)

    @Test
    fun payCountsHalfDaysAndOvertime() {
        assertEquals(80_000, mark(Presence.PRESENT).pay)
        assertEquals(40_000, mark(Presence.HALF).pay)
        assertEquals(100_000, mark(Presence.PRESENT, overtime = 2).pay)
        assertEquals(0, mark(Presence.ABSENT, overtime = 2).pay)
    }

    @Test
    fun payingWagesReducesCashButIsNotASecondCost() {
        val data = ProjectData(
            project,
            workers = listOf(worker),
            attendance = listOf(mark(Presence.PRESENT)),
            money = listOf(
                entry(MoneyType.SALES_INVOICE, 500_000),
                entry(MoneyType.RECEIVED, 300_000),
                entry(MoneyType.WAGE, 50_000, workerId = "w")
            )
        )
        assertEquals(80_000, data.totalCost)
        assertEquals(420_000, data.profit)
        assertEquals(250_000, data.cashInHand)
        assertEquals(30_000, data.wagesDue(worker))
    }

    @Test
    fun partyBalanceClearsWhenBillsArePaid() {
        val supplier = listOf(entry(MoneyType.PURCHASE_BILL, 90_000), entry(MoneyType.PAID, 90_000))
        assertEquals(0, supplier.sumOf { it.partyEffect })
        assertEquals(70_000, entry(MoneyType.SALES_INVOICE, 70_000).partyEffect)
    }

    @Test
    fun taskProgressStopsAtComplete() {
        val task = Task(id = "t", projectId = "p", name = "Plaster", unit = "sqft", plannedQuantity = 100.0, dueDate = day)
        val data = ProjectData(
            project, tasks = listOf(task),
            progress = listOf(TaskProgress(projectId = "p", taskId = "t", quantity = 120.0, date = day))
        )
        assertEquals(1f, data.overallProgress)
    }

    @Test
    fun amountsAreParsedToPaise() {
        assertEquals(125_050L, "1250.50".toPaise())
        assertEquals(12_500_000L, "1,25,000".toPaise())
        assertNull("".toPaise())
        assertNull("abc".toPaise())
        assertNull("1e30".toPaise())
        assertNull("999999999999".toPaise())
        assertNull("-5".toPaise())
    }

    @Test
    fun earlierReportIgnoresLaterProgress() {
        val task = Task(id = "t", projectId = "p", name = "Plaster", unit = "sqft", plannedQuantity = 100.0, dueDate = day)
        val data = ProjectData(
            project, tasks = listOf(task),
            progress = listOf(
                TaskProgress(projectId = "p", taskId = "t", quantity = 29.0, date = day),
                TaskProgress(projectId = "p", taskId = "t", quantity = 50.0, date = day.plusDays(1))
            )
        )
        assertTrue("29% complete" in data.dailyReport(day))
    }

    @Test
    fun percentOnlyReaches100WhenComplete() {
        assertEquals(99, 0.999f.asPercent())
        assertEquals(100, 1f.asPercent())
    }

    @Test
    fun reportOnlyCoversItsOwnDay() {
        val data = ProjectData(
            project, workers = listOf(worker), attendance = listOf(mark(Presence.PRESENT)),
            notes = listOf(DayNote("p", day, "Slab poured"))
        )
        val report = data.dailyReport(day)
        assertTrue("Mason: 1" in report)
        assertTrue("Slab poured" in report)
        assertFalse("Slab poured" in data.dailyReport(day.plusDays(1)))
    }
}
