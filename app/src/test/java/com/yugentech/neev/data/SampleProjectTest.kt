package com.yugentech.neev.data

import com.yugentech.neev.logic.ProjectData
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class SampleProjectTest {
    // One sample for each day of the week, since Sundays move things around.
    private val todays = (0L..6L).map { LocalDate.of(2026, 12, 14).plusDays(it) }

    private fun SampleProject.data() = ProjectData(
        project, parties, money, workers, attendance, materials, moves, requests, tasks, progress, notes
    )

    private fun eachSample(check: (LocalDate, SampleProject) -> Unit) = todays.forEach { check(it, sampleProject(it)) }

    @Test
    fun stockNeverGoesBelowZero() = eachSample { today, sample ->
        sample.materials.forEach { material ->
            var stock = 0.0
            sample.moves.filter { it.materialId == material.id }.groupBy { it.date }.toSortedMap().forEach { (date, moves) ->
                stock += moves.sumOf { if (it.type == MoveType.RECEIVED) it.quantity else -it.quantity }
                assertTrue("${material.name} below zero on $date (today $today)", stock >= -QUANTITY_TOLERANCE)
            }
        }
    }

    @Test
    fun everyReferenceExists() = eachSample { _, sample ->
        val projectId = sample.project.id
        val workers = sample.workers.map { it.id }.toSet()
        val parties = sample.parties.map { it.id }.toSet()
        val materials = sample.materials.map { it.id }.toSet()
        val tasks = sample.tasks.map { it.id }.toSet()

        assertTrue(sample.attendance.all { it.workerId in workers && it.projectId == projectId })
        assertTrue(sample.money.all { it.projectId == projectId })
        assertTrue(sample.money.all { it.partyId == null || it.partyId in parties })
        assertTrue(sample.money.all { it.workerId == null || it.workerId in workers })
        assertTrue(sample.moves.all { it.materialId in materials && it.projectId == projectId })
        assertTrue(sample.requests.all { it.materialId in materials && it.projectId == projectId })
        assertTrue(sample.progress.all { it.taskId in tasks && it.projectId == projectId })
        assertTrue((sample.workers.map { it.projectId } + sample.materials.map { it.projectId } +
            sample.tasks.map { it.projectId } + sample.notes.map { it.projectId }).all { it == projectId })
    }

    @Test
    fun keysAreUnique() = eachSample { _, sample ->
        val ids = sample.parties.map { it.id } + sample.workers.map { it.id } + sample.money.map { it.id } +
            sample.materials.map { it.id } + sample.moves.map { it.id } + sample.requests.map { it.id } +
            sample.tasks.map { it.id } + sample.progress.map { it.id }
        assertEquals(ids.size, ids.toSet().size)
        assertEquals(sample.attendance.size, sample.attendance.map { it.workerId to it.date }.toSet().size)
        assertEquals(sample.notes.size, sample.notes.map { it.date }.toSet().size)
    }

    @Test
    fun nothingHappensAfterToday() = eachSample { today, sample ->
        val dates = sample.attendance.map { it.date } + sample.money.map { it.date } + sample.moves.map { it.date } +
            sample.progress.map { it.date } + sample.notes.map { it.date } + sample.project.startDate
        assertTrue(dates.all { it <= today })
        assertTrue(dates.none { it.dayOfWeek == java.time.DayOfWeek.SUNDAY })
    }

    @Test
    fun projectMakesAProfitAndHasCash() = eachSample { today, sample ->
        val data = sample.data()
        assertTrue("profit ${data.profit} on $today", data.profit > 0)
        assertTrue("cash ${data.cashInHand} on $today", data.cashInHand > 0)
    }

    @Test
    fun everyScreenHasSomethingToShow() = eachSample { today, sample ->
        val data = sample.data()
        assertTrue(sample.workers.size in 6..8)
        assertTrue(sample.workers.any { data.wagesDue(it) > 0 })
        assertTrue(sample.attendance.any { it.presence == Presence.HALF })
        assertTrue(sample.attendance.any { it.presence == Presence.ABSENT })
        assertTrue(sample.attendance.any { it.overtimeHours > 0 })
        assertTrue(sample.tasks.count { data.fraction(it) >= 1f } >= 3)
        assertTrue(sample.tasks.any { data.fraction(it) in 0.01f..0.99f })
        assertTrue(sample.tasks.any { data.fraction(it) < 1f && it.dueDate < today })
        // A "To order" list: open ones to order and a delivered one, nothing waiting for approval or rejected.
        assertEquals(3, sample.requests.count { it.status == RequestStatus.APPROVED })
        assertTrue(sample.requests.any { it.status == RequestStatus.RECEIVED })
        assertTrue(sample.requests.none { it.status == RequestStatus.PENDING || it.status == RequestStatus.REJECTED })
        assertTrue(sample.notes.size >= 5)
        assertTrue(sample.parties.all { "(sample)" in it.name && it.phone.isEmpty() })
        assertTrue(sample.workers.all { it.phone.isEmpty() })
    }

    @Test
    fun sameDayGivesTheSameSample() {
        assertEquals(sampleProject(todays[0]), sampleProject(todays[0]))
    }
}
