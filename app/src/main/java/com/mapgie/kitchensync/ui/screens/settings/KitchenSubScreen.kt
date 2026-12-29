package com.mapgie.kitchensync.ui.screens.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.mapgie.kitchensync.data.model.Kitchen
import com.mapgie.kitchensync.data.model.People
import com.mapgie.kitchensync.data.model.PlannerSettings
import com.mapgie.kitchensync.data.model.RestIn
import com.mapgie.kitchensync.ui.components.ApplianceDraft
import com.mapgie.kitchensync.ui.components.ApplianceList
import com.mapgie.kitchensync.ui.components.FormScreen
import com.mapgie.kitchensync.ui.components.PeopleSteppers
import com.mapgie.kitchensync.ui.components.Picker
import com.mapgie.kitchensync.ui.components.Section
import com.mapgie.kitchensync.ui.components.Segmented
import com.mapgie.kitchensync.ui.components.SmallNumber
import com.mapgie.kitchensync.ui.components.SoftText
import com.mapgie.kitchensync.ui.theme.Dimens

/** [onSave] is also given the place each appliance had before, or null for a new one. */
@Composable
fun KitchenSubScreen(settings: PlannerSettings, onSave: (PlannerSettings, List<Int?>) -> Unit, onBack: () -> Unit) {
    var kitchen by remember { mutableStateOf(settings.kitchen) }
    var appliances by remember { mutableStateOf(kitchen.appliances.mapIndexed { i, it -> ApplianceDraft(it, was = i) }) }
    SettingsSubScreenScaffold("Kitchen", onBack) { padding ->
        Box(Modifier.padding(padding)) {
            FormScreen(
                title = null,
                saveLabel = "Save kitchen",
                problem = null,
                onSave = {
                    val named = appliances.mapIndexed { i, it ->
                        it.appliance.copy(name = it.appliance.name.trim().ifEmpty { "Appliance ${i + 1}" })
                    }
                    onSave(settings.copy(kitchen = kitchen.copy(appliances = named)), appliances.map { it.was })
                    onBack()
                },
                onCancel = onBack,
            ) {
                Section("Household size", help = "Meals are for this many unless you change one.") {
                    Column { PeopleSteppers(kitchen.people ?: People()) { kitchen = kitchen.copy(people = it) } }
                }
                Section("Appliances", help = "The plan shares these out, and warns you when things won’t fit.") {
                    ApplianceList(appliances) { appliances = it }
                }
                Cooking(kitchen) { kitchen = it }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Cooking(kitchen: Kitchen, change: (Kitchen) -> Unit) {
    Section("Oven temperatures on your foods", help = "For an oven of the other kind, the plan changes them by 20°C.") {
        Segmented(listOf(true to "For a fan oven", false to "No fan"), kitchen.fan, { change(kitchen.copy(fan = it)) })
    }
    Section("Everything else") {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(Dimens.section)) {
            SmallNumber("Preheating (min)", kitchen.preheat, 1..60, { change(kitchen.copy(preheat = it)) })
            SmallNumber("Plating (min)", kitchen.plate, 1..30, { change(kitchen.copy(plate = it)) })
        }
        Picker(
            "Show waiting and resting", kitchen.restIn,
            listOf(RestIn.OVEN to "Next to the oven time", RestIn.OWN to "In a box of its own"),
            { change(kitchen.copy(restIn = it)) }, Modifier.fillMaxWidth(),
        )
        SoftText("You can change this for a single meal too.")
    }
}
