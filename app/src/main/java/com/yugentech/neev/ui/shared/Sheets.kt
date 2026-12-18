package com.yugentech.neev.ui.shared

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.yugentech.neev.logic.asRupees
import com.yugentech.neev.ui.theme.Neev
import com.yugentech.neev.ui.theme.Section
import com.yugentech.neev.ui.theme.figures
import kotlin.math.roundToInt

/** Puts one row of a list on a sheet. Rows next to each other share it, with a hairline between them. */
@Composable
fun Modifier.onSheet(index: Int = 0, count: Int = 1): Modifier {
    val rule = Neev.colors.rule
    val top = if (index == 0) SheetCorner else 0.dp
    val bottom = if (index == count - 1) SheetCorner else 0.dp
    return this
        .padding(horizontal = BlockMargin)
        .clip(RoundedCornerShape(top, top, bottom, bottom))
        .background(Neev.colors.sheet)
        .drawWithContent {
            drawContent()
            if (index > 0) drawLine(rule, Offset(SheetMargin.toPx(), 0f), Offset(size.width - SheetMargin.toPx(), 0f), 1.dp.toPx())
        }
}

/** The solid block of section colour that opens a page, with the page's main figure on it. */
@Composable
fun Masthead(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier
            .fillMaxWidth()
            .padding(horizontal = BlockMargin)
            .clip(MaterialTheme.shapes.extraLarge)
            .background(Neev.section.fill)
            .padding(vertical = 20.dp)
    ) { CompositionLocalProvider(LocalContentColor provides Neev.section.onFill) { content() } }
}

/**
 * A page's title over two lines: a soft word, then a strong one. As it scrolls away it shrinks
 * and fades towards its start.
 */
@Composable
fun PageTitle(soft: String, strong: String, strongModifier: Modifier = Modifier, inset: Dp = PageMargin) {
    var gone by remember { mutableFloatStateOf(0f) }
    Column(
        Modifier
            .fillMaxWidth()
            .onGloballyPositioned {
                gone = (-it.positionInParent().y / it.size.height.coerceAtLeast(1)).coerceIn(0f, 1f)
            }
            .graphicsLayer {
                transformOrigin = TransformOrigin(0f, 1f)
                scaleX = 1f - 0.14f * gone
                scaleY = scaleX
                alpha = 1f - gone
            }
            .padding(start = inset, end = inset, top = 4.dp, bottom = 18.dp)
            .semantics(mergeDescendants = true) { heading() }
    ) {
        val style = MaterialTheme.typography.headlineLarge
        Text(soft, style = style.copy(fontWeight = FontWeight.Normal), color = Neev.colors.inkSoft)
        Text(strong, strongModifier, style = style, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

/** Shrinks a block a little while it is pressed. The same [source] goes to its clickable. */
@Composable
fun Modifier.pressScale(source: InteractionSource): Modifier {
    val pressed by source.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.97f else 1f, label = "press")
    return graphicsLayer { scaleX = scale; scaleY = scale }
}

/** A solid block that shows one figure from a section and opens it. */
@Composable
fun Tile(
    section: Section,
    icon: ImageVector,
    figure: String,
    label: String,
    modifier: Modifier = Modifier,
    large: Boolean = false,
    onClick: () -> Unit
) {
    val source = remember { MutableInteractionSource() }
    val type = MaterialTheme.typography
    Column(
        modifier
            .pressScale(source)
            .clip(MaterialTheme.shapes.large)
            .background(section.fill)
            .clickable(source, ripple(), role = Role.Button, onClick = onClick)
            .heightIn(min = if (large) 156.dp else 128.dp)
            .padding(if (large) 18.dp else 14.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Box(
            Modifier.size(if (large) 40.dp else 34.dp).clip(CircleShape).background(section.onFill.copy(alpha = 0.12f)),
            contentAlignment = Alignment.Center
        ) { Icon(icon, null, Modifier.size(20.dp), tint = section.onFill) }
        Column(Modifier.padding(top = 10.dp)) {
            Text(
                figure,
                style = if (large && figure.length <= 8) type.headlineLarge else type.headlineSmall,
                color = section.onFill, maxLines = 1, overflow = TextOverflow.Ellipsis
            )
            Text(label, style = type.bodyMedium, color = section.onFillSoft)
        }
    }
}

/** A label with its figure under it, for a [Masthead]. */
@Composable
fun HeaderFigure(label: String, modifier: Modifier = Modifier, figure: @Composable () -> Unit) {
    Column(modifier) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = Neev.section.onFillSoft)
        figure()
    }
}

/** The smaller figures side by side under the main one. */
@Composable
fun HeaderFacts(vararg facts: Pair<String, String>, modifier: Modifier = Modifier) {
    Row(
        modifier.fillMaxWidth().padding(horizontal = PageMargin),
        horizontalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        facts.forEach { (label, figure) ->
            HeaderFigure(label, Modifier.weight(1f)) {
                Text(figure, style = MaterialTheme.typography.titleLarge)
            }
        }
    }
}

enum class Tone { GOOD, WAITING, BAD, QUIET }

/** A short status. Always worded, so the colour only backs it up. */
data class Tag(val text: String, val tone: Tone)

@Composable
fun TagLabel(tag: Tag, modifier: Modifier = Modifier) {
    val color = when (tag.tone) {
        Tone.GOOD -> Neev.colors.settled
        Tone.WAITING -> Neev.colors.caution
        Tone.BAD -> Neev.colors.oxide
        Tone.QUIET -> Neev.colors.inkSoft
    }
    Text(
        tag.text,
        modifier
            .clip(CircleShape)
            .background(color.copy(alpha = 0.12f))
            .padding(horizontal = 9.dp, vertical = 3.dp),
        style = MaterialTheme.typography.labelMedium,
        color = color
    )
}

/** An icon in a circle washed with its own colour. */
@Composable
fun MarkIcon(icon: ImageVector, color: Color = Neev.section.accent) {
    Box(
        Modifier.size(42.dp).clip(CircleShape).background(color.copy(alpha = 0.14f)),
        contentAlignment = Alignment.Center
    ) { Icon(icon, null, Modifier.size(22.dp), tint = color) }
}

/** A person or business by their initials. Decorative, as the name is always written beside it. */
@Composable
fun Avatar(name: String) {
    val initials = name.split(' ').filter { it.isNotEmpty() }.take(2).joinToString("") { it.take(1).uppercase() }
    Box(
        Modifier.size(42.dp).clip(CircleShape).background(Neev.section.tint).clearAndSetSemantics {},
        contentAlignment = Alignment.Center
    ) {
        // Sized by the circle, not the reader's text size, which would push it out.
        val size = with(LocalDensity.current) { 16.dp.toSp() }
        Text(initials, color = Neev.section.accent, fontSize = size, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

data class Cost(val label: String, val amount: Long, val color: Color)

/** Where the money went: one bar split by kind of cost, with every amount written out below. */
@Composable
fun CostBreakdown(costs: List<Cost>, modifier: Modifier = Modifier) {
    val total = costs.sumOf { it.amount }
    Column(modifier.padding(SheetMargin), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row {
            Text("Spent so far", Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
            Text(total.asRupees(), style = MaterialTheme.typography.bodyLarge.figures)
        }
        if (total > 0) {
            Row(
                Modifier.fillMaxWidth().height(24.dp).clip(CircleShape),
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                costs.filter { it.amount > 0 }.forEach {
                    // Kept wide enough to see, however small its share.
                    val share = (it.amount.toFloat() / total).coerceAtLeast(0.015f)
                    Box(Modifier.weight(share).height(24.dp).background(it.color))
                }
            }
        }
        costs.forEach { cost ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(Modifier.size(12.dp).clip(CircleShape).background(cost.color))
                Text(cost.label, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                if (cost.amount in 1..<total) {
                    Text(
                        (cost.amount * 100f / total).roundToInt().let { if (it == 0) "under 1%" else "$it%" },
                        style = MaterialTheme.typography.bodyMedium,
                        color = Neev.colors.inkSoft
                    )
                }
                Text(cost.amount.asRupees(), style = MaterialTheme.typography.bodyMedium.figures)
            }
        }
    }
}
