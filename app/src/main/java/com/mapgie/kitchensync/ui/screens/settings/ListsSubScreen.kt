package com.mapgie.kitchensync.ui.screens.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.AlertDialog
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.mapgie.kitchensync.data.model.Category
import com.mapgie.kitchensync.data.model.CookMethod
import com.mapgie.kitchensync.data.model.Food
import com.mapgie.kitchensync.data.model.MethodKind
import com.mapgie.kitchensync.data.model.NamedItem
import com.mapgie.kitchensync.data.model.PlannerData
import com.mapgie.kitchensync.data.planner.PlannerRepository.Companion.newId
import com.mapgie.kitchensync.ui.components.AppCard
import com.mapgie.kitchensync.ui.components.CheckRow
import com.mapgie.kitchensync.ui.components.ColourLabel
import com.mapgie.kitchensync.ui.components.ConfirmButton
import com.mapgie.kitchensync.ui.components.Picker
import com.mapgie.kitchensync.ui.components.Section
import com.mapgie.kitchensync.ui.components.SoftText
import com.mapgie.kitchensync.ui.components.TextInput
import com.mapgie.kitchensync.ui.planner.Course
import com.mapgie.kitchensync.ui.planner.PlannerViewModel
import com.mapgie.kitchensync.ui.planner.colourOf
import com.mapgie.kitchensync.ui.planner.courseOf
import com.mapgie.kitchensync.ui.planner.plural
import com.mapgie.kitchensync.ui.planner.tagCounts
import com.mapgie.kitchensync.ui.planner.tagFrom
import com.mapgie.kitchensync.ui.theme.Dimens
import com.mapgie.kitchensync.ui.theme.PlannerColors

private val KINDS = listOf(
    MethodKind.OVEN to "Oven",
    MethodKind.GRILL to "Grill",
    MethodKind.HOB to "Hob",
    MethodKind.MICROWAVE to "Microwave",
    MethodKind.OTHER to "Other",
    MethodKind.NONE to "No cooking",
)

private fun <T> List<T>.replace(old: T, new: T) = if (old in this) map { if (it == old) new else it } else this + new

@Composable
fun ListsSubScreen(data: PlannerData, viewModel: PlannerViewModel, onBack: () -> Unit) {
    // What's being edited, as a dialog that knows how to save itself
    var editing by remember { mutableStateOf<(@Composable (close: () -> Unit) -> Unit)?>(null) }
    val settings = data.settings
    fun usedBy(test: (Food) -> Boolean) = data.foods.count(test)

    SettingsSubScreenScaffold("Lists and tags", onBack) { padding ->
        LazyColumn(
            Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(28.dp),
        ) {
            item {
                ItemList("Food categories", settings.categories, { it.name }, { c -> usedBy { it.category == c.id } }, onEdit = { category ->
                    editing = { close -> CategoryDialog(category, data, viewModel, close) }
                }, describe = { category ->
                    ColourLabel(courseOf(category).title, PlannerColors.categories.getValue(colourOf(category, settings)))
                })
            }
            item {
                ItemList("Cooking methods", settings.methods, { it.name }, { m -> usedBy { f -> f.cook.any { it.method == m.id } } }, onEdit = { method ->
                    editing = { close -> MethodDialog(method, data, viewModel, close) }
                }, describe = { method -> SoftText(KINDS.first { it.first == method.kind }.second) })
            }
            item {
                ItemList("Prep jobs", settings.preps, { it.name }, { p -> usedBy { f -> f.prep.any { it.what == p.name } } }, onEdit = { prep ->
                    editing = { close ->
                        NamedDialog(
                            "prep job", prep, settings.preps, usedBy { f -> f.prep.any { it.what == prep?.name } }, close,
                            onSave = { new ->
                                val changed = settings.copy(preps = prep?.let { settings.preps.replace(it, new) } ?: (settings.preps + new))
                                if (prep == null) viewModel.saveSettings(changed) else viewModel.renamePrep(changed, prep.name, new.name)
                            },
                            onDelete = { viewModel.saveSettings(settings.copy(preps = settings.preps - it)) },
                            waits = true,
                        )
                    }
                })
            }
            item {
                ItemList("Finishing jobs", settings.finishes, { it.name }, { p -> usedBy { f -> f.finish.any { it.what == p.name } } }, onEdit = { finish ->
                    editing = { close ->
                        NamedDialog(
                            "finishing job", finish, settings.finishes, usedBy { f -> f.finish.any { it.what == finish?.name } }, close,
                            onSave = { new ->
                                val changed = settings.copy(finishes = finish?.let { settings.finishes.replace(it, new) } ?: (settings.finishes + new))
                                if (finish == null) viewModel.saveSettings(changed) else viewModel.renameFinish(changed, finish.name, new.name)
                            },
                            onDelete = { viewModel.saveSettings(settings.copy(finishes = settings.finishes - it)) },
                        )
                    }
                })
            }
            item {
                val tags = tagCounts(data)
                ItemList("Tags", tags, { it.first }, { it.second }, help = "Tags are made when you add foods.", canAdd = false, onEdit = { tag ->
                    if (tag != null) editing = { close -> TagDialog(tag.first, tag.second, tags.map { it.first }, data, viewModel, close) }
                }, describe = { (tag, _) -> SoftText(settings.tagGroups.find { it.id == settings.tagIn[tag] }?.name ?: "Not sorted yet") })
            }
            item {
                ItemList("Tag categories", settings.tagGroups, { it.name }, { g -> settings.tagIn.count { it.value == g.id } }, unit = "tag" to "tags", onEdit = { group ->
                    editing = { close ->
                        NamedDialog(
                            "tag category", group, settings.tagGroups, 0, close,
                            onSave = { new -> viewModel.saveSettings(settings.copy(tagGroups = group?.let { settings.tagGroups.replace(it, new) } ?: (settings.tagGroups + new))) },
                            onDelete = { viewModel.saveSettings(settings.copy(tagGroups = settings.tagGroups - it)) },
                        )
                    }
                })
            }
        }
    }
    editing?.let { dialog -> dialog { editing = null } }
}

/** A list with an edit button on each row. [onEdit] gets null to add a new one. */
@Composable
private fun <T> ItemList(
    title: String,
    items: List<T>,
    name: (T) -> String,
    uses: (T) -> Int,
    onEdit: (T?) -> Unit,
    help: String? = null,
    canAdd: Boolean = true,
    unit: Pair<String, String> = "food" to "foods",
    describe: (@Composable (T) -> Unit)? = null,
) {
    Section(title, help = help) {
        if (items.isEmpty()) {
            SoftText("None yet.")
        } else {
            AppCard {
                items.forEachIndexed { i, item ->
                    if (i > 0) HorizontalDivider()
                    Row(Modifier.padding(start = 16.dp, end = 4.dp, top = 6.dp, bottom = 6.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                        Column(Modifier.weight(1f), Arrangement.spacedBy(4.dp)) {
                            Text(name(item), style = MaterialTheme.typography.bodyLarge)
                            describe?.invoke(item)
                        }
                        SoftText(plural(uses(item), unit.first, unit.second))
                        TextButton({ onEdit(item) }, Modifier.semantics { contentDescription = "Edit ${name(item)}" }) { Text("Edit") }
                    }
                }
            }
        }
        if (canAdd) OutlinedButton(onClick = { onEdit(null) }) { Text("Add") }
    }
}

/** Name, any other [fields], and Save. [taken] are names already in use by others. */
@Composable
private fun ItemDialog(
    what: String,
    initial: String?,
    taken: List<String>,
    uses: Int,
    onSave: (String) -> Unit,
    onDelete: () -> Unit,
    onClose: () -> Unit,
    clean: (String) -> String = String::trim,
    fields: @Composable ColumnScope.() -> Unit = {},
) {
    var name by remember { mutableStateOf(initial.orEmpty()) }
    val clashes = taken.any { it != initial && it.equals(clean(name), ignoreCase = true) }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(if (initial == null) "New $what" else "Edit $what", style = MaterialTheme.typography.titleLarge) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) {
                TextInput("Name", name, { name = it }, maxLength = 40)
                if (clashes) {
                    Text(
                        "You already have one called that.",
                        Modifier.semantics { liveRegion = LiveRegionMode.Assertive },
                        color = MaterialTheme.colorScheme.error,
                    )
                }
                fields()
                if (initial != null) {
                    val used = if (uses > 0) "Used by ${plural(uses, "food", "foods")}. " else ""
                    ConfirmButton("Delete", "${used}Delete $initial?", { onDelete(); onClose() })
                }
            }
        },
        confirmButton = {
            Button(onClick = { onSave(clean(name)); onClose() }, enabled = clean(name).isNotEmpty() && !clashes) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onClose) { Text("Cancel") } },
    )
}

@Composable
private fun CategoryDialog(category: Category?, data: PlannerData, viewModel: PlannerViewModel, onClose: () -> Unit) {
    val settings = data.settings
    var draft by remember { mutableStateOf(category ?: Category("", "")) }
    ItemDialog(
        "food category", category?.name, settings.categories.map { it.name }, data.foods.count { it.category == category?.id },
        onSave = { name ->
            val saved = draft.copy(id = draft.id.ifEmpty { newId(name) }, name = name)
            viewModel.saveSettings(settings.copy(categories = category?.let { settings.categories.replace(it, saved) } ?: (settings.categories + saved)))
        },
        onDelete = { category?.let { viewModel.saveSettings(settings.copy(categories = settings.categories - it)) } },
        onClose = onClose,
    ) {
        Picker("Part of the meal", courseOf(draft), Course.entries.map { it to it.title }, { draft = draft.copy(course = it.id) }, Modifier.fillMaxWidth())
        ColourChoice(category?.let { colourOf(draft, settings) } ?: draft.colour) { draft = draft.copy(colour = it) }
        CheckRow("Raw meat or fish, so prep it last", draft.raw, { draft = draft.copy(raw = it) })
    }
}

/** The colours a category can have, as swatches. With none chosen, one is picked automatically. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ColourChoice(chosen: String, onChoose: (String) -> Unit) {
    val name = chosen.ifEmpty { "chosen for you" }
    Text("Colour: $name", Modifier.padding(top = Dimens.line), style = MaterialTheme.typography.titleSmall)
    FlowRow(Modifier.fillMaxWidth().selectableGroup(), maxItemsInEachRow = 5) {
        PlannerColors.categories.forEach { (key, colour) ->
            val on = key == chosen
            Box(
                Modifier.size(48.dp)
                    .semantics { contentDescription = key }
                    .selectable(on, role = Role.RadioButton) { onChoose(key) },
                Alignment.Center,
            ) {
                Box(Modifier.size(36.dp).background(colour, CircleShape).border(1.dp, MaterialTheme.colorScheme.outline, CircleShape), Alignment.Center) {
                    if (on) Icon(Icons.Default.Check, contentDescription = null, tint = PlannerColors.onColour)
                }
            }
        }
    }
}

@Composable
private fun MethodDialog(method: CookMethod?, data: PlannerData, viewModel: PlannerViewModel, onClose: () -> Unit) {
    val settings = data.settings
    var kind by remember { mutableStateOf(method?.kind ?: MethodKind.OTHER) }
    ItemDialog(
        "cooking method", method?.name, settings.methods.map { it.name }, data.foods.count { f -> f.cook.any { it.method == method?.id } },
        onSave = { name ->
            val saved = CookMethod(method?.id ?: newId(name), name, kind)
            viewModel.saveSettings(settings.copy(methods = method?.let { settings.methods.replace(it, saved) } ?: (settings.methods + saved)))
        },
        onDelete = { method?.let { viewModel.saveSettings(settings.copy(methods = settings.methods - it)) } },
        onClose = onClose,
    ) {
        Picker("What it uses", kind, KINDS, { kind = it }, Modifier.fillMaxWidth())
    }
}

@Composable
private fun NamedDialog(
    what: String,
    item: NamedItem?,
    all: List<NamedItem>,
    uses: Int,
    onClose: () -> Unit,
    onSave: (NamedItem) -> Unit,
    onDelete: (NamedItem) -> Unit,
    waits: Boolean = false,
) {
    var wait by remember { mutableStateOf(item?.wait ?: false) }
    ItemDialog(
        what, item?.name, all.map { it.name }, uses,
        onSave = { name -> onSave(NamedItem(item?.id ?: newId(name), name, wait)) },
        onDelete = { item?.let(onDelete) },
        onClose = onClose,
    ) {
        if (waits) CheckRow("It’s just waiting, hands free", wait, { wait = it })
    }
}

@Composable
private fun TagDialog(tag: String, uses: Int, all: List<String>, data: PlannerData, viewModel: PlannerViewModel, onClose: () -> Unit) {
    val settings = data.settings
    var group by remember { mutableStateOf(settings.tagIn[tag].orEmpty()) }
    ItemDialog(
        "tag", tag, all, uses,
        onSave = { name -> viewModel.changeTag(tag, name, group) },
        onDelete = { viewModel.deleteTag(tag) },
        onClose = onClose,
        clean = ::tagFrom,
    ) {
        Picker("Tag category", group, listOf("" to "Not sorted") + settings.tagGroups.map { it.id to it.name }, { group = it }, Modifier.fillMaxWidth())
    }
}
