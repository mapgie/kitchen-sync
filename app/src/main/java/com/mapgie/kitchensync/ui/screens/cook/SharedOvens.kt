package com.mapgie.kitchensync.ui.screens.cook

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.mapgie.kitchensync.engine.SharedOven
import com.mapgie.kitchensync.engine.SharedTemp
import com.mapgie.kitchensync.engine.listText
import com.mapgie.kitchensync.engine.upperFirst
import com.mapgie.kitchensync.ui.theme.Dimens

/** Asks what to set an oven to when its foods want different temperatures. The hottest is picked to begin with. */
@Composable
internal fun OvenQuestion(shared: SharedOven, onChoose: (Double) -> Unit, modifier: Modifier = Modifier) {
    var picked by rememberSaveable(shared.key) { mutableStateOf(shared.using.temp) }
    val option = shared.options.find { it.temp == picked } ?: shared.using
    Column(modifier, Arrangement.spacedBy(Dimens.cardGap)) {
        Column(verticalArrangement = Arrangement.spacedBy(Dimens.line)) {
            Text("How hot should ${shared.oven} be?", Modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge)
            Text("${listText(shared.foods)} share it, but want different temperatures.", style = MaterialTheme.typography.bodyMedium)
        }
        Column(Modifier.selectableGroup(), Arrangement.spacedBy(Dimens.related)) {
            shared.options.forEachIndexed { i, it -> TempChoice(it, suggested = i == 0, chosen = it == option) { picked = it.temp } }
        }
        Button({ onChoose(option.temp) }) { Text("Use ${option.text}") }
    }
}

@Composable
private fun TempChoice(option: SharedTemp, suggested: Boolean, chosen: Boolean, onChoose: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        Modifier.fillMaxWidth().selectable(chosen, role = Role.RadioButton, onClick = onChoose),
        shape = MaterialTheme.shapes.medium,
        color = if (chosen) scheme.primaryContainer else scheme.surface,
        contentColor = if (chosen) scheme.onPrimaryContainer else scheme.onSurface,
        border = BorderStroke(1.dp, if (chosen) scheme.primary else scheme.outline),
    ) {
        Row(Modifier.heightIn(min = 48.dp).padding(Dimens.cardGap), Arrangement.spacedBy(Dimens.related)) {
            Column(Modifier.weight(1f), Arrangement.spacedBy(Dimens.line)) {
                Text(if (suggested) "${option.text} (suggested)" else option.text, style = MaterialTheme.typography.titleMedium)
                Text("Right for ${listText(option.suits)}.", style = MaterialTheme.typography.bodyMedium)
                option.changes.forEach { Text(it, style = MaterialTheme.typography.bodyMedium) }
            }
            if (chosen) Icon(Icons.Default.Check, contentDescription = null, Modifier.size(24.dp))
        }
    }
}

/** What a shared oven was set to and what that changed. It can be chosen again until the oven is on. */
@Composable
internal fun OvenAnswer(shared: SharedOven, onChoose: (Double) -> Unit) {
    var changing by rememberSaveable(shared.key, shared.started) { mutableStateOf(false) }
    if (changing) {
        OvenQuestion(shared, { onChoose(it); changing = false })
        return
    }
    Text("${shared.oven.upperFirst()} is shared, at ${shared.using.text}", Modifier.semantics { liveRegion = LiveRegionMode.Polite }, style = MaterialTheme.typography.titleMedium)
    shared.using.changes.forEach { Text(it, style = MaterialTheme.typography.bodyMedium) }
    if (!shared.started) TextButton({ changing = true }, Modifier.semantics { contentDescription = "Change the temperature of ${shared.oven}" }) { Text("Change") }
}
