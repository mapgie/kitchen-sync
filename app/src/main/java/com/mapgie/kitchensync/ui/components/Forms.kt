package com.mapgie.kitchensync.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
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
fun RemovableCard(title: String, onRemove: (() -> Unit)?, content: @Composable ColumnScope.() -> Unit) {
    AppCard {
        Column(Modifier.padding(Dimens.card), verticalArrangement = Arrangement.spacedBy(Dimens.related)) {
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                Text(title, style = MaterialTheme.typography.titleMedium)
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

/** A 24 hour clock, starting at [minuteOfDay]. [extra] adds more buttons beside Cancel. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TimeDialog(
    title: String,
    minuteOfDay: Int,
    onDone: (Int) -> Unit,
    onDismiss: () -> Unit,
    extra: @Composable () -> Unit = {},
) {
    val state = rememberTimePickerState(minuteOfDay / 60, minuteOfDay % 60, is24Hour = true)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title, style = MaterialTheme.typography.titleLarge) },
        text = { TimePicker(state) },
        confirmButton = { Button(onClick = { onDone(state.hour * 60 + state.minute) }) { Text("Save") } },
        dismissButton = {
            Row {
                extra()
                TextButton(onClick = onDismiss) { Text("Cancel") }
            }
        },
    )
}
