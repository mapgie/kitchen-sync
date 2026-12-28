package com.mapgie.kitchensync.ui.screens.meals

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.FormatListBulleted
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Kitchen
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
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
import com.mapgie.kitchensync.ui.components.FavouriteButton
import com.mapgie.kitchensync.ui.components.FavouritesChip
import com.mapgie.kitchensync.ui.components.OutlinedAppCard
import com.mapgie.kitchensync.ui.components.ScreenTitle
import com.mapgie.kitchensync.ui.components.SoftText
import com.mapgie.kitchensync.ui.components.StartNow
import com.mapgie.kitchensync.ui.components.UnsavedCard
import com.mapgie.kitchensync.ui.components.cardLine
import com.mapgie.kitchensync.ui.planner.PlannerViewModel
import com.mapgie.kitchensync.ui.planner.day
import com.mapgie.kitchensync.ui.planner.dayText
import com.mapgie.kitchensync.ui.planner.daysText
import com.mapgie.kitchensync.ui.planner.extraText
import com.mapgie.kitchensync.ui.planner.mealSections
import com.mapgie.kitchensync.ui.planner.plural
import com.mapgie.kitchensync.ui.planner.serveText
import com.mapgie.kitchensync.ui.theme.Dimens
import com.mapgie.kitchensync.ui.theme.LocalChartColors
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale

@Composable
fun MealsScreen(data: PlannerData, viewModel: PlannerViewModel, onEdit: () -> Unit, onCook: () -> Unit) {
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
        item { ScreenTitle("Meals") { Button(onClick = { viewModel.newMeal(); onEdit() }) { Text("Plan a meal") } } }
        viewModel.mealDraft?.let { draft ->
            item { UnsavedCard("a meal", draft.name, onEdit, Modifier.padding(horizontal = Dimens.page)) }
        }
        if (data.meals.isEmpty()) {
            item { SoftText("No meals yet.", Modifier.padding(horizontal = Dimens.page)) }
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
        Text("Upcoming meals", Modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge)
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
            Text("Past meals", Modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge)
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
    val food = meal.items.mapNotNull { item -> data.foods.find { it.id == item.food }?.name }.joinToString(", ")
    val outline = BorderStroke(1.dp, MaterialTheme.colorScheme.primary)
    // Tighter than usual, so all four buttons fit on one line of a phone
    val inButton = PaddingValues(horizontal = 10.dp)
    OutlinedAppCard(Modifier.padding(horizontal = Dimens.page)) {
        Column(Modifier.padding(start = Dimens.card, top = Dimens.card, end = Dimens.card, bottom = Dimens.related)) {
            Row(Modifier.padding(bottom = 12.dp), Arrangement.spacedBy(12.dp)) {
                DayTile(meal.day(), today)
                Column(Modifier.weight(1f), Arrangement.spacedBy(Dimens.line)) {
                    Text(meal.name, style = MaterialTheme.typography.titleLarge)
                    Detail(Icons.Default.Schedule, serveText(meal), iconSays = "Serve at")
                    Detail(Icons.Default.DateRange, daysText(meal, today))
                    Detail(Icons.Default.Kitchen, extraText(meal, today), weight = FontWeight.Bold)
                    Detail(Icons.AutoMirrored.Default.FormatListBulleted, food, iconSays = "Foods", colour = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                // Lines the heart up with the name and the card's edge, and keeps its full tap area
                FavouriteButton(meal.name, meal.favourite, onFavourite, Modifier.offset(x = 14.dp, y = (-11).dp))
            }
            HorizontalDivider(color = cardLine())
            FlowRow(
                Modifier.fillMaxWidth().padding(top = Dimens.related),
                Arrangement.spacedBy(Dimens.related),
            ) {
                // Takes up what the others leave, up to a point
                Button(onCook, Modifier.weight(1f, fill = false).widthIn(max = 120.dp).fillMaxWidth(), contentPadding = inButton) { Text("Cook") }
                StartNow(data, meal, today, onStartNow) { onClick ->
                    OutlinedButton(onClick, border = outline, contentPadding = inButton) { Text("Start now") }
                }
                OutlinedButton(onEdit, border = outline, contentPadding = inButton) { Text("Edit") }
                TextButton(onAgain, contentPadding = PaddingValues(horizontal = 2.dp)) { Text("Cook again") }
            }
        }
    }
}

/** One line about a meal, or nothing if [text] is blank. [iconSays] is read out where the words alone don't say what they are. */
@Composable
private fun Detail(icon: ImageVector, text: String, iconSays: String? = null, weight: FontWeight? = null, colour: Color = Color.Unspecified) {
    if (text.isBlank()) return
    Row(Modifier.semantics(mergeDescendants = true) {}, Arrangement.spacedBy(Dimens.related)) {
        Icon(icon, iconSays, Modifier.size(18.dp))
        Text(text, color = colour, style = MaterialTheme.typography.bodyMedium, fontWeight = weight)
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
