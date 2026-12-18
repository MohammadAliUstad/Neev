package com.yugentech.neev.ui.shared

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.yugentech.neev.ui.theme.Neev

/** Draws from zero the first time it is shown, and afterwards moves only when the value does. */
@Composable
private fun drawnFraction(target: Float): () -> Float {
    var drawn by rememberSaveable { mutableStateOf(false) }
    val value = remember { Animatable(if (drawn) target else 0f) }
    LaunchedEffect(target) {
        drawn = true
        value.animateTo(target, spring(Spring.DampingRatioNoBouncy, Spring.StiffnessVeryLow))
    }
    return { value.value }
}

/** Progress as a drawing's dimension line: the full length, and how much of it is reached. */
@Composable
fun DimensionLine(
    fraction: Float,
    label: String,
    modifier: Modifier = Modifier,
    mark: Color = Neev.section.accent,
    rule: Color = Neev.colors.inkSoft.copy(alpha = 0.5f)
) {
    val target = fraction.coerceIn(0f, 1f)
    val drawn = drawnFraction(target)
    Canvas(
        modifier
            .fillMaxWidth()
            .height(14.dp)
            .semantics {
                contentDescription = label
                progressBarRangeInfo = ProgressBarRangeInfo(target, 0f..1f)
            }
    ) {
        val inset = 4.dp.toPx()
        val y = size.height / 2
        val end = size.width - inset
        val reach = inset + (end - inset) * drawn()
        val slant = 4.dp.toPx()

        fun tick(x: Float, color: Color) = drawLine(
            color, Offset(x - slant, y + slant), Offset(x + slant, y - slant), 1.5.dp.toPx()
        )
        drawLine(rule, Offset(inset, y), Offset(end, y), 1.dp.toPx())
        tick(end, rule)
        drawLine(mark, Offset(inset, y), Offset(reach, y), 4.dp.toPx())
        tick(inset, mark)
        tick(reach, mark)
    }
}

/** The floor being built, when the building is drawn on a solid blue block. */
val Risen = Color(0xFFFFD27A)

/** A building in section that goes up with the project. Floors still to come are dashed. */
@Composable
fun BuildingSection(
    progress: Float,
    modifier: Modifier = Modifier,
    floors: Int = 4,
    ink: Color = Neev.section.accent,
    planned: Color = Neev.colors.inkSoft.copy(alpha = 0.5f),
    rising: Color = Neev.colors.oxide
) {
    val built = drawnFraction(progress.coerceIn(0f, 1f))
    // Decorative: the percentage is always written next to it.
    Canvas(modifier) {
        val line = 1.dp.toPx()
        val slab = 4.dp.toPx()
        val column = 3.dp.toPx()
        val ground = size.height * 0.88f
        val floorHeight = (ground - slab) / floors
        val left = size.width * 0.12f
        val right = size.width * 0.88f
        val columns = List(4) { left + column / 2 + (right - left - column) * it / 3 }
        val dashes = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 4.dp.toPx()))

        drawLine(ink, Offset(0f, ground), Offset(size.width, ground), line)
        columns.forEach { x ->
            drawRect(ink, Offset(x - column * 2, ground), Size(column * 4, size.height - ground))
        }

        val level = built() * floors
        repeat(floors) { floor ->
            val base = ground - floorHeight * floor
            val top = base - floorHeight
            val done = (level - floor).coerceIn(0f, 1f)
            // Columns take the first two thirds of a floor, the slab the rest.
            val raised = (done / 0.66f).coerceAtMost(1f)
            val cast = ((done - 0.66f) / 0.34f).coerceIn(0f, 1f)

            if (done < 1f) {
                columns.forEach { drawLine(planned, Offset(it, base), Offset(it, top), line, pathEffect = dashes) }
                drawLine(planned, Offset(left, top), Offset(right, top), line, pathEffect = dashes)
            }
            if (done > 0f) {
                val color = if (done < 1f) rising else ink
                val height = floorHeight * raised
                columns.forEach { drawRect(color, Offset(it - column / 2, base - height), Size(column, height)) }
                drawRect(color, Offset(left, top), Size((right - left) * cast, slab))
            }
        }
    }
}
