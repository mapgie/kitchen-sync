package com.mapgie.kitchensync.ui.screens.meals

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.mapgie.kitchensync.data.model.Meal
import com.mapgie.kitchensync.data.model.PlannerData
import com.mapgie.kitchensync.ui.components.SoftText
import com.mapgie.kitchensync.ui.planner.PlannerViewModel
import com.mapgie.kitchensync.ui.planner.day
import com.mapgie.kitchensync.ui.planner.dayText
import com.mapgie.kitchensync.ui.planner.extraText
import com.mapgie.kitchensync.ui.planner.sizeText
import com.mapgie.kitchensync.ui.theme.LocalChartColors
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale

@Composable
fun MealsScreen(data: PlannerData, viewModel: PlannerViewModel, onEdit: () -> Unit, onCook: () -> Unit) {
    val today = LocalDate.now()
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { ListHeader("Meals", "Plan a meal") { viewModel.newMeal(); onEdit() } }
        viewModel.mealDraft?.let { draft ->
            item { UnsavedCard("a meal", draft.name, onEdit) }
        }
        if (data.meals.isEmpty()) item { SoftText("No meals yet.") }
        items(data.meals, key = { it.id }) { meal ->
            MealCard(
                data, meal, today,
                onCook = { viewModel.cookingId = meal.id; onCook() },
                onEdit = { viewModel.editMeal(meal); onEdit() },
                onAgain = { viewModel.cookAgain(meal); onEdit() },
            )
        }
    }
}

/** A list's title with its "add" button. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ListHeader(title: String, action: String, onAction: () -> Unit) {
    FlowRow(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, itemVerticalAlignment = Alignment.CenterVertically) {
        Text(title, Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineMedium)
        Button(onClick = onAction) { Text(action) }
    }
}

/** Offers to go back to a form that was left without saving. */
@Composable
fun UnsavedCard(what: String, name: String, onOpen: () -> Unit) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), Arrangement.spacedBy(8.dp)) {
            Text("You have $what you haven’t saved: ${name.ifBlank { "not named yet" }}.")
            OutlinedButton(onClick = onOpen) { Text("Carry on") }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MealCard(data: PlannerData, meal: Meal, today: LocalDate, onCook: () -> Unit, onEdit: () -> Unit, onAgain: () -> Unit) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), Arrangement.spacedBy(12.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                DayTile(meal.day(), today)
                Column(Modifier.weight(1f), Arrangement.spacedBy(2.dp)) {
                    Text(meal.name, style = MaterialTheme.typography.titleLarge)
                    Text("${if (meal.day() == today) "Today, serve" else "Serve"} at ${meal.serve}", style = MaterialTheme.typography.bodyMedium)
                    sizeText(meal, data.settings.kitchen, today).ifEmpty { null }?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
                    extraText(meal, today).ifEmpty { null }?.let { Text(it, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold) }
                    SoftText(meal.items.mapNotNull { item -> data.foods.find { it.id == item.food }?.name }.joinToString(", "))
                }
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = onCook) { Text("Cook") }
                OutlinedButton(onClick = onEdit) { Text("Edit") }
                OutlinedButton(onClick = onAgain) { Text("Cook again") }
            }
        }
    }
}

@Composable
private fun DayTile(day: LocalDate?, today: LocalDate) {
    val colours = LocalChartColors.current
    Column(
        Modifier.width(60.dp)
            .background(colours.deck, RoundedCornerShape(14.dp))
            .padding(vertical = 8.dp)
            .clearAndSetSemantics { contentDescription = dayText(day, today) },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (day == null) {
            Text("No date", color = colours.onDeck, style = MaterialTheme.typography.labelMedium)
        } else {
            Text(day.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.UK), color = colours.onDeck, style = MaterialTheme.typography.labelMedium)
            Text("${day.dayOfMonth}", color = colours.accent, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
            Text(day.month.getDisplayName(TextStyle.SHORT, Locale.UK), color = colours.onDeck, style = MaterialTheme.typography.labelMedium)
        }
    }
}
