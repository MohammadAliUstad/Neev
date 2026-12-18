package com.yugentech.neev.ui.shared

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.isSpecified
import com.yugentech.neev.data.Presence
import com.yugentech.neev.logic.asRupees
import com.yugentech.neev.ui.theme.Neev
import com.yugentech.neev.ui.theme.figures

/** An amount whose digits roll when it changes: up for more, down for less. */
@Composable
fun AnimatedRupees(
    paise: Long,
    modifier: Modifier = Modifier,
    style: TextStyle = MaterialTheme.typography.displaySmall,
    color: Color = Neev.colors.ink
) {
    val text = paise.asRupees()
    val measurer = rememberTextMeasurer()
    BoxWithConstraints(modifier.clearAndSetSemantics { contentDescription = text }) {
        val width = measurer.measure(text, style, maxLines = 1, softWrap = false).size.width
        // Shrinks a large amount to fit, leaving a little for digits being spaced one by one.
        val fit = (constraints.maxWidth * 0.97f / width).coerceAtMost(1f)
        val lineHeight = if (style.lineHeight.isSpecified) style.lineHeight * fit else style.lineHeight
        RollingText(paise, text, style.copy(fontSize = style.fontSize * fit, lineHeight = lineHeight), color)
    }
}

@Composable
private fun RollingText(paise: Long, text: String, style: TextStyle, color: Color) {
    Row {
        text.forEachIndexed { index, char ->
            // Counted from the right, so the units digit stays itself when the amount gets longer.
            key(text.length - index) {
                AnimatedContent(
                    targetState = paise to char,
                    contentKey = { it.second },
                    transitionSpec = {
                        val direction = if (targetState.first >= initialState.first) 1 else -1
                        (slideInVertically { it * direction } + fadeIn())
                            .togetherWith(slideOutVertically { -it * direction } + fadeOut())
                            .using(SizeTransform(clip = true))
                    },
                    label = "digit"
                ) { (_, shown) -> Text(shown.toString(), style = style, color = color, maxLines = 1) }
            }
        }
    }
}

/** One worker's mark in the muster roll. The chosen mark lands like a rubber stamp. */
@Composable
fun StampToggle(
    worker: String,
    presence: Presence?,
    onMark: (Presence) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(modifier.selectableGroup(), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        Presence.entries.forEach { option ->
            Stamp(worker, option, option == presence) { onMark(option) }
        }
    }
}

@Composable
private fun Stamp(worker: String, option: Presence, selected: Boolean, onClick: () -> Unit) {
    val haptics = LocalHapticFeedback.current
    val press = remember { Animatable(1f) }
    val wasSelected = remember { booleanArrayOf(selected) }
    LaunchedEffect(selected) {
        if (selected && !wasSelected[0]) {
            press.snapTo(1.35f)
            press.animateTo(1f, spring(dampingRatio = 0.55f, stiffness = Spring.StiffnessMedium))
        }
        wasSelected[0] = selected
    }
    val tone = when (option) {
        Presence.PRESENT -> Neev.colors.settled
        Presence.HALF -> Neev.colors.caution
        Presence.ABSENT -> Neev.colors.oxide
    }
    val fill by animateColorAsState(if (selected) tone else tone.copy(alpha = 0f), label = "stamp")
    val shape = MaterialTheme.shapes.small

    Box(
        Modifier
            .size(48.dp)
            .selectable(selected, role = Role.RadioButton) {
                haptics.performHapticFeedback(HapticFeedbackType.Confirm)
                onClick()
            },
        contentAlignment = Alignment.Center
    ) {
        Box(
            Modifier
                .size(36.dp)
                .graphicsLayer { scaleX = press.value; scaleY = press.value }
                .background(fill, shape)
                .border(1.dp, if (selected) tone else Neev.colors.inkSoft, shape)
                // Read out with the name and the word, not the letter.
                .clearAndSetSemantics { contentDescription = "$worker, ${option.label}" },
            contentAlignment = Alignment.Center
        ) {
            Text(
                when (option) { Presence.PRESENT -> "P"; Presence.HALF -> "½"; Presence.ABSENT -> "A" },
                style = MaterialTheme.typography.labelLarge,
                color = if (selected) Neev.colors.sheet else Neev.colors.inkSoft
            )
        }
    }
}

/** A line in a ledger: what it was on the left, the figure on the right. Goes on a sheet, see [onSheet]. */
@Composable
fun LedgerRow(
    title: String,
    figure: String,
    modifier: Modifier = Modifier,
    detail: String = "",
    figureColor: Color = Neev.colors.ink,
    titleModifier: Modifier = Modifier,
    tag: Tag? = null,
    leading: (@Composable () -> Unit)? = null,
    onClick: (() -> Unit)? = null
) {
    val words: @Composable (Modifier) -> Unit = {
        Column(it) {
            Text(
                title, titleModifier,
                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                maxLines = 2, overflow = TextOverflow.Ellipsis
            )
            if (detail.isNotBlank()) {
                Text(detail, style = MaterialTheme.typography.bodyMedium, color = Neev.colors.inkSoft)
            }
            if (tag != null) TagLabel(tag, Modifier.padding(top = 4.dp))
        }
    }
    val amount: @Composable (Modifier) -> Unit = {
        Text(figure, it, style = MaterialTheme.typography.bodyLarge.figures, color = figureColor)
    }
    val inset = Modifier.fillMaxWidth().padding(horizontal = SheetMargin, vertical = 14.dp)

    Column(if (onClick != null) modifier.clickable(role = Role.Button, onClick = onClick) else modifier) {
        // At large text sizes the two no longer fit side by side.
        if (LocalDensity.current.fontScale > 1.3f) {
            Row(inset, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                leading?.invoke()
                Column(Modifier.weight(1f)) { words(Modifier); amount(Modifier) }
            }
        } else {
            Row(inset, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                leading?.let { Box(Modifier.align(Alignment.CenterVertically)) { it() } }
                words(Modifier.weight(1f).alignByBaseline())
                amount(Modifier.alignByBaseline())
            }
        }
    }
}
