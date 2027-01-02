package com.mapgie.kitchensync.ui.screens.meals

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Group
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.mapgie.kitchensync.data.model.Food
import com.mapgie.kitchensync.data.model.Kitchen
import com.mapgie.kitchensync.data.model.Meal
import com.mapgie.kitchensync.data.model.MealItem
import com.mapgie.kitchensync.data.model.MealLabel
import com.mapgie.kitchensync.data.model.MethodKind
import com.mapgie.kitchensync.data.model.People
import com.mapgie.kitchensync.data.model.PlannerData
import com.mapgie.kitchensync.data.model.PrepWhen
import com.mapgie.kitchensync.data.model.RestIn
import com.mapgie.kitchensync.data.model.servedAt
import com.mapgie.kitchensync.engine.portion
import com.mapgie.kitchensync.ui.components.AppCard
import com.mapgie.kitchensync.ui.components.CheckRow
import com.mapgie.kitchensync.ui.components.ConfirmButton
import com.mapgie.kitchensync.ui.components.DayAndTime
import com.mapgie.kitchensync.ui.components.FilledFilterChip
import com.mapgie.kitchensync.ui.components.FoodSummary
import com.mapgie.kitchensync.ui.components.FormScreen
import com.mapgie.kitchensync.ui.components.LocalShowMealtimes
import com.mapgie.kitchensync.ui.components.MealtimeIcon
import com.mapgie.kitchensync.ui.components.NumberInput
import com.mapgie.kitchensync.ui.components.PeopleSteppers
import com.mapgie.kitchensync.ui.components.Picker
import com.mapgie.kitchensync.ui.components.Section
import com.mapgie.kitchensync.ui.components.SoftText
import com.mapgie.kitchensync.ui.components.Stepper
import com.mapgie.kitchensync.ui.components.TextInput
import com.mapgie.kitchensync.ui.components.ToggleChips
import com.mapgie.kitchensync.ui.planner.Course
import com.mapgie.kitchensync.ui.planner.PlannerViewModel
import com.mapgie.kitchensync.ui.planner.day
import com.mapgie.kitchensync.ui.planner.LastCooked
import com.mapgie.kitchensync.ui.planner.foodsToChoose
import java.time.LocalDate
import com.mapgie.kitchensync.ui.planner.kind
import com.mapgie.kitchensync.ui.planner.servingText
import com.mapgie.kitchensync.ui.theme.Dimens
import com.mapgie.kitchensync.ui.theme.LocalChartColors

@Composable
fun MealEditScreen(data: PlannerData, viewModel: PlannerViewModel, onClose: () -> Unit, onSaved: () -> Unit, onNewFood: () -> Unit) {
    val meal = viewModel.mealDraft ?: return
    val change = { edited: Meal -> viewModel.mealDraft = edited }
    var problem by rememberSaveable { mutableStateOf<String?>(null) }
    val kitchen = data.settings.kitchen

    FormScreen(
        title = if (meal.id.isEmpty()) "Plan a meal" else "Change meal",
        saveLabel = "Save and see the plan",
        problem = problem,
        onSave = {
            problem = viewModel.saveMeal()
            if (problem == null) onSaved()
        },
        onCancel = { viewModel.mealDraft = null; onClose() },
        more = {
            if (meal.id.isNotEmpty()) {
                ConfirmButton("Delete", "Delete this meal?", { viewModel.deleteMeal(meal.id); onClose() })
            }
        },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            TextInput("Name", meal.name, { change(meal.copy(name = it)) }, placeholder = "Sunday roast", maxLength = 80)
            DayAndTime(
                meal.day(), meal.serve,
                onDay = { change(meal.copy(date = it?.toString().orEmpty())) },
                onServe = { change(meal.servedAt(it)) },
            )
            if (LocalShowMealtimes.current) LabelRow(meal, change)
            Serving(meal, kitchen, change)
            if (data.settings.mealTags.isNotEmpty()) MealTagsLine(data.settings, meal, change, viewModel)
        }
        Foods(data, meal, change, onNewFood)
        if (kitchen.appliances.size > 1) AppliancesForMeal(kitchen, meal, change)
        Section("Do you want all the prep done in advance?", help = "Waiting, like taking meat out of the fridge, is always timed.") {
            Column(Modifier.selectableGroup()) {
                PrepChoice("Yes, do it before", "You get a checklist to finish before you start.", meal.prep == PrepWhen.BEFORE) {
                    change(meal.copy(prep = PrepWhen.BEFORE))
                }
                PrepChoice("No, do it alongside", "Each job gets its own slot while other things cook.", meal.prep == PrepWhen.ALONGSIDE) {
                    change(meal.copy(prep = PrepWhen.ALONGSIDE))
                }
            }
        }
        Section(
            "Finishing another day",
            help = "On: Cook has a Postpone button, which moves the steps you haven’t done to another day. " +
                "You can turn it on while you’re cooking, and your ticks stay.",
        ) {
            CheckRow("Let me postpone this meal", meal.postpone, { change(meal.copy(postpone = it)) })
        }
        Section(
            "Timers",
            help = "On: a timer set on one phone rings on the other too, and Dismiss stops both. Both phones need to be sharing, " +
                "and to have opened Kitchen Sync since you started cooking. Quick timers only ring on the phone that set them.",
        ) {
            CheckRow("Ring on both phones", meal.ringBoth, { change(meal.copy(ringBoth = it)) })
        }
        Section("Timeline") {
            Picker(
                "Show waiting and resting", meal.restIn,
                listOf(null to "As set in Kitchen", RestIn.OVEN to "Next to the oven time", RestIn.OWN to "In a box of its own"),
                { change(meal.copy(restIn = it)) }, Modifier.fillMaxWidth(),
            )
        }
    }
}

/** Breakfast, lunch and so on. Tapping the chosen one takes it off again. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LabelRow(meal: Meal, change: (Meal) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(Dimens.related)) {
        MealLabel.entries.forEach { label ->
            val on = meal.label == label.id
            FilledFilterChip(on, label.title, { change(meal.copy(label = if (on) "" else label.id)) }) { MealtimeIcon(label, says = null) }
        }
    }
}

/** Who it's for and how many days it lasts, in one line until it's tapped, as most meals use the household size. */
@Composable
private fun Serving(meal: Meal, kitchen: Kitchen, change: (Meal) -> Unit) {
    var open by rememberSaveable { mutableStateOf(false) }
    Column {
        Row(
            Modifier.fillMaxWidth()
                .semantics { role = Role.Button; stateDescription = if (open) "Open" else "Closed" }
                .clickable { open = !open }
                .heightIn(min = 48.dp),
            Arrangement.spacedBy(Dimens.related),
            Alignment.CenterVertically,
        ) {
            Icon(Icons.Default.Group, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(servingText(meal, kitchen), Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
            Icon(if (open) Icons.Default.ExpandLess else Icons.Default.ExpandMore, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (open) {
            PeopleSteppers(meal.people ?: kitchen.people ?: People()) { change(meal.copy(people = it)) }
            Stepper("Days", meal.days, 1..14) { change(meal.copy(days = it)) }
            SoftText("More than 1 day means you’re cooking extra to eat as leftovers.")
        }
    }
}

/** What this one meal can use. */
@Composable
private fun AppliancesForMeal(kitchen: Kitchen, meal: Meal, change: (Meal) -> Unit) {
    val (off, working) = kitchen.appliances.withIndex().partition { it.value.off }
    val all = working.map { it.index }.toSet()
    Section("Appliances for this meal", help = "Take one off to plan this meal without it. Other meals aren’t affected.") {
        ToggleChips(working.map { it.index to it.value.name }, all - meal.leaveOut, { on -> change(meal.copy(leaveOut = all - on)) })
        if (off.isNotEmpty()) SoftText("Out of use in Settings, Kitchen: ${off.joinToString(", ") { it.value.name }}.")
    }
}

@Composable
private fun PrepChoice(label: String, help: String, chosen: Boolean, onChoose: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp).selectable(chosen, role = Role.RadioButton, onClick = onChoose).padding(vertical = 6.dp),
        Arrangement.spacedBy(12.dp),
        Alignment.CenterVertically,
    ) {
        RadioButton(chosen, onClick = null)
        Column {
            Text(label, style = MaterialTheme.typography.bodyLarge)
            SoftText(help)
        }
    }
}

@Composable
private fun Foods(data: PlannerData, meal: Meal, change: (Meal) -> Unit, onNewFood: () -> Unit) {
    val colours = LocalChartColors.current
    var query by rememberSaveable { mutableStateOf("") }
    val today = LocalDate.now()
    val lastCooked = remember(data.meals, today) { LastCooked(data.meals, today) }
    val chosen = meal.items.mapNotNull { item -> data.foods.find { it.id == item.food }?.name }
    Section("What are you cooking?") {
        TextInput("Find a food", query, { query = it }, placeholder = "Name or tag")
        Column(
            Modifier.fillMaxWidth().background(colours.deck, MaterialTheme.shapes.medium).padding(Dimens.card)
                .semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
        ) {
            if (chosen.isEmpty()) {
                Text("Nothing chosen yet.", color = colours.onDeck)
            } else {
                Text("${chosen.size} chosen", color = colours.accent, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text(chosen.joinToString(", "), color = colours.onDeck)
            }
        }
        val found = foodsToChoose(data, query)
        if (found.isEmpty()) SoftText("No foods match that.")
        Course.entries.forEach { course ->
            val foods = found[course] ?: return@forEach
            Text(course.title, Modifier.padding(top = 8.dp).semantics { heading() }, style = MaterialTheme.typography.titleSmall)
            AppCard {
                foods.forEachIndexed { i, food ->
                    if (i > 0) HorizontalDivider()
                    FoodChoice(food, data, meal, lastCooked.food(food.id), change)
                }
            }
        }
        OutlinedButton(onClick = onNewFood) { Text("Add a food that isn’t here") }
    }
}

@Composable
private fun FoodChoice(food: Food, data: PlannerData, meal: Meal, lastCooked: LocalDate?, change: (Meal) -> Unit) {
    val item = meal.items.find { it.food == food.id }
    val kitchen = data.settings.kitchen
    fun edit(edited: MealItem) = change(meal.copy(items = meal.items.map { if (it.food == food.id) edited else it }))
    val highlight = if (item != null) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainer
    Column(Modifier.fillMaxWidth().background(highlight)) {
        Row(
            Modifier.fillMaxWidth()
                .toggleable(item != null, role = Role.Checkbox) { on ->
                    change(meal.copy(items = if (on) meal.items + MealItem(food.id) else meal.items.filter { it.food != food.id }))
                }
                .padding(16.dp),
            Arrangement.spacedBy(14.dp),
        ) {
            Checkbox(item != null, onCheckedChange = null)
            FoodSummary(food, data.settings, Modifier.weight(1f), lastCooked)
        }
        if (item != null) {
            Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp), Arrangement.spacedBy(8.dp)) {
                portion(food, meal, kitchen)?.let { Text("Use ${it.text}", fontWeight = FontWeight.Bold) }
                if (food.cook.any { it.per100 }) {
                    NumberInput("Weight (g)", item.weight ?: food.weight, { edit(item.copy(weight = it)) }, Modifier.fillMaxWidth(), whole = true)
                }
                if (food.prep.any { !it.wait }) {
                    Picker(
                        "Prep", item.prep,
                        listOf(null to "As the meal", PrepWhen.BEFORE to "Do before", PrepWhen.ALONGSIDE to "Do alongside"),
                        { edit(item.copy(prep = it)) }, Modifier.fillMaxWidth(),
                    )
                }
                if (kitchen.appliances.count { it.bakes } > 1 && food.cook.any { it.kind(data.settings) == MethodKind.OVEN }) {
                    Picker(
                        "Oven", item.oven,
                        listOf<Pair<Int?, String>>(null to "Automatic") + kitchen.appliances.mapIndexed { i, oven -> i + 1 to oven.name }
                            // An oven chosen before it went out of use still shows, and the plan says where the food goes instead
                            .filter { (n, _) -> n == item.oven || kitchen.appliances[n - 1].let { it.bakes && !it.off } && n - 1 !in meal.leaveOut },
                        { edit(item.copy(oven = it)) }, Modifier.fillMaxWidth(),
                    )
                }
            }
        }
    }
}
