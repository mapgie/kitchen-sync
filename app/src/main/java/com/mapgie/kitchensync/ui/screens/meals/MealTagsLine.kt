package com.mapgie.kitchensync.ui.screens.meals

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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Sell
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import com.mapgie.kitchensync.data.model.Meal
import com.mapgie.kitchensync.data.model.PlannerSettings
import com.mapgie.kitchensync.ui.components.AppCard
import com.mapgie.kitchensync.ui.components.FilledFilterChip
import com.mapgie.kitchensync.ui.components.NameDialog
import com.mapgie.kitchensync.ui.components.TagSwatch
import com.mapgie.kitchensync.ui.components.keySwatch
import com.mapgie.kitchensync.ui.planner.PlannerViewModel
import com.mapgie.kitchensync.ui.planner.changeGroup
import com.mapgie.kitchensync.ui.planner.colourOf
import com.mapgie.kitchensync.ui.planner.mealTagNames
import com.mapgie.kitchensync.ui.planner.plus
import com.mapgie.kitchensync.ui.planner.tagNamed
import com.mapgie.kitchensync.ui.theme.Dimens
import com.mapgie.kitchensync.ui.theme.PillShape

/** A meal's tags in one line, which opens to change them. */
@Composable
fun MealTagsLine(settings: PlannerSettings, meal: Meal, change: (Meal) -> Unit, viewModel: PlannerViewModel) {
    var open by rememberSaveable { mutableStateOf(false) }
    if (open) {
        AppCard {
            Line("Tags", "", open = true, Modifier.padding(horizontal = Dimens.card)) { open = false }
            Choices(settings, meal, change, viewModel)
        }
    } else {
        Line("Tags: ", mealTagNames(meal, settings).joinToString(", ").ifEmpty { "none" }, open = false) { open = true }
    }
}

@Composable
private fun Line(label: String, tags: String, open: Boolean, padding: Modifier = Modifier, onClick: () -> Unit) {
    val quiet = MaterialTheme.colorScheme.onSurfaceVariant
    Row(
        Modifier.fillMaxWidth()
            .semantics { role = Role.Button; stateDescription = if (open) "Open" else "Closed" }
            .clickable(onClickLabel = if (open) "Close" else "Change", onClick = onClick)
            .then(padding).heightIn(min = 48.dp),
        Arrangement.spacedBy(12.dp),
        Alignment.CenterVertically,
    ) {
        Icon(Icons.Default.Sell, contentDescription = null, Modifier.size(20.dp), tint = quiet)
        Row(Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.bodyLarge)
            Text(tags, color = quiet, style = MaterialTheme.typography.bodyLarge)
        }
        Icon(if (open) Icons.Default.ExpandLess else Icons.Default.ExpandMore, contentDescription = null, tint = quiet)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Choices(settings: PlannerSettings, meal: Meal, change: (Meal) -> Unit, viewModel: PlannerViewModel) {
    var addingTo by rememberSaveable { mutableStateOf<String?>(null) }
    Column(Modifier.padding(start = Dimens.card, end = Dimens.card, bottom = Dimens.card), Arrangement.spacedBy(Dimens.related)) {
        settings.mealTags.forEach { group ->
            Column {
                Text(group.name, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleSmall)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(Dimens.related)) {
                    group.tags.forEach { tag ->
                        val on = tag.id in meal.tags
                        FilledFilterChip(on, tag.name, { change(meal.copy(tags = if (on) meal.tags - tag.id else meal.tags + tag.id)) }, outlined = true, keepIcon = true) {
                            TagSwatch(group.colourOf(tag), keySwatch())
                        }
                    }
                    SuggestionChip(
                        { addingTo = group.id }, { Text("New tag") }, Modifier.semantics { contentDescription = "New tag in ${group.name}" },
                        icon = { Icon(Icons.Default.Add, contentDescription = null, Modifier.size(18.dp)) }, shape = PillShape,
                    )
                }
            }
        }
    }
    settings.mealTags.find { it.id == addingTo }?.let { group ->
        NameDialog("New tag in ${group.name}", onDone = { name ->
            val tag = group.tagNamed(name)
            viewModel.changeMealTags { it.changeGroup(group.id) { now -> now.plus(tag) } }
            change(meal.copy(tags = (meal.tags + tag.id).distinct()))
            addingTo = null
        }, onDismiss = { addingTo = null })
    }
}
