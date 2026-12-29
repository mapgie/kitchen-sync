package com.mapgie.kitchensync.ui.screens.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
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
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.mapgie.kitchensync.data.model.Category
import com.mapgie.kitchensync.data.model.CategoryIcon
import com.mapgie.kitchensync.data.model.PlannerData
import com.mapgie.kitchensync.data.model.PlannerSettings
import com.mapgie.kitchensync.data.planner.PlannerRepository.Companion.newId
import com.mapgie.kitchensync.ui.components.AppCard
import com.mapgie.kitchensync.ui.components.CategoryBadge
import com.mapgie.kitchensync.ui.components.CheckRow
import com.mapgie.kitchensync.ui.components.ConfirmButton
import com.mapgie.kitchensync.ui.components.NameDialog
import com.mapgie.kitchensync.ui.components.Picker
import com.mapgie.kitchensync.ui.components.SoftText
import com.mapgie.kitchensync.ui.components.TextInput
import com.mapgie.kitchensync.ui.planner.Course
import com.mapgie.kitchensync.ui.planner.PlannerViewModel
import com.mapgie.kitchensync.ui.planner.colourOf
import com.mapgie.kitchensync.ui.planner.courseOf
import com.mapgie.kitchensync.ui.planner.iconOf
import com.mapgie.kitchensync.ui.planner.moved
import com.mapgie.kitchensync.ui.planner.plural
import com.mapgie.kitchensync.ui.planner.unusedColour
import com.mapgie.kitchensync.ui.planner.withCategories
import com.mapgie.kitchensync.ui.theme.CategoryIcons
import com.mapgie.kitchensync.ui.theme.Dimens
import com.mapgie.kitchensync.ui.theme.PlannerColors

/** Food categories: drag to reorder, or tap one to change it where it is. Every change is saved as it's made. */
@Composable
fun CategoriesSubScreen(data: PlannerData, viewModel: PlannerViewModel, onBack: () -> Unit) {
    val settings = data.settings
    val categories = settings.categories
    var open by rememberSaveable { mutableStateOf<String?>(null) }
    var adding by rememberSaveable { mutableStateOf(false) }
    fun change(how: (List<Category>) -> List<Category>) = viewModel.saveSettings(settings.withCategories(how))

    SettingsSubScreenScaffold("Food categories", onBack, actions = {
        IconButton(onClick = { adding = true }) { Icon(Icons.Default.Add, contentDescription = "Add a category") }
    }) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(Dimens.page),
            Arrangement.spacedBy(Dimens.related),
        ) {
            SoftText("Drag to reorder. Tap a category to rename it, or to change its icon or colour.", Modifier.padding(bottom = Dimens.line))
            ReorderableCards(
                categories.map { it.id },
                onDrag = { open = null },
                onReorder = { ids -> change { all -> all.sortedBy { ids.indexOf(it.id) } } },
            ) { id, handle ->
                val category = categories.find { it.id == id } ?: return@ReorderableCards
                val index = categories.indexOf(category)
                fun update(changed: Category) = change { all -> all.map { if (it.id == id) changed else it } }
                AppCard {
                    CategoryHeader(category, settings, data.foods.count { it.category == id }, open == id, handle) {
                        open = if (open == id) null else id
                    }
                    if (open == id) {
                        HorizontalDivider()
                        CategoryEditor(
                            category, settings, data.foods.count { it.category == id },
                            onChange = ::update,
                            onMove = { by -> change { it.moved(index, index + by) } },
                            onDelete = { open = null; change { all -> all.filter { it.id != id } } },
                            onDone = { open = null },
                        )
                    }
                }
            }
        }
    }
    if (adding) {
        NameDialog("New food category", onDone = { name ->
            adding = false
            // One with that name already is what they're after
            open = categories.find { it.name.equals(name, ignoreCase = true) }?.id ?: newId(name).also { id ->
                change { it + Category(id, name, colour = settings.unusedColour()) }
            }
        }, onDismiss = { adding = false })
    }
}

/** Cards, or rows with no [space] between them, that can be dragged into a new order by whatever has the modifier passed to [card]. */
@Composable
internal fun ReorderableCards(
    ids: List<String>,
    onDrag: () -> Unit,
    onReorder: (List<String>) -> Unit,
    space: Dp = Dimens.related,
    card: @Composable (id: String, handle: Modifier) -> Unit,
) {
    // Ahead of what's saved while a card is being dragged
    var order by remember(ids) { mutableStateOf(ids) }
    var dragged by remember { mutableStateOf<String?>(null) }
    var offset by remember { mutableFloatStateOf(0f) }
    val heights = remember { mutableStateMapOf<String, Int>() }
    val gap = with(LocalDensity.current) { space.toPx() }
    val saved by rememberUpdatedState(ids)
    val reorder by rememberUpdatedState(onReorder)

    fun dragBy(id: String, by: Float) {
        offset += by
        while (true) {
            val from = order.indexOf(id)
            val to = if (offset > 0) from + 1 else from - 1
            val step = heights[order.getOrNull(to) ?: return]!! + gap
            // Changes places once it's more than halfway past the next card
            if (from < 0 || kotlin.math.abs(offset) <= step / 2) return
            order = order.moved(from, to)
            offset -= if (to > from) step else -step
        }
    }

    order.forEach { id ->
        key(id) {
            val handle = Modifier.pointerInput(id) {
                detectVerticalDragGestures(
                    onDragStart = { dragged = id; offset = 0f; onDrag() },
                    onDragEnd = { dragged = null; if (order != saved) reorder(order) },
                    onDragCancel = { dragged = null; order = saved },
                ) { event, by -> event.consume(); dragBy(id, by) }
            }
            Box(
                Modifier.zIndex(if (id == dragged) 1f else 0f)
                    .graphicsLayer { translationY = if (id == dragged) offset else 0f }
                    .onSizeChanged { heights[id] = it.height },
            ) { card(id, handle) }
        }
    }
}

@Composable
private fun CategoryHeader(category: Category, settings: PlannerSettings, foods: Int, open: Boolean, handle: Modifier, onClick: () -> Unit) {
    val quiet = MaterialTheme.colorScheme.onSurfaceVariant
    Row(
        Modifier.fillMaxWidth()
            .semantics { role = Role.Button; stateDescription = if (open) "Open" else "Closed" }
            .clickable(onClickLabel = if (open) "Close" else "Edit", onClick = onClick)
            .padding(end = Dimens.card),
        Arrangement.spacedBy(12.dp),
        Alignment.CenterVertically,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            // Moving by screen reader is done with the buttons inside, so this isn't announced
            Box(handle.size(48.dp, 72.dp), Alignment.Center) { Icon(Icons.Default.DragIndicator, contentDescription = null, tint = quiet) }
            CategoryBadge(category, settings, 44.dp)
        }
        Column(Modifier.weight(1f).padding(vertical = Dimens.related)) {
            Text(category.name, style = MaterialTheme.typography.titleMedium)
            SoftText("${plural(foods, "food", "foods")} · ${courseOf(category).title}")
        }
        Icon(if (open) Icons.Default.ExpandLess else Icons.Default.ExpandMore, contentDescription = null, tint = quiet)
    }
}

@Composable
private fun CategoryEditor(
    category: Category,
    settings: PlannerSettings,
    foods: Int,
    onChange: (Category) -> Unit,
    onMove: (Int) -> Unit,
    onDelete: () -> Unit,
    onDone: () -> Unit,
) {
    var name by rememberSaveable { mutableStateOf(category.name) }
    val clean = name.trim()
    val clashes = settings.categories.any { it.id != category.id && it.name.equals(clean, ignoreCase = true) }
    val index = settings.categories.indexOf(category)

    // The name is saved on the way out, however that happens, so half a name is never shared
    var deleted by remember { mutableStateOf(false) }
    val saveName by rememberUpdatedState {
        if (!deleted && clean.isNotEmpty() && !clashes && clean != category.name) onChange(category.copy(name = clean))
    }
    DisposableEffect(Unit) { onDispose { saveName() } }

    Column(Modifier.padding(Dimens.card), Arrangement.spacedBy(Dimens.related)) {
        TextInput("Name", name, { name = it }, maxLength = 40)
        if (clashes) {
            Text(
                "You already have one called that.",
                Modifier.semantics { liveRegion = LiveRegionMode.Assertive },
                color = MaterialTheme.colorScheme.error,
            )
        }
        IconChoice(iconOf(category)) { onChange(category.copy(icon = it.id)) }
        ColourChoice(colourOf(category, settings)) { onChange(category.copy(colour = it)) }
        Picker(
            "Part of the meal", courseOf(category), Course.entries.map { it to it.title },
            { onChange(category.copy(course = it.id)) }, Modifier.fillMaxWidth().padding(top = Dimens.line),
        )
        CheckRow("Raw meat or fish, so prep it last", category.raw, { onChange(category.copy(raw = it)) })
        Row(horizontalArrangement = Arrangement.spacedBy(Dimens.related)) {
            OutlinedButton(onClick = { onMove(-1) }, enabled = index > 0) { Text("Move up") }
            OutlinedButton(onClick = { onMove(1) }, enabled = index < settings.categories.lastIndex) { Text("Move down") }
        }
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            val used = if (foods > 0) "Used by ${plural(foods, "food", "foods")}. " else ""
            ConfirmButton("Delete", "${used}Delete ${category.name}?", { deleted = true; onDelete() })
            Button(onClick = onDone, enabled = clean.isNotEmpty() && !clashes) { Text("Done") }
        }
    }
}

/** The icons a category can have. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun IconChoice(chosen: CategoryIcon, onChoose: (CategoryIcon) -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Text("Icon: ${chosen.label.lowercase()}", Modifier.padding(top = Dimens.line), style = MaterialTheme.typography.titleSmall)
    FlowRow(Modifier.fillMaxWidth().selectableGroup()) {
        CategoryIcon.entries.forEach { icon ->
            val on = icon == chosen
            Box(
                Modifier.size(48.dp)
                    .semantics { contentDescription = icon.label }
                    .selectable(on, role = Role.RadioButton) { onChoose(icon) },
                Alignment.Center,
            ) {
                Box(Modifier.size(42.dp).background(if (on) scheme.primaryContainer else Color.Transparent, CircleShape), Alignment.Center) {
                    Icon(CategoryIcons[icon], contentDescription = null, Modifier.size(28.dp), tint = if (on) scheme.onPrimaryContainer else scheme.onSurface)
                }
                if (on) {
                    Box(Modifier.align(Alignment.TopEnd).size(18.dp).background(scheme.onPrimaryContainer, CircleShape), Alignment.Center) {
                        Icon(Icons.Default.Check, contentDescription = null, Modifier.size(14.dp), tint = scheme.primaryContainer)
                    }
                }
            }
        }
    }
}

/** The colours a category can have, as swatches. [swatch] draws one, ticked if it's the chosen one. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ColourChoice(
    chosen: String,
    swatch: @Composable (key: String, ticked: Boolean) -> Unit = { key, ticked -> PlainSwatch(key, ticked) },
    onChoose: (String) -> Unit,
) {
    Text("Colour: $chosen", Modifier.padding(top = Dimens.line), style = MaterialTheme.typography.titleSmall)
    FlowRow(Modifier.fillMaxWidth().selectableGroup(), maxItemsInEachRow = 5) {
        PlannerColors.categories.keys.forEach { key ->
            val on = key == chosen
            Box(
                Modifier.size(48.dp)
                    .semantics { contentDescription = key }
                    .selectable(on, role = Role.RadioButton) { onChoose(key) },
                Alignment.Center,
            ) {
                swatch(key, on)
            }
        }
    }
}

@Composable
private fun PlainSwatch(key: String, ticked: Boolean) {
    val colour = PlannerColors.categories.getValue(key)
    Box(Modifier.size(36.dp).background(colour, CircleShape).border(1.dp, MaterialTheme.colorScheme.outline, CircleShape), Alignment.Center) {
        if (ticked) Icon(Icons.Default.Check, contentDescription = null, tint = PlannerColors.onColour)
    }
}
