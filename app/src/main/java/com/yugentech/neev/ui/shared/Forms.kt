package com.yugentech.neev.ui.shared

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.UnfoldMore
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Text
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.yugentech.neev.logic.asText
import com.yugentech.neev.ui.theme.Neev
import com.yugentech.neev.ui.theme.figures
import java.time.LocalDate
import kotlinx.coroutines.launch

private const val MILLIS_PER_DAY = 86_400_000L
private val numberPattern = Regex("\\d{0,11}(\\.\\d{0,2})?")

/**
 * The bottom sheet every form in the app uses. [onSave] is given a function that slides the sheet
 * away, so a form whose entry is refused can stay open.
 */
@Composable
fun FormSheet(
    title: String,
    canSave: Boolean,
    onSave: (close: () -> Unit) -> Unit,
    onDismiss: () -> Unit,
    onDelete: (() -> Unit)? = null,
    deleteLabel: String = "Delete",
    deleteWarning: String = "This can't be undone.",
    content: @Composable () -> Unit
) {
    var confirming by rememberSaveable { mutableStateOf(false) }
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    // Off while the sheet slides away, so a second tap can't save the entry twice.
    var closing by remember { mutableStateOf(false) }
    val close: () -> Unit = {
        closing = true
        scope.launch { sheet.hide() }.invokeOnCompletion { onDismiss() }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheet,
        shape = RoundedCornerShape(topStart = SheetCorner, topEnd = SheetCorner),
        containerColor = Neev.colors.sheet
    ) {
        Column(
            modifier = Modifier
                .imePadding()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(start = PageMargin, end = PageMargin, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(title, Modifier.padding(bottom = 4.dp), style = MaterialTheme.typography.headlineMedium)
            content()
            Column {
                ActionButton("Save", enabled = canSave && !closing) { onSave(close) }
                if (onDelete != null) {
                    QuietButton(deleteLabel, Modifier.fillMaxWidth(), color = Neev.colors.oxide) { confirming = true }
                }
            }
        }
    }
    if (confirming && onDelete != null) {
        ConfirmDelete(deleteLabel, deleteWarning, onConfirm = { onDelete(); close() }, onDismiss = { confirming = false })
    }
}

/** A rounded field with its label above the value. Its edge takes the section's colour while typing. */
@Composable
private fun Field(
    label: String,
    modifier: Modifier = Modifier,
    focused: Boolean = false,
    labelIsRead: Boolean = true,
    value: @Composable () -> Unit
) {
    val accent = Neev.section.accent
    val edge by animateColorAsState(if (focused) accent else accent.copy(alpha = 0f), label = "edge")
    val shape = MaterialTheme.shapes.medium
    Column(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(Neev.colors.paper)
            .border(2.dp, edge, shape)
            .then(modifier)
            .padding(horizontal = 16.dp, vertical = 10.dp)
    ) {
        Text(
            label,
            modifier = if (labelIsRead) Modifier else Modifier.clearAndSetSemantics {},
            style = MaterialTheme.typography.bodyMedium,
            color = if (focused) accent else Neev.colors.inkSoft
        )
        Box(Modifier.fillMaxWidth().heightIn(min = 32.dp), contentAlignment = Alignment.CenterStart) { value() }
    }
}

@Composable
fun TextInput(
    value: String,
    onChange: (String) -> Unit,
    label: String,
    keyboard: KeyboardType = KeyboardType.Text,
    singleLine: Boolean = true,
    transformation: VisualTransformation = VisualTransformation.None
) {
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    val style = MaterialTheme.typography.bodyLarge
    BasicTextField(
        value = value,
        onValueChange = onChange,
        modifier = Modifier.fillMaxWidth().semantics { contentDescription = label },
        textStyle = (if (keyboard == KeyboardType.Decimal) style.figures else style).copy(color = Neev.colors.ink),
        singleLine = singleLine,
        minLines = if (singleLine) 1 else 3,
        keyboardOptions = KeyboardOptions(
            capitalization = KeyboardCapitalization.Sentences,
            keyboardType = keyboard
        ),
        visualTransformation = transformation,
        interactionSource = source,
        cursorBrush = SolidColor(Neev.section.accent),
        // TalkBack gets the label from the field itself, so the drawn one stays silent.
        decorationBox = { field -> Field(label, focused = focused, labelIsRead = false) { field() } }
    )
}

/** A field for an amount or quantity: digits and one decimal point. */
@Composable
fun NumberInput(value: String, onChange: (String) -> Unit, label: String) {
    TextInput(
        value = value,
        onChange = { text ->
            val number = text.filterNot { it == ',' || it.isWhitespace() }
            if (numberPattern.matches(number)) onChange(number)
        },
        label = label,
        keyboard = KeyboardType.Decimal,
        transformation = IndianGrouping
    )
}

/** Shows 125000 as 1,25,000 while the text itself stays plain. */
private object IndianGrouping : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText {
        val whole = text.text.substringBefore('.').length
        val commas = (1 until whole).filter { val left = whole - it; left >= 3 && (left - 3) % 2 == 0 }
        val shown = buildString {
            text.text.forEachIndexed { index, char ->
                if (index in commas) append(',')
                append(char)
            }
        }
        val mapping = object : OffsetMapping {
            override fun originalToTransformed(offset: Int) = offset + commas.count { it < offset }
            override fun transformedToOriginal(offset: Int) =
                (0..text.length).last { originalToTransformed(it) <= offset }
        }
        return TransformedText(AnnotatedString(shown), mapping)
    }
}

@Composable
private fun TapLine(label: String, text: String, icon: ImageVector, onClick: () -> Unit) {
    Field(label, Modifier.clickable(onClickLabel = "Change", role = Role.Button, onClick = onClick)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(text, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge, maxLines = 1)
            Icon(icon, null, tint = Neev.colors.inkSoft)
        }
    }
}

/** One choice from a list of any length. */
@Composable
fun <T> Picker(title: String, options: List<T>, selected: T?, label: (T) -> String, onSelect: (T) -> Unit) {
    var open by rememberSaveable { mutableStateOf(false) }
    Box {
        TapLine(title, selected?.let(label) ?: "Choose", Icons.Rounded.UnfoldMore) { open = true }
        DropdownMenu(open, onDismissRequest = { open = false }, shape = MaterialTheme.shapes.medium) {
            options.forEach { option ->
                DropdownMenuItem(
                    text = { Text(label(option), style = MaterialTheme.typography.bodyLarge) },
                    onClick = { onSelect(option); open = false }
                )
            }
        }
    }
}

@Composable
fun DateInput(date: LocalDate, label: String, latest: LocalDate? = null, onChange: (LocalDate) -> Unit) {
    var open by rememberSaveable { mutableStateOf(false) }
    TapLine(label, date.asText(), Icons.Rounded.CalendarToday) { open = true }
    if (open) DateDialog(date, latest, onChange) { open = false }
}

/** Steps through days one at a time. Tapping the date opens the calendar. Takes the text colour around it. */
@Composable
fun DayStepper(date: LocalDate, latest: LocalDate, onChange: (LocalDate) -> Unit) {
    var open by rememberSaveable { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = { onChange(date.minusDays(1)) }) {
            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, "Previous day")
        }
        Box(
            Modifier.weight(1f).heightIn(min = 48.dp).clickable(onClickLabel = "Choose a date") { open = true },
            contentAlignment = Alignment.Center
        ) {
            Sliding(date) { day ->
                Text(
                    if (day == latest) "Today, ${day.asText()}" else day.asText(),
                    style = MaterialTheme.typography.titleMedium,
                    textAlign = TextAlign.Center
                )
            }
        }
        IconButton(onClick = { onChange(date.plusDays(1)) }, enabled = date < latest) {
            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, "Next day")
        }
    }
    if (open) DateDialog(date, latest, onChange) { open = false }
}

@Composable
private fun DateDialog(date: LocalDate, latest: LocalDate?, onChange: (LocalDate) -> Unit, onDismiss: () -> Unit) {
    val allowed = remember(latest) {
        object : SelectableDates {
            override fun isSelectableDate(utcTimeMillis: Long) =
                latest == null || utcTimeMillis / MILLIS_PER_DAY <= latest.toEpochDay()
            override fun isSelectableYear(year: Int) = latest == null || year <= latest.year
        }
    }
    val state = rememberDatePickerState(
        initialSelectedDateMillis = date.toEpochDay() * MILLIS_PER_DAY,
        selectableDates = allowed
    )
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            QuietButton("Choose") {
                state.selectedDateMillis?.let { onChange(LocalDate.ofEpochDay(it / MILLIS_PER_DAY)) }
                onDismiss()
            }
        },
        dismissButton = { QuietButton("Cancel", onClick = onDismiss) },
        shape = MaterialTheme.shapes.large
    ) { DatePicker(state) }
}
