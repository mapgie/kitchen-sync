package com.mapgie.kitchensync.ui.screens.meals

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.mapgie.kitchensync.data.model.Meal
import com.mapgie.kitchensync.data.model.PlannerData
import com.mapgie.kitchensync.ui.components.AppCard
import com.mapgie.kitchensync.ui.components.FavouriteButton
import com.mapgie.kitchensync.ui.components.FavouritesChip
import com.mapgie.kitchensync.ui.components.ScreenTitle
import com.mapgie.kitchensync.ui.components.SoftText
import com.mapgie.kitchensync.ui.components.UnsavedCard
import com.mapgie.kitchensync.ui.planner.PlannerViewModel
import com.mapgie.kitchensync.ui.planner.day
import com.mapgie.kitchensync.ui.planner.dayText
import com.mapgie.kitchensync.ui.planner.extraText
import com.mapgie.kitchensync.ui.planner.sizeText
import com.mapgie.kitchensync.ui.theme.Dimens
import com.mapgie.kitchensync.ui.theme.LocalChartColors
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale

@Composable
fun MealsScreen(data: PlannerData, viewModel: PlannerViewModel, onEdit: () -> Unit, onCook: () -> Unit) {
    val today = LocalDate.now()
    var favourites by rememberSaveable { mutableStateOf(false) }
    val shown = if (favourites) data.meals.filter { it.favourite } else data.meals
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = Dimens.page), verticalArrangement = Arrangement.spacedBy(Dimens.cardGap)) {
        item { ScreenTitle("Meals") { Button(onClick = { viewModel.newMeal(); onEdit() }) { Text("Plan a meal") } } }
        viewModel.mealDraft?.let { draft ->
            item { UnsavedCard("a meal", draft.name, onEdit, Modifier.padding(horizontal = Dimens.page)) }
        }
        if (data.meals.isEmpty()) {
            item { SoftText("No meals yet.", Modifier.padding(horizontal = Dimens.page)) }
        } else {
            item { FavouritesChip(favourites, { favourites = it }, Modifier.padding(horizontal = Dimens.page)) }
            if (shown.isEmpty()) item { SoftText("No favourites yet. Tap the heart on a meal to add it.", Modifier.padding(horizontal = Dimens.page)) }
        }
        items(shown, key = { it.id }) { meal ->
            MealCard(
                data, meal, today,
                onFavourite = { viewModel.setFavouriteMeal(meal.id, it) },
                onCook = { viewModel.cookingId = meal.id; onCook() },
                onEdit = { viewModel.editMeal(meal); onEdit() },
                onAgain = { viewModel.cookAgain(meal); onEdit() },
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MealCard(
    data: PlannerData, meal: Meal, today: LocalDate,
    onFavourite: (Boolean) -> Unit, onCook: () -> Unit, onEdit: () -> Unit, onAgain: () -> Unit,
) {
    AppCard(Modifier.padding(horizontal = Dimens.page)) {
        Column(Modifier.padding(Dimens.card), Arrangement.spacedBy(12.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                DayTile(meal.day(), today)
                Column(Modifier.weight(1f), Arrangement.spacedBy(Dimens.line)) {
                    Text(meal.name, style = MaterialTheme.typography.titleLarge)
                    Text("${if (meal.day() == today) "Today, serve" else "Serve"} at ${meal.serve}", style = MaterialTheme.typography.bodyMedium)
                    sizeText(meal, data.settings.kitchen, today).ifEmpty { null }?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
                    extraText(meal, today).ifEmpty { null }?.let { Text(it, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold) }
                    SoftText(meal.items.mapNotNull { item -> data.foods.find { it.id == item.food }?.name }.joinToString(", "))
                }
                FavouriteButton(meal.name, meal.favourite, onFavourite)
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(Dimens.related)) {
                Button(onClick = onCook) { Text("Cook") }
                OutlinedButton(onClick = onEdit) { Text("Edit") }
                TextButton(onClick = onAgain) { Text("Cook again") }
            }
        }
    }
}

@Composable
private fun DayTile(day: LocalDate?, today: LocalDate) {
    val colours = LocalChartColors.current
    Column(
        Modifier.width(52.dp)
            .background(colours.deck, MaterialTheme.shapes.small)
            .padding(vertical = 6.dp)
            .clearAndSetSemantics { contentDescription = dayText(day, today) },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (day == null) {
            Text("No date", color = colours.onDeck, style = MaterialTheme.typography.labelMedium)
        } else {
            Text(day.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.UK), color = colours.onDeck, style = MaterialTheme.typography.labelMedium)
            Text("${day.dayOfMonth}", color = colours.accent, style = MaterialTheme.typography.titleLarge)
            Text(day.month.getDisplayName(TextStyle.SHORT, Locale.UK), color = colours.onDeck, style = MaterialTheme.typography.labelMedium)
        }
    }
}
