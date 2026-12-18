package com.yugentech.neev.ui.shared

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.yugentech.neev.ui.theme.Neev
import com.yugentech.neev.ui.theme.Section

/** The space between the content and the edge of the screen. */
val PageMargin = 20.dp

/** The space between a block or sheet and the edge of the screen. */
val BlockMargin = 12.dp

val SheetCorner = 28.dp

/** The space between a sheet's edge and what is written on it. */
val SheetMargin = 16.dp

@Composable
fun AppBar(
    title: String,
    onBack: (() -> Unit)? = null,
    titleModifier: Modifier = Modifier,
    actions: @Composable RowScope.() -> Unit = {}
) {
    TopAppBar(
        title = { Text(title, titleModifier, style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        navigationIcon = {
            if (onBack != null) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.padding(start = 8.dp, end = 4.dp),
                    colors = IconButtonDefaults.iconButtonColors(containerColor = Neev.colors.sheet)
                ) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back") }
            }
        },
        actions = actions,
        colors = TopAppBarDefaults.topAppBarColors(
            containerColor = Neev.colors.paper,
            scrolledContainerColor = Neev.colors.paper
        )
    )
}

/** An action in the bar at the top. */
@Composable
fun BarButton(text: String, enabled: Boolean = true, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        modifier = Modifier.padding(end = 8.dp),
        enabled = enabled,
        colors = ButtonDefaults.buttonColors(Neev.colors.sheet, Neev.colors.ink, Neev.colors.sheet, Neev.colors.inkSoft)
    ) { Text(text) }
}

/** A heading with an optional action beside it. */
@Composable
fun SectionHeader(title: String, action: String? = null, enabled: Boolean = true, onAction: () -> Unit = {}) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .padding(start = PageMargin, end = BlockMargin, top = 20.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            title,
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.weight(1f).semantics { heading() }
        )
        if (action != null) {
            Button(
                onClick = onAction,
                enabled = enabled,
                colors = ButtonDefaults.buttonColors(Neev.section.fill, Neev.section.onFill)
            ) { Text(action) }
        }
    }
}

@Composable
fun EmptyNote(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.bodyLarge,
        color = Neev.colors.inkSoft,
        modifier = Modifier.onSheet().fillMaxWidth().padding(SheetMargin)
    )
}

@Composable
fun ActionButton(text: String, modifier: Modifier = Modifier, enabled: Boolean = true, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        modifier = modifier.fillMaxWidth().heightIn(min = 58.dp),
        enabled = enabled,
        colors = ButtonDefaults.buttonColors(Neev.section.fill, Neev.section.onFill)
    ) { Text(text, style = MaterialTheme.typography.titleSmall) }
}

@Composable
fun QuietButton(
    text: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    color: Color = Neev.section.accent,
    onClick: () -> Unit
) {
    TextButton(
        onClick = onClick,
        modifier = modifier,
        enabled = enabled,
        colors = ButtonDefaults.textButtonColors(contentColor = color)
    ) { Text(text) }
}

/** A short row of options with one chosen. [edge] is inside the scroll, so options slide to the screen edge. */
@Composable
fun <T> Choices(
    options: List<T>,
    selected: T,
    label: (T) -> String,
    edge: Dp = 0.dp,
    onSelect: (T) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = edge)
            .selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        options.forEach { option ->
            val chosen = option == selected
            val fill by animateColorAsState(if (chosen) Neev.section.fill else Neev.colors.rule, label = "choice")
            Box(
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .selectable(chosen, role = Role.RadioButton) { onSelect(option) }
                    .padding(vertical = 5.dp)
                    .clip(CircleShape)
                    .background(fill)
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    label(option),
                    style = MaterialTheme.typography.labelLarge,
                    color = if (chosen) Neev.section.onFill else Neev.colors.ink
                )
            }
        }
    }
}

/** The bottom tabs, on a pill. A solid block in the section's colour slides to the open one. */
@Composable
fun <T> BottomTabs(
    tabs: List<T>,
    selected: T,
    label: (T) -> String,
    icon: (T) -> ImageVector,
    section: (T) -> Section,
    onSelect: (T) -> Unit
) {
    val position by animateFloatAsState(
        tabs.indexOf(selected).toFloat(),
        spring(dampingRatio = 0.8f, stiffness = Spring.StiffnessMediumLow),
        label = "tab"
    )
    val colors = Neev.colors
    val mark by animateColorAsState(section(selected).fill, label = "mark")
    Row(
        Modifier
            .fillMaxWidth()
            .background(colors.paper)
            .navigationBarsPadding()
            .padding(horizontal = BlockMargin, vertical = 8.dp)
            .clip(CircleShape)
            .background(colors.sheet)
            .padding(5.dp)
            .drawBehind {
                val slot = size.width / tabs.size
                drawRoundRect(mark, Offset(slot * position, 0f), Size(slot, size.height), CornerRadius(size.height / 2))
            }
            .selectableGroup()
    ) {
        tabs.forEach { tab ->
            val chosen = tab == selected
            val tint by animateColorAsState(if (chosen) section(tab).onFill else colors.inkSoft, label = "tint")
            Column(
                Modifier
                    .weight(1f)
                    .heightIn(min = 62.dp)
                    .clip(CircleShape)
                    .selectable(chosen, role = Role.Tab) { onSelect(tab) }
                    .padding(horizontal = 4.dp, vertical = 9.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Icon(icon(tab), null, Modifier.size(22.dp), tint = tint)
                Text(
                    label(tab), style = MaterialTheme.typography.labelMedium, color = tint,
                    maxLines = 1, overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
fun ConfirmDelete(
    action: String,
    warning: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    dismissLabel: String = "Cancel"
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("$action?") },
        text = { Text(warning) },
        confirmButton = { QuietButton(action, color = Neev.colors.oxide) { onDismiss(); onConfirm() } },
        dismissButton = { QuietButton(dismissLabel, onClick = onDismiss) },
        shape = MaterialTheme.shapes.large
    )
}

/** Opens the dialler with the number filled in. Nothing is called until the user taps call. */
fun Context.dial(phone: String) {
    try {
        startActivity(Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", phone, null)))
    } catch (_: ActivityNotFoundException) {
        // A tablet without a dialler has nothing to open.
    }
}
