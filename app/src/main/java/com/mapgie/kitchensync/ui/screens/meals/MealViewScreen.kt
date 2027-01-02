package com.mapgie.kitchensync.ui.screens.meals

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.mapgie.kitchensync.data.model.Meal
import com.mapgie.kitchensync.data.model.PlannerData
import com.mapgie.kitchensync.engine.MealPlan
import com.mapgie.kitchensync.engine.PlanBar
import com.mapgie.kitchensync.engine.planMeal
import com.mapgie.kitchensync.engine.portion
import com.mapgie.kitchensync.ui.components.AppCard
import com.mapgie.kitchensync.ui.components.FavouriteButton
import com.mapgie.kitchensync.ui.components.LastCookedLine
import com.mapgie.kitchensync.ui.components.LocalShowMealtimes
import com.mapgie.kitchensync.ui.components.MakeAgain
import com.mapgie.kitchensync.ui.components.PinnedTitlePage
import com.mapgie.kitchensync.ui.components.Section
import com.mapgie.kitchensync.ui.components.SoftText
import com.mapgie.kitchensync.ui.components.rememberMakeAgain
import com.mapgie.kitchensync.ui.planner.LastCooked
import com.mapgie.kitchensync.ui.planner.PlannerViewModel
import com.mapgie.kitchensync.ui.planner.day
import com.mapgie.kitchensync.ui.planner.dayText
import com.mapgie.kitchensync.ui.planner.isPast
import com.mapgie.kitchensync.ui.planner.otherPartText
import com.mapgie.kitchensync.ui.planner.serveText
import com.mapgie.kitchensync.ui.planner.sizeText
import com.mapgie.kitchensync.ui.screens.cook.PlanChart
import com.mapgie.kitchensync.ui.theme.Dimens
import com.mapgie.kitchensync.ui.theme.LocalChartColors
import java.time.LocalDate

/** A meal to look at: when it was or will be, its foods, Timeline and steps. To change those, there's Edit. */
@Composable
fun MealViewScreen(data: PlannerData, viewModel: PlannerViewModel, onClose: () -> Unit, onEdit: () -> Unit, onCook: () -> Unit) {
    val meal = data.meals.find { it.id == viewModel.viewingId }
    if (meal == null) {
        // Deleted on the other phone, or the app was closed for a while
        LaunchedEffect(Unit) { onClose() }
        return
    }
    val today = LocalDate.now()
    val plan = remember(meal, data.foods, data.settings) { planMeal(meal, data.foods.associateBy { it.id }, data.settings) }
    val lastCooked = remember(meal, data.meals, today) { LastCooked(data.meals, today).meal(meal) }
    val makeAgain = rememberMakeAgain(meal)
    Column(Modifier.fillMaxSize()) {
        PinnedTitlePage(
            meal.name, Modifier.weight(1f),
            action = {
                Row {
                    FavouriteButton(meal.name, meal.favourite, { viewModel.setFavouriteMeal(meal.id, it) })
                    IconButton({ viewModel.editMeal(meal); onEdit() }) { Icon(Icons.Outlined.Edit, contentDescription = "Edit ${meal.name}") }
                }
            },
        ) {
            Column(Modifier.padding(Dimens.page), Arrangement.spacedBy(Dimens.section)) {
                Column(verticalArrangement = Arrangement.spacedBy(Dimens.line)) {
                    Text("${dayText(meal.day(), today)}, serve at ${if (LocalShowMealtimes.current) serveText(meal) else meal.serve}".takeIf { meal.finishedIn == null } ?: dayText(meal.day(), today), style = MaterialTheme.typography.titleMedium)
                    sizeText(meal, data.settings.kitchen, today).ifEmpty { null }?.let { Text(it) }
                    otherPartText(meal, data.meals, today).ifEmpty { null }?.let { Text("$it.") }
                    LastCookedLine(lastCooked, today)
                }
                if (meal.isPast(today) && !meal.ticks.containsValue(true)) DidYouCookIt(meal.cooked) { viewModel.setCooked(meal.id, it) }
                Foods(data, meal)
                Timeline(plan)
                Steps(meal, plan)
            }
        }
        Surface(color = MaterialTheme.colorScheme.surfaceContainer) {
            Column(Modifier.fillMaxWidth().padding(horizontal = Dimens.page, vertical = Dimens.related)) {
                MakeAgain(makeAgain, meal, today, { day, serve -> viewModel.makeAgain(meal, day, serve); if (day == today) onCook() })
                if (!makeAgain.choosing) Buttons(meal.isPast(today), onCook = { viewModel.cookingId = meal.id; onCook() }, makeAgain::open, onClose)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Buttons(past: Boolean, onCook: () -> Unit, onMakeAgain: () -> Unit, onClose: () -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(Dimens.related)) {
        if (past) {
            Button(onMakeAgain) { Text("Make again…") }
        } else {
            Button(onCook) { Text("Cook") }
            TextButton(onMakeAgain) { Text("Make again…") }
        }
        TextButton(onClose) { Text("Close") }
    }
}

/** For a past meal with no ticks, as it may have been cooked without the app, or not at all. */
@Composable
private fun DidYouCookIt(cooked: Boolean, onChange: (Boolean) -> Unit) {
    AppCard {
        Column(Modifier.fillMaxWidth().padding(Dimens.card), Arrangement.spacedBy(Dimens.related)) {
            Column(Modifier.semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }) {
                Text(if (cooked) "You cooked this" else "Did you cook this?", style = MaterialTheme.typography.titleMedium)
                SoftText(if (cooked) "It counts for “Last cooked”." else "No steps were ticked, so it doesn’t count for “Last cooked” yet.")
            }
            if (cooked) TextButton({ onChange(false) }) { Text("Undo") } else OutlinedButton({ onChange(true) }) { Text("Yes, I cooked it") }
        }
    }
}

@Composable
private fun Foods(data: PlannerData, meal: Meal) {
    val foods = meal.items.mapNotNull { item -> data.foods.find { it.id == item.food } }
    if (foods.isEmpty()) return
    Section("Foods") {
        AppCard {
            Column(Modifier.padding(Dimens.card), Arrangement.spacedBy(Dimens.related)) {
                foods.forEach { food ->
                    Column(Modifier.semantics(mergeDescendants = true) {}) {
                        Text(food.name, style = MaterialTheme.typography.titleMedium)
                        portion(food, meal, data.settings.kitchen)?.let { SoftText(it.text) }
                    }
                }
            }
        }
    }
}

/** The same chart as on the Cook screen, with steps at the times they really happened where those are known. */
@Composable
private fun Timeline(plan: MealPlan) {
    if (plan.bars.isEmpty()) return
    var selected by remember(plan) { mutableStateOf<PlanBar?>(null) }
    val colours = LocalChartColors.current
    Section("Timeline") {
        Surface(shape = MaterialTheme.shapes.medium, color = colours.deck, contentColor = colours.onDeck) {
            Column(Modifier.padding(Dimens.related)) { PlanChart(plan, now = null, selected) { selected = it } }
        }
    }
}

@Composable
private fun Steps(meal: Meal, plan: MealPlan) {
    val steps = viewedSteps(meal, plan)
    if (steps.isEmpty()) return
    Section("Steps") {
        steps.forEachIndexed { i, step ->
            if (i > 0) HorizontalDivider()
            Row(Modifier.fillMaxWidth().padding(vertical = Dimens.line).semantics(mergeDescendants = true) {}, Arrangement.spacedBy(12.dp)) {
                Text(step.time ?: "Before", Modifier.widthIn(min = 52.dp), style = MaterialTheme.typography.titleMedium)
                Column(Modifier.weight(1f)) {
                    Text(step.title, style = MaterialTheme.typography.titleMedium)
                    if (step.detail.isNotEmpty()) SoftText(step.detail)
                }
                step.state?.let { state ->
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Dimens.line)) {
                        if (state == StepState.DONE) Icon(Icons.Default.Check, contentDescription = null, Modifier.size(18.dp))
                        Text(state.text, style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }
    }
}
