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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.mapgie.kitchensync.data.model.Meal
import com.mapgie.kitchensync.data.model.PlannerData
import com.mapgie.kitchensync.engine.planMeal
import com.mapgie.kitchensync.engine.portion
import com.mapgie.kitchensync.ui.components.AppCard
import com.mapgie.kitchensync.ui.components.MakeAgain
import com.mapgie.kitchensync.ui.components.ScreenTitle
import com.mapgie.kitchensync.ui.components.Section
import com.mapgie.kitchensync.ui.components.SoftText
import com.mapgie.kitchensync.ui.planner.PlannerViewModel
import com.mapgie.kitchensync.ui.planner.day
import com.mapgie.kitchensync.ui.planner.dayText
import com.mapgie.kitchensync.ui.planner.extraText
import com.mapgie.kitchensync.ui.planner.isPast
import com.mapgie.kitchensync.ui.planner.serveText
import com.mapgie.kitchensync.ui.planner.sizeText
import com.mapgie.kitchensync.ui.theme.Dimens
import java.time.LocalDate

/** A meal to look at: when it was or will be, its foods and its steps. Nothing about it can be changed here. */
@Composable
fun MealViewScreen(data: PlannerData, viewModel: PlannerViewModel, onClose: () -> Unit, onCook: () -> Unit) {
    val meal = data.meals.find { it.id == viewModel.viewingId }
    if (meal == null) {
        // Deleted on the other phone, or the app was closed for a while
        LaunchedEffect(Unit) { onClose() }
        return
    }
    val today = LocalDate.now()
    Column(Modifier.fillMaxSize()) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            ScreenTitle(meal.name, underName = false)
            Column(Modifier.padding(Dimens.page), Arrangement.spacedBy(Dimens.section)) {
                Column(verticalArrangement = Arrangement.spacedBy(Dimens.line)) {
                    Text("${dayText(meal.day(), today)}, serve at ${serveText(meal)}", style = MaterialTheme.typography.titleMedium)
                    listOf(sizeText(meal, data.settings.kitchen, today), extraText(meal, today)).filter { it.isNotEmpty() }.forEach { Text(it) }
                }
                Foods(data, meal)
                Steps(data, meal)
            }
        }
        Surface(color = MaterialTheme.colorScheme.surfaceContainer) {
            MakeAgain(
                meal, today,
                onAdd = { day, serve -> viewModel.makeAgain(meal, day, serve); if (day == today) onCook() },
                Modifier.padding(horizontal = Dimens.page, vertical = Dimens.related),
            ) { onMakeAgain -> Buttons(meal.isPast(today), onCook = { viewModel.cookingId = meal.id; onCook() }, onMakeAgain, onClose) }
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

@Composable
private fun Steps(data: PlannerData, meal: Meal) {
    val steps = remember(meal, data.foods, data.settings) {
        viewedSteps(meal, planMeal(meal, data.foods.associateBy { it.id }, data.settings))
    }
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
