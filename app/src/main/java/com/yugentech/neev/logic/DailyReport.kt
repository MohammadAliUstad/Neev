package com.yugentech.neev.logic

import com.yugentech.neev.data.MoveType
import com.yugentech.neev.data.Presence
import java.time.LocalDate

/** The day's work on site as text that can be sent to the client or office. */
fun ProjectData.dailyReport(date: LocalDate): String = buildString {
    appendLine(project.name)
    appendLine("Daily report, ${date.asText()}")

    val present = attendance.filter { it.date == date && it.presence != Presence.ABSENT }
    section("Labour")
    if (present.isEmpty()) appendLine("No attendance marked")
    val workersById = workers.associateBy { it.id }
    present.groupBy { workersById[it.workerId]?.trade.orEmpty().ifBlank { "General" } }
        .toSortedMap()
        .forEach { (trade, marks) -> appendLine("$trade: ${marks.size}") }
    val overtime = present.sumOf { it.overtimeHours }
    if (overtime > 0) appendLine("Overtime: $overtime hours")

    val today = progress.filter { it.date == date }.groupBy { it.taskId }
    if (today.isNotEmpty()) {
        section("Work done")
        tasks.filter { it.id in today }.forEach { task ->
            val quantity = today.getValue(task.id).sumOf { it.quantity }
            val percent = fraction(task, until = date).asPercent()
            appendLine("${task.name}: ${quantity.asQuantity()} ${task.unit} ($percent% complete overall)")
        }
    }

    MoveType.entries.forEach { type ->
        val moved = moves.filter { it.date == date && it.type == type }.groupBy { it.materialId }
        if (moved.isNotEmpty()) {
            section("Material ${type.label.lowercase()}")
            materials.filter { it.id in moved }.forEach { material ->
                appendLine("${material.name}: ${moved.getValue(material.id).sumOf { it.quantity }.asQuantity()} ${material.unit}")
            }
        }
    }

    notes.firstOrNull { it.date == date }?.text?.takeIf { it.isNotBlank() }?.let {
        section("Notes")
        appendLine(it)
    }
}.trim()

private fun StringBuilder.section(title: String) {
    appendLine()
    appendLine(title.uppercase())
}
