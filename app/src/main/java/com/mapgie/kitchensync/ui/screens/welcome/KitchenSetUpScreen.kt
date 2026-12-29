package com.mapgie.kitchensync.ui.screens.welcome

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.mapgie.kitchensync.data.model.People
import com.mapgie.kitchensync.data.model.PlannerData
import com.mapgie.kitchensync.data.model.PlannerSettings
import com.mapgie.kitchensync.ui.components.ApplianceDraft
import com.mapgie.kitchensync.ui.components.ApplianceList
import com.mapgie.kitchensync.ui.components.FormScreen
import com.mapgie.kitchensync.ui.components.PeopleSteppers
import com.mapgie.kitchensync.ui.components.Section
import com.mapgie.kitchensync.ui.components.SoftText
import com.mapgie.kitchensync.ui.components.named
import com.mapgie.kitchensync.ui.planner.isSetUp
import com.mapgie.kitchensync.ui.planner.toSetUp
import com.mapgie.kitchensync.ui.planner.withTemperaturesFor

/** The parts of Settings > Kitchen that a first meal needs. [onSave] is given what [PlannerViewModel.saveKitchen] takes. */
@Composable
fun KitchenSetUpScreen(
    data: PlannerData,
    onSave: (PlannerSettings, List<Int?>) -> Unit,
    cancelLabel: String,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val saved = data.settings.kitchen
    var kitchen by remember { mutableStateOf(saved.toSetUp()) }
    var appliances by remember {
        // The appliances to start with stand for the ones of the same name a new kitchen has, so a meal pointing at one still does
        mutableStateOf(
            kitchen.appliances.mapIndexed { i, it -> ApplianceDraft(it, was = if (saved.isSetUp) i else saved.appliances.indexOf(it).takeIf { at -> at >= 0 }) },
        )
    }
    Box(modifier) {
        FormScreen(
            title = "What’s in your kitchen?",
            intro = "Add what you cook with, and leave out the rest.",
            saveLabel = "Save kitchen",
            problem = null,
            onSave = {
                val done = kitchen.copy(appliances = appliances.named()).withTemperaturesFor(data)
                onSave(data.settings.copy(kitchen = done), appliances.map { it.was })
            },
            onCancel = onCancel,
            cancelLabel = cancelLabel,
        ) {
            Section("Appliances", help = "Tap one to change it or remove it.") {
                ApplianceList(appliances) { appliances = it }
            }
            Section("Household size", help = "Meals are for this many unless you change one.") {
                Column { PeopleSteppers(kitchen.people ?: People()) { kitchen = kitchen.copy(people = it) } }
            }
            SoftText("You can change all of this later in Settings.")
        }
    }
}
