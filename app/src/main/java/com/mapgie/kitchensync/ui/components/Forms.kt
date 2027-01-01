package com.mapgie.kitchensync.ui.components

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.mapgie.kitchensync.data.model.People
import com.mapgie.kitchensync.ui.planner.numberText
import com.mapgie.kitchensync.ui.theme.Dimens

/** A titled part of a form or screen. */
@Composable
fun Section(title: String, modifier: Modifier = Modifier, help: String? = null, content: @Composable ColumnScope.() -> Unit) {
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Dimens.related)) {
        Text(title, style = MaterialTheme.typography.titleLarge, modifier = Modifier.semantics { heading() })
        help?.let { SoftText(it) }
        content()
    }
}

/** Quieter text for explanations. */
@Composable
fun SoftText(text: String, modifier: Modifier = Modifier) {
    Text(text, modifier, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

/** One repeated row of a form, such as a cooking step, with a button to remove it unless [onRemove] is null. */
@Composable
fun RemovableCard(title: String, onRemove: (() -> Unit)?, picture: (@Composable () -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) {
    AppCard {
        Column(Modifier.padding(Dimens.card), verticalArrangement = Arrangement.spacedBy(Dimens.related)) {
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                Row(Modifier.weight(1f), Arrangement.spacedBy(Dimens.cardGap), Alignment.CenterVertically) {
                    picture?.invoke()
                    Text(title, style = MaterialTheme.typography.titleMedium)
                }
                onRemove?.let { TextButton(onClick = it) { Text("Remove") } }
            }
            content()
        }
    }
}

@Composable
fun TextInput(
    label: String,
    value: String,
    onChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String = "",
    singleLine: Boolean = true,
    maxLength: Int = 160,
) {
    OutlinedTextField(
        value = value,
        onValueChange = { onChange(it.take(maxLength)) },
        label = { Text(label) },
        placeholder = if (placeholder.isEmpty()) null else ({ Text(placeholder) }),
        singleLine = singleLine,
        minLines = if (singleLine) 1 else 3,
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
        modifier = modifier.fillMaxWidth(),
    )
}

/** A number, or blank. Half-typed text such as "7." is kept while typing. */
@Composable
fun NumberInput(
    label: String,
    value: Double?,
    onChange: (Double?) -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String = "",
    whole: Boolean = false,
) {
    var text by rememberSaveable { mutableStateOf(numberText(value)) }
    // Follow changes from elsewhere, but not our own echo
    LaunchedEffect(value) { if (text.toDoubleOrNull() != value) text = numberText(value) }
    OutlinedTextField(
        value = text,
        onValueChange = { typed ->
            val clean = typed.replace(',', '.').filter { it.isDigit() || it == '.' && !whole }.take(6)
            if (clean.count { it == '.' } <= 1) {
                text = clean
                onChange(clean.toDoubleOrNull())
            }
        },
        label = { Text(label) },
        placeholder = if (placeholder.isEmpty()) null else ({ Text(placeholder) }),
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = if (whole) KeyboardType.Number else KeyboardType.Decimal),
        modifier = modifier,
    )
}

/** A small whole number, changed one at a time. */
@Composable
fun Stepper(label: String, value: Int, range: IntRange, onChange: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(4.dp), Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
        IconButton({ onChange(value - 1) }, enabled = value > range.first) { Icon(Icons.Default.Remove, "$label: one fewer") }
        Text(
            "$value",
            Modifier.widthIn(min = 32.dp).semantics { liveRegion = LiveRegionMode.Polite },
            style = MaterialTheme.typography.titleMedium,
            textAlign = TextAlign.Center,
        )
        IconButton({ onChange(value + 1) }, enabled = value < range.last) { Icon(Icons.Default.Add, "$label: one more") }
    }
}

@Composable
fun PeopleSteppers(people: People, onChange: (People) -> Unit) {
    Stepper("Adults", people.adults, 0..50) { onChange(people.copy(adults = it)) }
    Stepper("Children", people.children, 0..50) { onChange(people.copy(children = it)) }
}

/** A short whole number in a small box after its name, so several can share a row. Out of range is kept in range; blank changes nothing. */
@Composable
fun SmallNumber(label: String, value: Int, range: IntRange, onChange: (Int) -> Unit, modifier: Modifier = Modifier) {
    var text by rememberSaveable { mutableStateOf("$value") }
    LaunchedEffect(value) { if (text.toIntOrNull()?.coerceIn(range) != value && text.isNotEmpty()) text = "$value" }
    Row(modifier.heightIn(min = 48.dp), Arrangement.spacedBy(Dimens.related), Alignment.CenterVertically) {
        // Its name is read out with the box instead
        Text(label, Modifier.weight(1f, fill = false).clearAndSetSemantics {}, style = MaterialTheme.typography.bodyLarge)
        BasicTextField(
            value = text,
            onValueChange = { typed ->
                text = typed.filter(Char::isDigit).take(3)
                text.toIntOrNull()?.let { onChange(it.coerceIn(range)) }
            },
            modifier = Modifier.width(56.dp).semantics { contentDescription = label },
            singleLine = true,
            textStyle = MaterialTheme.typography.bodyLarge.copy(color = LocalContentColor.current, textAlign = TextAlign.Center),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
            decorationBox = { field ->
                Box(
                    Modifier.heightIn(min = 44.dp).border(1.dp, MaterialTheme.colorScheme.outline, MaterialTheme.shapes.extraSmall),
                    Alignment.Center,
                ) { field() }
            },
        )
    }
}

/** Pick one of [options], each a value and its name. [onAddNew] adds an "Add new" row at the end. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun <T> Picker(
    label: String,
    value: T,
    options: List<Pair<T, String>>,
    onChange: (T) -> Unit,
    modifier: Modifier = Modifier,
    onAddNew: (() -> Unit)? = null,
) {
    var open by remember { mutableStateOf(false) }
    ExposedDropdownMenuBox(open, { open = it }, modifier) {
        OutlinedTextField(
            value = options.find { it.first == value }?.second ?: "Choose…",
            onValueChange = {},
            readOnly = true,
            singleLine = true,
            label = { Text(label) },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(open) },
            modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable).fillMaxWidth(),
        )
        ExposedDropdownMenu(open, { open = false }) {
            options.forEach { (option, name) ->
                DropdownMenuItem(text = { Text(name) }, onClick = { open = false; onChange(option) })
            }
            onAddNew?.let {
                DropdownMenuItem(text = { Text("Add new…") }, onClick = { open = false; it() })
            }
        }
    }
}

/** A checkbox whose whole row can be tapped. */
@Composable
fun CheckRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .toggleable(checked, role = Role.Checkbox, onValueChange = onChange),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(checked, onCheckedChange = null)
        Text(label, style = MaterialTheme.typography.bodyLarge)
    }
}

/** A button that asks before doing something that can't be undone. */
@Composable
fun ConfirmButton(label: String, question: String, onConfirm: () -> Unit, modifier: Modifier = Modifier) {
    var asking by rememberSaveable { mutableStateOf(false) }
    TextButton(onClick = { asking = true }, modifier) { Text(label) }
    if (asking) {
        AlertDialog(
            onDismissRequest = { asking = false },
            text = { Text(question) },
            confirmButton = {
                TextButton(onClick = { asking = false; onConfirm() }) {
                    Text(label, color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton(onClick = { asking = false }) { Text("No") } },
        )
    }
}

/** Asks for one short piece of text, such as a new name. */
@Composable
fun NameDialog(title: String, onDone: (String) -> Unit, onDismiss: () -> Unit, initial: String = "", action: String = "Add") {
    var name by rememberSaveable { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { TextInput("Name", name, { name = it }, maxLength = 40) },
        confirmButton = {
            Button(onClick = { onDone(name.trim()) }, enabled = name.isNotBlank()) { Text(action) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

/**
 * Enter a time in place, starting at [minuteOfDay]. It scrolls into view as it opens.
 * [extra] adds more buttons between Save and Cancel.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TimeEntry(
    label: String,
    minuteOfDay: Int,
    onSave: (Int) -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
    extra: @Composable () -> Unit = {},
) {
    var time by rememberSaveable { mutableIntStateOf(minuteOfDay) }
    val intoView = remember { BringIntoViewRequester() }
    LaunchedEffect(Unit) { intoView.bringIntoView() }
    Surface(modifier.fillMaxWidth().bringIntoViewRequester(intoView), shape = RoundedCornerShape(12.dp)) {
        Column(Modifier.padding(8.dp), Arrangement.spacedBy(8.dp)) {
            Text(label, style = MaterialTheme.typography.bodyLarge)
            TimeDropdowns(time, { time = it })
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { onSave(time) }) { Text("Save") }
                extra()
                TextButton(onClick = onCancel) { Text("Cancel") }
            }
        }
    }
}

/** Hour and minute lists side by side, for entering a time without leaving the page. [small] fits them beside something else. */
@Composable
fun TimeDropdowns(minuteOfDay: Int, onChange: (Int) -> Unit, modifier: Modifier = Modifier, small: Boolean = false) {
    val hour = minuteOfDay / 60
    val minute = minuteOfDay % 60
    Row(modifier, Arrangement.spacedBy(if (small) Dimens.line else Dimens.related), Alignment.CenterVertically) {
        TwoDigitDropdown("Hour", hour, 24, small) { onChange(it * 60 + minute) }
        Text(":", style = if (small) MaterialTheme.typography.bodyLarge else MaterialTheme.typography.titleLarge)
        TwoDigitDropdown("Minutes", minute, 60, small) { onChange(hour * 60 + it) }
    }
}

private val DROPDOWN_ROW = 48.dp

/** A list of 00 up to [count], which opens with [value] in view. */
@Composable
private fun TwoDigitDropdown(label: String, value: Int, count: Int, small: Boolean, onChange: (Int) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val rowHeight = with(LocalDensity.current) { DROPDOWN_ROW.roundToPx() }
    Box {
        OutlinedButton(
            onClick = { open = true },
            modifier = (if (small) Modifier.heightIn(min = 44.dp) else Modifier.width(104.dp).heightIn(min = 56.dp)).semantics { contentDescription = "$label, ${twoDigits(value)}" },
            shape = if (small) MaterialTheme.shapes.extraSmall else MaterialTheme.shapes.small,
            contentPadding = if (small) PaddingValues(start = Dimens.cardGap, end = Dimens.line) else PaddingValues(start = 16.dp, end = 8.dp),
        ) {
            Text(twoDigits(value), if (small) Modifier else Modifier.weight(1f), style = if (small) MaterialTheme.typography.bodyLarge else MaterialTheme.typography.titleLarge)
            Icon(Icons.Default.ArrowDropDown, contentDescription = null)
        }
        DropdownMenu(
            expanded = open,
            onDismissRequest = { open = false },
            modifier = Modifier.width(104.dp).heightIn(max = DROPDOWN_ROW * 6),
            // Two rows above the chosen one, so earlier times are a tap away too
            scrollState = remember(open) { ScrollState((value - 2).coerceAtLeast(0) * rowHeight) },
        ) {
            repeat(count) { option ->
                DropdownMenuItem(
                    text = {
                        Text(
                            twoDigits(option),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = if (option == value) FontWeight.Bold else FontWeight.Normal,
                        )
                    },
                    trailingIcon = if (option == value) ({ Icon(Icons.Default.Check, contentDescription = null) }) else null,
                    onClick = { open = false; onChange(option) },
                    modifier = Modifier.height(DROPDOWN_ROW).semantics { selected = option == value },
                )
            }
        }
    }
}

private fun twoDigits(n: Int) = n.toString().padStart(2, '0')
