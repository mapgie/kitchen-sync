package com.mapgie.kitchensync.ui.screens.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DragIndicator
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import com.mapgie.kitchensync.data.model.Meal
import com.mapgie.kitchensync.data.model.MealTag
import com.mapgie.kitchensync.data.model.MealTagGroup
import com.mapgie.kitchensync.data.model.PlannerData
import com.mapgie.kitchensync.data.planner.PlannerRepository.Companion.newId
import com.mapgie.kitchensync.ui.components.AppCard
import com.mapgie.kitchensync.ui.components.ConfirmButton
import com.mapgie.kitchensync.ui.components.NameDialog
import com.mapgie.kitchensync.ui.components.SoftText
import com.mapgie.kitchensync.ui.components.TagSwatch
import com.mapgie.kitchensync.ui.components.TextInput
import com.mapgie.kitchensync.ui.planner.PlannerViewModel
import com.mapgie.kitchensync.ui.planner.changeGroup
import com.mapgie.kitchensync.ui.planner.changeTag
import com.mapgie.kitchensync.ui.planner.colourOf
import com.mapgie.kitchensync.ui.planner.moved
import com.mapgie.kitchensync.ui.planner.plural
import com.mapgie.kitchensync.ui.planner.plus
import com.mapgie.kitchensync.ui.planner.tagNamed
import com.mapgie.kitchensync.ui.planner.withTags
import com.mapgie.kitchensync.ui.theme.Dimens

/** The household's own ways of sorting meals. Tap a category, then a tag, to change it where it is. Every change is saved as it's made. */
@Composable
fun MealTagsSubScreen(data: PlannerData, viewModel: PlannerViewModel, onBack: () -> Unit) {
    val groups = data.settings.mealTags
    var open by rememberSaveable { mutableStateOf<String?>(null) }
    var adding by rememberSaveable { mutableStateOf(false) }

    SettingsSubScreenScaffold("Meal tags", onBack, actions = {
        IconButton(onClick = { adding = true }) { Icon(Icons.Default.Add, contentDescription = "Add a tag category") }
    }) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(Dimens.page),
            Arrangement.spacedBy(Dimens.related),
        ) {
            if (groups.isEmpty()) {
                SoftText("Sort your meals however you like. Add a category, such as Cuisine, and then the tags that go in it, such as Italian.")
                OutlinedButton(onClick = { adding = true }) { Text("Add a category") }
            } else {
                SoftText("Sort your meals however you like. Tap a tag to rename it or change its colour. Drag to reorder.", Modifier.padding(bottom = Dimens.line))
            }
            groups.forEach { group ->
                AppCard {
                    Header(group.name, plural(group.tags.size, "tag", "tags"), open == group.id) { open = if (open == group.id) null else group.id }
                    if (open == group.id) {
                        HorizontalDivider()
                        GroupEditor(
                            group, groups, data.meals,
                            onChange = { how -> viewModel.changeMealTags { it.changeGroup(group.id, how) } },
                            onDelete = { open = null; viewModel.changeMealTags { all -> all.filter { it.id != group.id } } },
                        )
                    }
                }
            }
        }
    }
    if (adding) {
        NameDialog("New tag category", onDone = { name ->
            adding = false
            // One with that name already is what they're after
            open = groups.find { it.name.equals(name, ignoreCase = true) }?.id ?: newId(name).also { id ->
                viewModel.changeMealTags { it + MealTagGroup(id, name) }
            }
        }, onDismiss = { adding = false })
    }
}

@Composable
private fun Header(title: String, help: String, open: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 64.dp).opens(open, onClick).padding(horizontal = Dimens.card, vertical = Dimens.related),
        Arrangement.spacedBy(12.dp),
        Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            SoftText(help)
        }
        Chevron(open)
    }
}

/** A row that opens what's under it. */
private fun Modifier.opens(open: Boolean, onClick: () -> Unit): Modifier =
    semantics { role = Role.Button; stateDescription = if (open) "Open" else "Closed" }
        .clickable(onClickLabel = if (open) "Close" else "Edit", onClick = onClick)

@Composable
private fun Chevron(open: Boolean) {
    Icon(if (open) Icons.Default.ExpandLess else Icons.Default.ExpandMore, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun GroupEditor(
    group: MealTagGroup,
    groups: List<MealTagGroup>,
    meals: List<Meal>,
    onChange: ((MealTagGroup) -> MealTagGroup) -> Unit,
    onDelete: () -> Unit,
) {
    var open by rememberSaveable { mutableStateOf<String?>(null) }
    var adding by rememberSaveable { mutableStateOf(false) }
    val used = meals.count { meal -> group.tags.any { it.id in meal.tags } }

    NameField(group.name, groups.filter { it.id != group.id }.map { it.name }, Modifier.padding(Dimens.card)) { name -> onChange { it.copy(name = name) } }
    ReorderableCards(
        group.tags.map { it.id },
        onDrag = { open = null },
        onReorder = { ids -> onChange { now -> now.withTags { all -> all.sortedBy { ids.indexOf(it.id) } } } },
        space = 0.dp,
    ) { id, handle ->
        val tag = group.tags.find { it.id == id } ?: return@ReorderableCards
        val index = group.tags.indexOf(tag)
        // Its own background, so that it covers the rows it's dragged over
        AppCard {
            HorizontalDivider()
            TagRow(tag, group.colourOf(tag), meals.count { id in it.tags }, open == id, handle) { open = if (open == id) null else id }
            if (open == id) {
                TagEditor(
                    tag, group, meals.count { id in it.tags },
                    onChange = { how -> onChange { it.changeTag(id, how) } },
                    onMove = { by -> onChange { now -> now.withTags { it.moved(index, index + by) } } },
                    onDelete = { open = null; onChange { now -> now.withTags { all -> all.filter { it.id != id } } } },
                    onDone = { open = null },
                )
            }
        }
    }
    HorizontalDivider()
    Row(Modifier.fillMaxWidth().padding(Dimens.card), Arrangement.SpaceBetween, Alignment.CenterVertically) {
        OutlinedButton(onClick = { adding = true }) { Text("Add a tag") }
        ConfirmButton("Delete category", "${usedBy(used)}Delete ${group.name} and its tags? The meals stay.", onDelete)
    }
    if (adding) {
        NameDialog("New tag in ${group.name}", onDone = { name ->
            adding = false
            onChange { it.plus(it.tagNamed(name)) }
        }, onDismiss = { adding = false })
    }
}

private fun usedBy(meals: Int) = if (meals > 0) "Used by ${plural(meals, "meal", "meals")}. " else ""

@Composable
private fun TagRow(tag: MealTag, colour: String, meals: Int, open: Boolean, handle: Modifier, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().opens(open, onClick).padding(end = Dimens.card),
        Arrangement.spacedBy(12.dp),
        Alignment.CenterVertically,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            // Moving by screen reader is done with the buttons inside, so this isn't announced
            Box(handle.size(48.dp, 56.dp), Alignment.Center) {
                Icon(Icons.Default.DragIndicator, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            TagSwatch(colour, 28.dp)
        }
        Text(tag.name, Modifier.weight(1f).padding(vertical = Dimens.related), style = MaterialTheme.typography.bodyLarge)
        SoftText(plural(meals, "meal", "meals"))
        Chevron(open)
    }
}

@Composable
private fun TagEditor(
    tag: MealTag,
    group: MealTagGroup,
    meals: Int,
    onChange: ((MealTag) -> MealTag) -> Unit,
    onMove: (Int) -> Unit,
    onDelete: () -> Unit,
    onDone: () -> Unit,
) {
    val index = group.tags.indexOf(tag)
    Column(Modifier.padding(start = Dimens.card, end = Dimens.card, bottom = Dimens.card), Arrangement.spacedBy(Dimens.related)) {
        NameField(tag.name, group.tags.filter { it.id != tag.id }.map { it.name }) { name -> onChange { it.copy(name = name) } }
        ColourChoice(group.colourOf(tag), swatch = { key, ticked -> TagSwatch(key, 36.dp, ticked = ticked) }) { colour -> onChange { it.copy(colour = colour) } }
        Row(horizontalArrangement = Arrangement.spacedBy(Dimens.related)) {
            OutlinedButton(onClick = { onMove(-1) }, enabled = index > 0) { Text("Move up") }
            OutlinedButton(onClick = { onMove(1) }, enabled = index < group.tags.lastIndex) { Text("Move down") }
        }
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            ConfirmButton("Delete tag", "${usedBy(meals)}Delete ${tag.name}? The meals stay.", onDelete)
            Button(onClick = onDone) { Text("Done") }
        }
    }
}

/** A name that's saved when its editor closes, however that happens, so half a name is never shared. One that's blank or [taken] isn't saved. */
@Composable
private fun NameField(saved: String, taken: List<String>, modifier: Modifier = Modifier, onSave: (String) -> Unit) {
    var name by rememberSaveable { mutableStateOf(saved) }
    val clean = name.trim()
    val clashes = taken.any { it.equals(clean, ignoreCase = true) }
    val save by rememberUpdatedState { if (clean.isNotEmpty() && !clashes && clean != saved) onSave(clean) }
    DisposableEffect(Unit) { onDispose { save() } }
    Column(modifier, Arrangement.spacedBy(Dimens.line)) {
        TextInput("Name", name, { name = it }, maxLength = 40)
        if (clashes) {
            Text(
                "You already have one called that.",
                Modifier.semantics { liveRegion = LiveRegionMode.Assertive },
                color = MaterialTheme.colorScheme.error,
            )
        }
    }
}
