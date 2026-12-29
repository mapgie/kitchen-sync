package com.mapgie.kitchensync.ui.screens.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.mapgie.kitchensync.data.model.Kitchen
import com.mapgie.kitchensync.data.model.Oven
import com.mapgie.kitchensync.data.model.PlannerSettings
import com.mapgie.kitchensync.data.model.RestIn
import com.mapgie.kitchensync.ui.components.CheckRow
import com.mapgie.kitchensync.ui.components.FormScreen
import com.mapgie.kitchensync.ui.components.NumberInput
import com.mapgie.kitchensync.ui.components.Picker
import com.mapgie.kitchensync.ui.components.RemovableCard
import com.mapgie.kitchensync.ui.components.Section
import com.mapgie.kitchensync.ui.components.SoftText
import com.mapgie.kitchensync.ui.components.TextInput

/** Without the oven at [index], keeping the grill and microwave in the ovens they were in. */
internal fun Kitchen.withoutOven(index: Int) = copy(
    ovens = ovens.filterIndexed { i, _ -> i != index },
    grillInOven = grillInOven.without(index),
    microwaveInOven = microwaveInOven.without(index),
)

private fun Int?.without(index: Int) = this?.let { if (it == index) null else if (it > index) it - 1 else it }

@Composable
fun KitchenSubScreen(settings: PlannerSettings, onSave: (PlannerSettings) -> Unit, onBack: () -> Unit) {
    var kitchen by remember { mutableStateOf(settings.kitchen) }
    SettingsSubScreenScaffold("Kitchen", onBack) { padding ->
        Box(Modifier.padding(padding)) {
            FormScreen(
                title = null,
                saveLabel = "Save kitchen",
                problem = null,
                onSave = {
                    val ovens = kitchen.ovens.mapIndexed { i, oven -> oven.copy(name = oven.name.trim().ifEmpty { "Oven ${i + 1}" }) }
                    onSave(settings.copy(kitchen = kitchen.copy(ovens = ovens)))
                    onBack()
                },
                onCancel = onBack,
            ) {
                SoftText("The plan uses this to share out the ovens and warn you when things won’t fit.")
                Ovens(kitchen) { kitchen = it }
                Everything(kitchen) { kitchen = it }
            }
        }
    }
}

@Composable
private fun Ovens(kitchen: Kitchen, change: (Kitchen) -> Unit) {
    Section("Ovens") {
        kitchen.ovens.forEachIndexed { i, oven ->
            fun edit(edited: Oven) = change(kitchen.copy(ovens = kitchen.ovens.mapIndexed { n, old -> if (n == i) edited else old }))
            RemovableCard("Oven ${i + 1}", if (kitchen.ovens.size > 1) ({ change(kitchen.withoutOven(i)) }) else null) {
                TextInput("Name", oven.name, { edit(oven.copy(name = it)) }, maxLength = 30)
                NumberInput("Trays it holds", oven.trays.toDouble(), { n -> n?.let { edit(oven.copy(trays = it.toInt().coerceIn(1, 8))) } }, Modifier.fillMaxWidth(), whole = true)
                if (kitchen.ovens.size > 1) {
                    CheckRow("Use this oven last", oven.last, { edit(oven.copy(last = it)) })
                    if (oven.last) {
                        SoftText("For when the other ovens are full or at the wrong temperature. Food that rests, such as a roast, stays in the others.")
                    }
                }
            }
        }
        OutlinedButton(onClick = { change(kitchen.copy(ovens = kitchen.ovens + Oven("Oven ${kitchen.ovens.size + 1}"))) }) { Text("Add an oven") }
        CheckRow("Temperatures are for a fan oven", kitchen.fan, { change(kitchen.copy(fan = it)) })
    }
}

@Composable
private fun Everything(kitchen: Kitchen, change: (Kitchen) -> Unit) {
    Section("Everything else") {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            NumberInput("Hob rings", kitchen.rings.toDouble(), { n -> n?.let { change(kitchen.copy(rings = it.toInt().coerceIn(1, 8))) } }, Modifier.weight(1f), whole = true)
            NumberInput("Preheating (min)", kitchen.preheat.toDouble(), { n -> n?.let { change(kitchen.copy(preheat = it.toInt().coerceIn(1, 60))) } }, Modifier.weight(1f), whole = true)
        }
        NumberInput("People you usually cook for", kitchen.people?.toDouble(), { n -> change(kitchen.copy(people = n?.toInt()?.takeIf { it > 0 }?.coerceAtMost(50))) }, Modifier.fillMaxWidth(), whole = true)
        NumberInput("Slicing and plating (min)", kitchen.plate.toDouble(), { n -> n?.let { change(kitchen.copy(plate = it.toInt().coerceIn(1, 30))) } }, Modifier.fillMaxWidth(), whole = true)
        val places = listOf<Pair<Int?, String>>(null to "Separate") + kitchen.ovens.mapIndexed { i, oven -> i to "Inside ${oven.name}" }
        Picker("Grill", kitchen.grillInOven, places, { change(kitchen.copy(grillInOven = it)) }, Modifier.fillMaxWidth())
        Picker("Microwave", kitchen.microwaveInOven, places, { change(kitchen.copy(microwaveInOven = it)) }, Modifier.fillMaxWidth())
        if (kitchen.grillInOven != null || kitchen.microwaveInOven != null) {
            SoftText("The plan uses a combination oven for one thing at a time: oven, grill or microwave.")
        }
        Picker(
            "Show waiting and resting", kitchen.restIn,
            listOf(RestIn.OVEN to "Next to the oven time", RestIn.OWN to "In a box of its own"),
            { change(kitchen.copy(restIn = it)) }, Modifier.fillMaxWidth(),
        )
        SoftText("You can change this for a single meal too.")
    }
}
