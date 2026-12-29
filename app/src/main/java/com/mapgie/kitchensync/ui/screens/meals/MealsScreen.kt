package com.mapgie.kitchensync.ui.screens.meals

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.mapgie.kitchensync.data.model.Meal
import com.mapgie.kitchensync.data.model.PlannerData
import com.mapgie.kitchensync.ui.components.AppCard
import com.mapgie.kitchensync.ui.components.EmptyTab
import com.mapgie.kitchensync.ui.components.FavouriteButton
import com.mapgie.kitchensync.ui.components.FavouritesChip
import com.mapgie.kitchensync.ui.components.ScreenTitle
import com.mapgie.kitchensync.ui.components.SoftText
import com.mapgie.kitchensync.ui.components.StartNow
import com.mapgie.kitchensync.ui.components.UnsavedCard
import com.mapgie.kitchensync.ui.planner.PlannerViewModel
import com.mapgie.kitchensync.ui.planner.day
import com.mapgie.kitchensync.ui.planner.dayText
import com.mapgie.kitchensync.ui.planner.extraText
import com.mapgie.kitchensync.ui.planner.mealSections
import com.mapgie.kitchensync.ui.planner.plural
import com.mapgie.kitchensync.ui.planner.sizeText
import com.mapgie.kitchensync.ui.theme.Dimens
import com.mapgie.kitchensync.ui.theme.LocalChartColors
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale

@Composable
fun MealsScreen(data: PlannerData, viewModel: PlannerViewModel, onEdit: () -> Unit, onCook: () -> Unit, onNewFood: () -> Unit) {
    val today = LocalDate.now()
    var favourites by rememberSaveable { mutableStateOf(false) }
    val sections = remember(data.meals, today) { mealSections(data.meals, today) }
    var showPast by rememberSaveable { mutableStateOf(false) }

    @Composable
    fun Card(meal: Meal) = MealCard(
        data, meal, today,
        onFavourite = { viewModel.setFavouriteMeal(meal.id, it) },
        onCook = { viewModel.cookingId = meal.id; onCook() },
        onStartNow = { viewModel.startNow(meal); onCook() },
        onEdit = { viewModel.editMeal(meal); onEdit() },
        onAgain = { viewModel.cookAgain(meal); onEdit() },
    )

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = Dimens.page), verticalArrangement = Arrangement.spacedBy(Dimens.cardGap)) {
        item { ScreenTitle("Meals") {
            val plan = { viewModel.newMeal(); onEdit() }
            if (data.foods.isEmpty() && data.meals.isEmpty()) OutlinedButton(plan) { Text("Plan a meal") } else Button(plan) { Text("Plan a meal") }
        } }
        viewModel.mealDraft?.let { draft ->
            item { UnsavedCard("a meal", draft.name, onEdit, Modifier.padding(horizontal = Dimens.page)) }
        }
        if (data.meals.isEmpty()) {
            item {
                val space = Modifier.fillParentMaxHeight(.7f)
                if (data.foods.isEmpty()) {
                    EmptyTab("Your meals will show up here", "A meal is made from your foods, so add at least one of those first.", space) {
                        Button(onNewFood) { Text("Add a food") }
                    }
                } else {
                    EmptyTab("Your meals will show up here", "Plan a meal by picking the foods and when you want to eat.", space)
                }
            }
            return@LazyColumn
        }
        item { FavouritesChip(favourites, { favourites = it }, Modifier.padding(horizontal = Dimens.page)) }
        if (favourites) {
            // In one list, however old, as a favourite is often a past meal to cook again
            val shown = data.meals.filter { it.favourite }
            if (shown.isEmpty()) item { SoftText("No favourites yet. Tap the heart on a meal to add it.", Modifier.padding(horizontal = Dimens.page)) }
            items(shown, key = { it.id }) { Card(it) }
            return@LazyColumn
        }
        items(sections.today, key = { it.id }) { Card(it) }
        item { UpcomingHeader(sections.upcoming.isEmpty()) }
        items(sections.upcoming, key = { it.id }) { Card(it) }
        if (sections.past.isNotEmpty()) {
            item { PastMealsHeader(sections.past.size, showPast) { showPast = !showPast } }
            if (showPast) items(sections.past, key = { it.id }) { Card(it) }
        }
    }
}

@Composable
private fun UpcomingHeader(empty: Boolean) {
    Column(Modifier.padding(horizontal = Dimens.page).padding(top = Dimens.related)) {
        Text("Upcoming meals", Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium)
        if (empty) SoftText("Nothing planned yet. Plan a meal and choose its day.")
    }
}

/** The cut that past meals are folded under. */
@Composable
private fun PastMealsHeader(count: Int, open: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth()
            .semantics { role = Role.Button; stateDescription = if (open) "Open" else "Closed" }
            .clickable(onClickLabel = if (open) "Hide" else "Show", onClick = onClick)
            .heightIn(min = Dimens.row)
            .padding(horizontal = Dimens.page),
        Arrangement.spacedBy(12.dp),
        Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text("Past meals", Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium)
            SoftText(plural(count, "meal", "meals"))
        }
        Icon(
            if (open) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MealCard(
    data: PlannerData,
    meal: Meal,
    today: LocalDate,
    onFavourite: (Boolean) -> Unit,
    onCook: () -> Unit,
    onStartNow: () -> Unit,
    onEdit: () -> Unit,
    onAgain: () -> Unit,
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
                StartNow(data, meal, today, onStartNow) { onClick -> OutlinedButton(onClick) { Text("Start now") } }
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
