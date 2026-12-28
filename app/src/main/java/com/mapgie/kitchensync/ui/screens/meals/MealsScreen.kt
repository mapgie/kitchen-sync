package com.mapgie.kitchensync.ui.screens.meals

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.FormatListBulleted
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Kitchen
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import com.mapgie.kitchensync.data.model.Meal
import com.mapgie.kitchensync.data.model.MealLabel
import com.mapgie.kitchensync.data.model.PlannerData
import com.mapgie.kitchensync.ui.components.AppCard
import com.mapgie.kitchensync.ui.components.CardActions
import com.mapgie.kitchensync.ui.components.FavouritesChip
import com.mapgie.kitchensync.ui.components.MakeAgain
import com.mapgie.kitchensync.ui.components.ScreenTitle
import com.mapgie.kitchensync.ui.components.SoftText
import com.mapgie.kitchensync.ui.components.UnsavedCard
import com.mapgie.kitchensync.ui.components.iconInset
import com.mapgie.kitchensync.ui.components.rememberMakeAgain
import com.mapgie.kitchensync.ui.planner.PlannerViewModel
import com.mapgie.kitchensync.ui.planner.day
import com.mapgie.kitchensync.ui.planner.dayText
import com.mapgie.kitchensync.ui.planner.daysText
import com.mapgie.kitchensync.ui.planner.extraText
import com.mapgie.kitchensync.ui.planner.isPast
import com.mapgie.kitchensync.ui.planner.mealSections
import com.mapgie.kitchensync.ui.planner.plural
import com.mapgie.kitchensync.ui.planner.shortList
import com.mapgie.kitchensync.ui.theme.Dimens
import com.mapgie.kitchensync.ui.theme.LocalChartColors
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale

@Composable
fun MealsScreen(data: PlannerData, viewModel: PlannerViewModel, onEdit: () -> Unit, onView: () -> Unit, onCook: () -> Unit) {
    val today = LocalDate.now()
    var favourites by rememberSaveable { mutableStateOf(false) }
    val sections = remember(data.meals, today) { mealSections(data.meals, today) }
    var showPast by rememberSaveable { mutableStateOf(false) }

    @Composable
    fun Card(meal: Meal) = MealCard(
        data, meal, today,
        onFavourite = { viewModel.setFavouriteMeal(meal.id, it) },
        onCook = { viewModel.cookingId = meal.id; onCook() },
        onEdit = { viewModel.editMeal(meal); onEdit() },
        onView = { viewModel.viewingId = meal.id; onView() },
        onAgain = { day, serve -> viewModel.makeAgain(meal, day, serve); if (day == today) onCook() },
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
            // In one list, however old, as a favourite is often a past meal to make again
            val shown = data.meals.filter { it.favourite }
            if (shown.isEmpty()) item { SoftText("No favourites yet. Tap the heart on a meal to add it.", Modifier.padding(horizontal = Dimens.page)) }
            items(shown, key = { it.id }) { Card(it) }
            return@LazyColumn
        }
        if (sections.today.isNotEmpty()) item { SectionHeader("Today") }
        items(sections.today, key = { it.id }) { Card(it) }
        item { SectionHeader("Upcoming meals", "Nothing planned yet. Plan a meal and choose its day.".takeIf { sections.upcoming.isEmpty() }) }
        items(sections.upcoming, key = { it.id }) { Card(it) }
        if (sections.past.isNotEmpty()) {
            item { PastMealsHeader(sections.past.size, showPast) { showPast = !showPast } }
            if (showPast) items(sections.past, key = { it.id }) { Card(it) }
        }
    }
}

@Composable
private fun SectionHeader(title: String, note: String? = null) {
    Column(Modifier.padding(horizontal = Dimens.page).padding(top = Dimens.related)) {
        Text(title, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge)
        note?.let { SoftText(it) }
    }
}

/** The cut that past meals are folded under. */
@Composable
private fun PastMealsHeader(count: Int, open: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth()
            .semantics { role = Role.Button; stateDescription = if (open) "Open" else "Closed" }
            .clickable(onClickLabel = if (open) "Hide" else "Show", onClick = onClick)
            .heightIn(min = 48.dp)
            .padding(horizontal = Dimens.page),
        Arrangement.spacedBy(12.dp),
        Alignment.CenterVertically,
    ) {
        Text("Past meals", Modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge)
        SoftText(plural(count, "meal", "meals"), Modifier.weight(1f))
        Icon(
            if (open) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/**
 * A meal in brief. What changes the meal itself is in the top corner, as on a food's card, and what to do with
 * it is underneath. A past meal is there to look at, so its main button is View.
 */
@Composable
private fun MealCard(
    data: PlannerData,
    meal: Meal,
    today: LocalDate,
    onFavourite: (Boolean) -> Unit,
    onCook: () -> Unit,
    onEdit: () -> Unit,
    onView: () -> Unit,
    onAgain: (LocalDate, String) -> Unit,
) {
    val past = meal.isPast(today)
    val makeAgain = rememberMakeAgain(meal)
    val nameStyle = MaterialTheme.typography.titleLarge
    AppCard(Modifier.padding(horizontal = Dimens.page)) {
        Column(Modifier.padding(horizontal = Dimens.card, vertical = Dimens.cardGap), Arrangement.spacedBy(Dimens.line)) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                DayTile(meal.day(), today)
                Column(Modifier.weight(1f)) {
                    Row {
                        Text(meal.name, Modifier.weight(1f), style = nameStyle)
                        CardActions(meal.name, meal.favourite, onFavourite, onEdit, nameStyle)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        ServeDetail(meal, Modifier.weight(1f).padding(end = Dimens.related))
                        // Choosing when to make it again has a main button of its own
                        if (!makeAgain.choosing) Button(if (past) onView else onCook) { Text(if (past) "View" else "Cook") }
                        More(meal.name, onView.takeIf { !past }, makeAgain::open)
                    }
                }
            }
            Detail(Icons.Default.DateRange, daysText(meal, today))
            Detail(Icons.Default.Kitchen, extraText(meal, today), weight = FontWeight.Bold)
            FoodList(meal.items.mapNotNull { item -> data.foods.find { it.id == item.food }?.name })
            MakeAgain(makeAgain, meal, today, onAgain, Modifier.padding(top = Dimens.related))
        }
    }
}

/** The menu of other things to do with a meal. [onView] is null where View has a button already. */
@Composable
private fun More(name: String, onView: (() -> Unit)?, onMakeAgain: () -> Unit) {
    var open by remember { mutableStateOf(false) }

    @Composable
    fun Item(label: String, onClick: () -> Unit) = DropdownMenuItem(text = { Text(label) }, onClick = { open = false; onClick() })

    Box(Modifier.offset(x = iconInset)) {
        IconButton(onClick = { open = true }, Modifier.size(44.dp)) { Icon(Icons.Default.MoreVert, contentDescription = "More for $name", Modifier.size(20.dp)) }
        DropdownMenu(open, { open = false }) {
            onView?.let { Item("View", it) }
            Item("Make again…", onMakeAgain)
        }
    }
}

/** Up to two lines of a meal's foods. A screen reader gets them all, and so does View. */
@Composable
private fun FoodList(names: List<String>) {
    if (names.isEmpty()) return
    val measurer = rememberTextMeasurer()
    val style = MaterialTheme.typography.bodyMedium
    Row(
        Modifier.clearAndSetSemantics { contentDescription = "Foods: ${names.joinToString(", ")}" },
        Arrangement.spacedBy(Dimens.related),
    ) {
        Icon(Icons.AutoMirrored.Default.FormatListBulleted, contentDescription = null, Modifier.size(18.dp))
        BoxWithConstraints(Modifier.weight(1f)) {
            val width = constraints.maxWidth
            val text = remember(names, width, style, measurer) {
                shortList(names) { !measurer.measure(it, style, maxLines = 2, constraints = Constraints(maxWidth = width)).hasVisualOverflow }
            }
            Text(text, color = MaterialTheme.colorScheme.onSurfaceVariant, style = style, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** The serving time and the meal's label. Where they don't fit side by side, the label starts a line of its own, so it's never split. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ServeDetail(meal: Meal, modifier: Modifier) {
    val label = MealLabel.of(meal)?.title?.lowercase()
    val style = MaterialTheme.typography.bodyMedium
    FlowRow(modifier.semantics(mergeDescendants = true) {}, horizontalArrangement = Arrangement.spacedBy(Dimens.line)) {
        // Not a Detail, which would be read out apart from the label
        Row(horizontalArrangement = Arrangement.spacedBy(Dimens.related)) {
            Icon(Icons.Default.Schedule, "Serve at", Modifier.size(18.dp))
            Text(if (label == null) meal.serve else "${meal.serve},", style = style)
        }
        label?.let { Text(it, style = style) }
    }
}

/** One line about a meal, or nothing if [text] is blank. */
@Composable
private fun Detail(icon: ImageVector, text: String, modifier: Modifier = Modifier, weight: FontWeight? = null) {
    if (text.isBlank()) return
    Row(modifier.semantics(mergeDescendants = true) {}, Arrangement.spacedBy(Dimens.related)) {
        Icon(icon, contentDescription = null, Modifier.size(18.dp))
        Text(text, style = MaterialTheme.typography.bodyMedium, fontWeight = weight)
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
