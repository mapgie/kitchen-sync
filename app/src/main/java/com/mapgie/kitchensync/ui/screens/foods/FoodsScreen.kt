package com.mapgie.kitchensync.ui.screens.foods

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.remember
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import com.mapgie.kitchensync.data.model.Category
import com.mapgie.kitchensync.data.model.PlannerData
import com.mapgie.kitchensync.data.model.SwipeList
import com.mapgie.kitchensync.data.model.SwipePair
import com.mapgie.kitchensync.data.model.PlannerSettings
import com.mapgie.kitchensync.ui.components.CardDeeds
import com.mapgie.kitchensync.ui.components.FavouriteMark
import com.mapgie.kitchensync.ui.components.SwipeCard
import com.mapgie.kitchensync.ui.components.SwipedCards
import com.mapgie.kitchensync.ui.components.CategoryBadge
import com.mapgie.kitchensync.ui.components.EmptyTab
import com.mapgie.kitchensync.ui.components.FavouritesChip
import com.mapgie.kitchensync.ui.components.FilledFilterChip
import com.mapgie.kitchensync.ui.components.FoodSummary
import com.mapgie.kitchensync.ui.components.ScreenTitle
import com.mapgie.kitchensync.ui.components.SoftText
import com.mapgie.kitchensync.ui.components.TextInput
import com.mapgie.kitchensync.ui.components.UnsavedCard
import com.mapgie.kitchensync.ui.planner.LastCooked
import com.mapgie.kitchensync.ui.planner.PlannerViewModel
import com.mapgie.kitchensync.ui.planner.matches
import com.mapgie.kitchensync.ui.planner.tagCounts
import com.mapgie.kitchensync.ui.theme.Dimens
import com.mapgie.kitchensync.ui.theme.PillShape
import java.time.LocalDate

@Composable
fun FoodsScreen(data: PlannerData, viewModel: PlannerViewModel, onEdit: () -> Unit, swipes: SwipePair = SwipeList.FOODS.usual) {
    val cards = remember { SwipedCards() }
    val today = LocalDate.now()
    val lastCooked = remember(data.meals, today) { LastCooked(data.meals, today) }
    var query by rememberSaveable { mutableStateOf("") }
    var favourites by rememberSaveable { mutableStateOf(false) }
    var category by rememberSaveable { mutableStateOf("") }
    var tag by rememberSaveable { mutableStateOf("") }
    val found = data.foods.filter {
        (!favourites || it.favourite) && (category.isEmpty() || it.category == category) && (tag.isEmpty() || tag in it.tags) && it.matches(query, data.settings)
    }

    val page = Modifier.padding(horizontal = Dimens.page)
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = Dimens.page), verticalArrangement = Arrangement.spacedBy(Dimens.cardGap)) {
        item { ScreenTitle("Foods") { Button(onClick = { viewModel.newFood(); onEdit() }) { Text("Add a food") } } }
        viewModel.foodDraft?.let { draft ->
            item { UnsavedCard("a food", draft.name, onEdit, page) }
        }
        if (data.foods.isEmpty()) {
            item {
                EmptyTab(
                    "Start with one thing you cook often",
                    "The time and temperature on the pack are enough to begin with. You can add prep, turning and resting later.",
                    Modifier.fillParentMaxHeight(.7f),
                )
            }
            return@LazyColumn
        }
        item { TextInput("Search by name or tag", query, { query = it }, page) }
        item {
            val used = data.settings.categories.filter { c -> data.foods.any { it.category == c.id } }
            CategoryFilters(favourites, { favourites = it }, used, data.settings, category) { category = it }
            TagFilters(tagCounts(data).filter { it.second > 0 }.map { it.first }, tag) { tag = it }
        }
        if (found.isEmpty()) {
            val noFavourites = favourites && data.foods.none { it.favourite }
            item { SoftText(if (noFavourites) swipes.noFavourites("a food") else "Nothing here yet. Clear the filters, or add a food.", page) }
        }
        items(found, key = { it.id }) { food ->
            val edit = { viewModel.editFood(food); onEdit() }
            SwipeCard(food.id, swipes, CardDeeds(food.favourite, { viewModel.setFavouriteFood(food.id, it) }, edit), cards, "Edit", edit, page) {
                FoodSummary(food, data.settings, Modifier.fillMaxWidth().padding(Dimens.card), lastCooked.food(food.id)) {
                    FavouriteMark(food.favourite)
                }
            }
        }
    }
}

/** Favourites, then what kind of food to show, with the icon and colour each kind has on its foods. */
@Composable
private fun CategoryFilters(
    favourites: Boolean, onFavourites: (Boolean) -> Unit,
    categories: List<Category>, settings: PlannerSettings, chosen: String, onChoose: (String) -> Unit,
) {
    FilterRow(categories, { it.id }, first = { FavouritesChip(favourites, onFavourites) }) { category ->
        val on = chosen == category.id
        FilledFilterChip(on, category.name, { onChoose(if (on) "" else category.id) }) { CategoryBadge(category, settings, 24.dp) }
    }
}

/** Narrows the list by tag. Plain text until chosen, so it stays in the background. */
@Composable
private fun TagFilters(tags: List<String>, chosen: String, onChoose: (String) -> Unit) {
    val scheme = MaterialTheme.colorScheme
    FilterRow(tags, { it }) { tag ->
        val on = chosen == tag
        FilterChip(
            on, { onChoose(if (on) "" else tag) }, { Text(tag, style = MaterialTheme.typography.labelMedium) },
            leadingIcon = if (on) ({ Icon(Icons.Default.Check, contentDescription = null, Modifier.size(16.dp)) }) else null,
            shape = PillShape,
            colors = FilterChipDefaults.filterChipColors(
                labelColor = scheme.onSurfaceVariant,
                selectedContainerColor = scheme.primaryContainer,
                selectedLabelColor = scheme.onPrimaryContainer,
                selectedLeadingIconColor = scheme.onPrimaryContainer,
            ),
            border = FilterChipDefaults.filterChipBorder(enabled = true, selected = on, borderColor = scheme.outline.copy(alpha = .4f), selectedBorderColor = scheme.primary, selectedBorderWidth = 1.5.dp),
        )
    }
}

/** A row that scrolls sideways, fading at an edge while there's more past it. */
@Composable
private fun <T> FilterRow(options: List<T>, key: (T) -> Any, first: (@Composable () -> Unit)? = null, chip: @Composable (T) -> Unit) {
    val state = rememberLazyListState()
    LazyRow(
        Modifier
            // Its own layer, so the fade rubs out the chips and not what's behind them
            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
            .drawWithContent {
                drawContent()
                val fade = 32.dp.toPx()
                val clear = listOf(Color.Transparent, Color.Black)
                if (state.canScrollBackward) {
                    drawRect(Brush.horizontalGradient(clear, 0f, fade), size = Size(fade, size.height), blendMode = BlendMode.DstIn)
                }
                if (state.canScrollForward) {
                    drawRect(
                        Brush.horizontalGradient(clear.reversed(), size.width - fade, size.width),
                        Offset(size.width - fade, 0f), Size(fade, size.height), blendMode = BlendMode.DstIn,
                    )
                }
            },
        state,
        PaddingValues(horizontal = Dimens.page),
        horizontalArrangement = Arrangement.spacedBy(Dimens.related),
    ) {
        first?.let { item { it() } }
        items(options, key) { chip(it) }
    }
}
