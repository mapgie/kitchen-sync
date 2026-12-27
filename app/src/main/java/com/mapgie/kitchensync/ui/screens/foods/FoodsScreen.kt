package com.mapgie.kitchensync.ui.screens.foods

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.mapgie.kitchensync.data.model.PlannerData
import com.mapgie.kitchensync.ui.components.FoodSummary
import com.mapgie.kitchensync.ui.components.SoftText
import com.mapgie.kitchensync.ui.components.TextInput
import com.mapgie.kitchensync.ui.planner.PlannerViewModel
import com.mapgie.kitchensync.ui.planner.matches
import com.mapgie.kitchensync.ui.planner.tagCounts
import com.mapgie.kitchensync.ui.screens.meals.ListHeader
import com.mapgie.kitchensync.ui.screens.meals.UnsavedCard

@Composable
fun FoodsScreen(data: PlannerData, viewModel: PlannerViewModel, onEdit: () -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    var category by rememberSaveable { mutableStateOf("") }
    var tag by rememberSaveable { mutableStateOf("") }
    val found = data.foods.filter {
        (category.isEmpty() || it.category == category) && (tag.isEmpty() || tag in it.tags) && it.matches(query, data.settings)
    }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { ListHeader("Foods", "Add a food") { viewModel.newFood(); onEdit() } }
        viewModel.foodDraft?.let { draft ->
            item { UnsavedCard("a food", draft.name, onEdit) }
        }
        item { TextInput("Search by name or tag", query, { query = it }) }
        item {
            val used = data.settings.categories.filter { c -> data.foods.any { it.category == c.id } }
            FilterRow(used.map { it.id to it.name }, category) { category = it }
            FilterRow(tagCounts(data).filter { it.second > 0 }.map { it.first to it.first }, tag) { tag = it }
        }
        if (found.isEmpty()) item { SoftText("Nothing here yet. Clear the filters, or add a food.") }
        items(found, key = { it.id }) { food ->
            Card(Modifier.fillMaxWidth()) {
                Row(Modifier.padding(16.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                    FoodSummary(food, data.settings, Modifier.weight(1f))
                    OutlinedButton(
                        onClick = { viewModel.editFood(food); onEdit() },
                        Modifier.semantics { contentDescription = "Edit ${food.name}" },
                    ) { Text("Edit") }
                }
            }
        }
    }
}

/** Chips of which at most one is on. Tapping the one that's on turns it off. */
@Composable
private fun FilterRow(options: List<Pair<String, String>>, chosen: String, onChoose: (String) -> Unit) {
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(options, key = { it.first }) { (id, name) ->
            FilterChip(chosen == id, { onChoose(if (chosen == id) "" else id) }, { Text(name) })
        }
    }
}
