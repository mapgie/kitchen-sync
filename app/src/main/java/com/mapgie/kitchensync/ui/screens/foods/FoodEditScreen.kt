package com.mapgie.kitchensync.ui.screens.foods

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SuggestionChip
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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.mapgie.kitchensync.data.model.AltTemp
import com.mapgie.kitchensync.data.model.Category
import com.mapgie.kitchensync.data.model.CookMethod
import com.mapgie.kitchensync.data.model.CookStep
import com.mapgie.kitchensync.data.model.FinishStep
import com.mapgie.kitchensync.data.model.Food
import com.mapgie.kitchensync.data.model.MethodKind
import com.mapgie.kitchensync.data.model.NamedItem
import com.mapgie.kitchensync.data.model.PlannerData
import com.mapgie.kitchensync.data.model.PlannerSettings
import com.mapgie.kitchensync.data.model.PrepStep
import com.mapgie.kitchensync.data.model.SpecialFrom
import com.mapgie.kitchensync.data.model.SpecialStep
import com.mapgie.kitchensync.data.planner.PlannerRepository
import com.mapgie.kitchensync.engine.contentsText
import com.mapgie.kitchensync.ui.components.AppCard
import com.mapgie.kitchensync.ui.components.BowlPicture
import com.mapgie.kitchensync.ui.components.CheckRow
import com.mapgie.kitchensync.ui.components.ConfirmButton
import com.mapgie.kitchensync.ui.components.FavouriteButton
import com.mapgie.kitchensync.ui.components.FormScreen
import com.mapgie.kitchensync.ui.components.NameDialog
import com.mapgie.kitchensync.ui.components.NumberInput
import com.mapgie.kitchensync.ui.components.Picker
import com.mapgie.kitchensync.ui.components.RemovableCard
import com.mapgie.kitchensync.ui.components.Section
import com.mapgie.kitchensync.ui.components.SoftText
import com.mapgie.kitchensync.ui.components.TextInput
import com.mapgie.kitchensync.ui.planner.PlannerViewModel
import com.mapgie.kitchensync.ui.planner.degrees
import com.mapgie.kitchensync.ui.planner.kind
import com.mapgie.kitchensync.ui.planner.numberText
import com.mapgie.kitchensync.ui.planner.stepChoices
import com.mapgie.kitchensync.ui.planner.tagCounts
import com.mapgie.kitchensync.ui.planner.tagFrom
import com.mapgie.kitchensync.ui.theme.Dimens
import kotlin.math.roundToInt

private fun <T> List<T>.with(index: Int, item: T) = mapIndexed { i, old -> if (i == index) item else old }
private fun <T> List<T>.without(index: Int) = filterIndexed { i, _ -> i != index }

@Composable
fun FoodEditScreen(data: PlannerData, viewModel: PlannerViewModel, onClose: () -> Unit) {
    val food = viewModel.foodDraft ?: return
    val change = { edited: Food -> viewModel.foodDraft = edited }
    var problem by rememberSaveable { mutableStateOf<String?>(null) }
    val settings = data.settings

    FormScreen(
        title = if (food.id.isEmpty()) "Add a food" else "Edit food",
        saveLabel = "Save food",
        problem = problem,
        onSave = {
            problem = viewModel.saveFood()
            if (problem == null) onClose()
        },
        onCancel = { viewModel.foodDraft = null; onClose() },
        more = {
            if (food.id.isNotEmpty()) {
                TextButton(onClick = viewModel::copyFood) { Text("Duplicate") }
                ConfirmButton("Delete", "Delete this food?", { viewModel.deleteFood(food.id); onClose() })
            }
        },
        beside = {
            // The saved food's, as it changes straight away and not on Save
            data.foods.find { it.id == food.id }?.let { saved ->
                FavouriteButton(saved.name, saved.favourite, { viewModel.setFavouriteFood(saved.id, it) })
            }
        },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            TextInput("Name", food.name, { change(food.copy(name = it)) }, placeholder = "Roast carrots")
            PickerWithNew(
                "Category", "New category", food.category, settings.categories.map { it.id to it.name },
                { change(food.copy(category = it)) },
            ) { name ->
                val existing = settings.categories.find { it.name.equals(name, ignoreCase = true) }
                existing?.id ?: PlannerRepository.newId(name).also {
                    viewModel.saveSettings(settings.copy(categories = settings.categories + Category(it, name)))
                }
            }
            Tags(data, food, change)
        }
        BowlSection(food, settings, change)
        PrepSection(food, settings, viewModel, change)
        CookSection(food, settings, viewModel, change)
        SpecialSection(food, settings, change)
        FinishSection(food, settings, viewModel, change)
        Section("How far it goes", help = "The planner uses this to tell you how much of the pack to cook.") {
            Pair2 {
                NumberInput("One pack lasts (meals)", food.lasts, { change(food.copy(lasts = it?.takeIf { n -> n > 0 })) }, Modifier.weight(1f), whole = true)
                NumberInput("For how many people", food.feeds, { change(food.copy(feeds = it?.takeIf { n -> n > 0 })) }, Modifier.weight(1f), whole = true)
            }
        }
        FittingIn(data, food, change)
    }
}

/** Two fields side by side. */
@Composable
private fun Pair2(content: @Composable RowScope.() -> Unit) {
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp), content = content)
}

/** A picker that can also add to the list it shows. [onNew] returns the value to choose. */
@Composable
private fun PickerWithNew(
    label: String,
    newTitle: String,
    value: String,
    options: List<Pair<String, String>>,
    onChange: (String) -> Unit,
    onNew: (String) -> String,
) {
    var naming by rememberSaveable { mutableStateOf(false) }
    // A new name is chosen before the list it was added to has caught up
    var justAdded by remember { mutableStateOf<Pair<String, String>?>(null) }
    val shown = options + listOfNotNull(justAdded?.takeIf { added -> options.none { it.first == added.first } })
    Picker(label, value, shown, onChange, Modifier.fillMaxWidth(), onAddNew = { naming = true })
    if (naming) {
        NameDialog(newTitle, onDone = { name ->
            val id = onNew(name)
            justAdded = id to name
            onChange(id)
            naming = false
        }, onDismiss = { naming = false })
    }
}

/** Prep and finishing jobs are saved in a food by name, so one that has left the list still shows. */
private fun jobOptions(list: List<NamedItem>, current: String) =
    (list.map { it.name } + current).filter { it.isNotEmpty() }.distinct().map { it to it }

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Tags(data: PlannerData, food: Food, change: (Food) -> Unit) {
    var typed by rememberSaveable { mutableStateOf("") }
    fun add(text: String) {
        val tags = text.split(",").map(::tagFrom).filter { it.isNotEmpty() }
        change(food.copy(tags = (food.tags + tags).distinct()))
    }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        food.tags.forEach { tag ->
            InputChip(
                true, { change(food.copy(tags = food.tags - tag)) }, { Text("$tag ×") },
                Modifier.semantics { contentDescription = "Remove tag $tag" },
            )
        }
        tagCounts(data).map { it.first }.filter { it !in food.tags }.take(8).forEach { tag ->
            SuggestionChip({ add(tag) }, { Text("+ $tag") }, Modifier.semantics { contentDescription = "Add tag $tag" })
        }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        OutlinedTextField(
            typed, { typed = it }, Modifier.weight(1f),
            label = { Text("New tag") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { add(typed); typed = "" }),
        )
        OutlinedButton({ add(typed); typed = "" }, enabled = typed.isNotBlank()) { Text("Add") }
    }
}

/** Each bowl is one of the food's prep jobs, worded from what goes in it. Only one is open at a time. */
@Composable
private fun BowlSection(food: Food, settings: PlannerSettings, change: (Food) -> Unit) {
    var open by rememberSaveable { mutableStateOf<Int?>(null) }
    val steps = stepChoices(food, settings)
    val bowls = food.prep.withIndex().filter { it.value.bowl != null }
    Section("Bowls", help = "For a recipe you weigh out first. Say what goes in each bowl and which cooking step uses it, and Cook shows the amounts at both.") {
        bowls.forEachIndexed { n, (i, prep) ->
            val number = n + 1
            fun edit(edited: PrepStep) = change(food.copy(prep = food.prep.with(i, edited)))
            if (open != i) {
                BowlRow(number, prep, steps.find { it.first == prep.usedIn }?.second) { open = i }
                return@forEachIndexed
            }
            RemovableCard("Bowl $number", { open = null; change(food.copy(prep = food.prep.without(i))) }, { BowlPicture(number, 40.dp) }) {
                TextInput(
                    "What goes in, one on each line", prep.bowl.orEmpty().joinToString("\n"), { edit(prep.copy(bowl = it.split("\n"))) },
                    placeholder = "200g plain flour", singleLine = false, maxLength = 600,
                )
                Picker(
                    "Used in", prep.usedIn?.takeIf { step -> steps.any { it.first == step } },
                    listOf(null to "No particular step") + steps, { edit(prep.copy(usedIn = it, later = prep.later && it != null)) }, Modifier.fillMaxWidth(),
                )
                NumberInput("Minutes to fill it", prep.minutes, { edit(prep.copy(minutes = it ?: 0.0)) }, Modifier.fillMaxWidth())
                if (prep.usedIn != null) CheckRow("Fill it later, just before that step", prep.later, { edit(prep.copy(later = it)) })
            }
        }
        OutlinedButton(onClick = {
            open = food.prep.size
            change(food.copy(prep = food.prep + PrepStep("", 2.0, bowl = listOf(""))))
        }) { Text("Add a bowl") }
    }
}

@Composable
private fun BowlRow(number: Int, prep: PrepStep, usedIn: String?, onOpen: () -> Unit) {
    AppCard {
        Row(Modifier.fillMaxWidth().padding(Dimens.card), Arrangement.spacedBy(Dimens.cardGap), Alignment.CenterVertically) {
            BowlPicture(number, 40.dp)
            Column(Modifier.weight(1f)) {
                Text(contentsText(prep.bowl.orEmpty().filter { it.isNotBlank() }).ifEmpty { "Empty" }, style = MaterialTheme.typography.titleMedium)
                usedIn?.let { SoftText(it + if (prep.later) ", filled just before" else "") }
            }
            TextButton(onOpen, Modifier.semantics { contentDescription = "Change bowl $number" }) { Text("Change") }
        }
    }
}

@Composable
private fun PrepSection(food: Food, settings: PlannerSettings, viewModel: PlannerViewModel, change: (Food) -> Unit) {
    Section("Prep", help = if (food.prep.any { it.bowl != null }) "Anything that doesn’t go in a bowl." else null) {
        food.prep.withIndex().filter { it.value.bowl == null }.forEachIndexed { n, (i, prep) ->
            fun edit(edited: PrepStep) = change(food.copy(prep = food.prep.with(i, edited)))
            RemovableCard("Prep ${n + 1}", { change(food.copy(prep = food.prep.without(i))) }) {
                PickerWithNew("Job", "New prep job", prep.what, jobOptions(settings.preps, prep.what), { what ->
                    edit(prep.copy(what = what, wait = settings.preps.find { it.name == what }?.wait ?: false))
                }) { name ->
                    if (settings.preps.none { it.name.equals(name, ignoreCase = true) }) {
                        viewModel.saveSettings(settings.copy(preps = settings.preps + NamedItem(PlannerRepository.newId(name), name)))
                    }
                    name
                }
                NumberInput("Minutes", prep.minutes, { edit(prep.copy(minutes = it ?: 0.0)) }, Modifier.fillMaxWidth())
                CheckRow("It’s just waiting, my hands are free", prep.wait, { edit(prep.copy(wait = it)) })
            }
        }
        OutlinedButton(onClick = { change(food.copy(prep = food.prep + PrepStep("", 5.0))) }) { Text("Add prep") }
    }
}

@Composable
private fun CookSection(food: Food, settings: PlannerSettings, viewModel: PlannerViewModel, change: (Food) -> Unit) {
    Section("Cooking", help = "Add a step for each stage, such as sear, then oven.") {
        food.cook.forEachIndexed { i, step ->
            fun edit(edited: CookStep) = change(food.copy(cook = food.cook.with(i, edited)))
            RemovableCard("Step ${i + 1}", { change(food.withCookSteps { it != i }) }) {
                PickerWithNew("Method", "New cooking method", step.method, settings.methods.map { it.id to it.name }, { edit(step.copy(method = it)) }) { name ->
                    val existing = settings.methods.find { it.name.equals(name, ignoreCase = true) }
                    existing?.id ?: PlannerRepository.newId(name).also {
                        viewModel.saveSettings(settings.copy(methods = settings.methods + CookMethod(it, name)))
                    }
                }
                if (step.method.isNotEmpty() && step.kind(settings) != MethodKind.NONE) CookFields(step, settings, ::edit)
            }
        }
        OutlinedButton(onClick = { change(food.copy(cook = food.cook + CookStep("", 0.0))) }) { Text("Add a cooking step") }
    }
}

@Composable
private fun CookFields(step: CookStep, settings: PlannerSettings, edit: (CookStep) -> Unit) {
    val kind = step.kind(settings)
    val minutesLabel = if (step.per100) "Minutes per 100g" else "Minutes"
    Pair2 {
        if (kind == MethodKind.OVEN) {
            NumberInput(
                "Temperature (${degrees(settings.kitchen)})", step.temp.toDoubleOrNull(),
                { edit(step.copy(temp = numberText(it))) }, Modifier.weight(1f), whole = true,
            )
        } else if (kind == MethodKind.GRILL) {
            TextInput("Heat", step.temp, { edit(step.copy(temp = it)) }, Modifier.weight(1f), placeholder = "medium")
        }
        NumberInput(minutesLabel, step.minutes.takeIf { it > 0 }, { edit(step.copy(minutes = it ?: 0.0)) }, Modifier.weight(1f))
    }
    CheckRow("Time depends on weight", step.per100, { edit(step.copy(per100 = it)) })
    if (kind == MethodKind.HOB || kind == MethodKind.OTHER) {
        CheckRow("I need to stand over it", step.stay, { edit(step.copy(stay = it)) })
    }
    TextInput("What you call it (optional)", step.label, { edit(step.copy(label = it)) }, placeholder = "Sear")
    TextInput("Note (optional)", step.note, { edit(step.copy(note = it)) }, placeholder = "Middle shelf, on a hot tray")
    if (kind == MethodKind.OVEN) {
        step.also.forEachIndexed { n, other ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                NumberInput("Or at °C", other.temp.takeIf { it > 0 }, { edit(step.copy(also = step.also.with(n, other.copy(temp = it ?: 0.0)))) }, Modifier.weight(1f), whole = true)
                NumberInput("Minutes", other.minutes.takeIf { it > 0 }, { edit(step.copy(also = step.also.with(n, other.copy(minutes = it ?: 0.0)))) }, Modifier.weight(1f))
                TextButton(
                    { edit(step.copy(also = step.also.without(n))) },
                    Modifier.semantics { contentDescription = "Remove temperature" },
                ) { Text("Remove") }
            }
        }
        TextButton(onClick = { edit(step.copy(also = step.also + AltTemp(0.0, 0.0))) }) { Text("Add another temperature") }
    }
}

@Composable
private fun SpecialSection(food: Food, settings: PlannerSettings, change: (Food) -> Unit) {
    val steps = stepChoices(food, settings)
    Section("Special instructions", help = "Things to do while it cooks, such as adding butter or turning.") {
        food.special.forEachIndexed { i, special ->
            fun edit(edited: SpecialStep) = change(food.copy(special = food.special.with(i, edited)))
            RemovableCard("Instruction ${i + 1}", { change(food.copy(special = food.special.without(i))) }) {
                TextInput("What to do", special.text, { edit(special.copy(text = it)) }, placeholder = "Add butter")
                if (steps.size > 1) {
                    Picker(
                        "Cooking step", special.step?.takeIf { step -> steps.any { it.first == step } },
                        listOf(null to "No particular step") + steps,
                        { edit(special.copy(step = it)) }, Modifier.fillMaxWidth(),
                    )
                }
                Picker(
                    "When", special.from,
                    listOf(
                        SpecialFrom.START to "Minutes from the start",
                        SpecialFrom.END to "Minutes from the end",
                        SpecialFrom.HALF to "Halfway through",
                        SpecialFrom.TIMES to "Evenly, this many times",
                    ),
                    { edit(special.copy(from = it)) }, Modifier.fillMaxWidth(),
                )
                if (special.from != SpecialFrom.HALF) {
                    NumberInput(
                        if (special.from == SpecialFrom.TIMES) "How many times" else "Minutes", special.at.toDouble(),
                        { edit(special.copy(at = it?.roundToInt() ?: 0)) }, Modifier.fillMaxWidth(), whole = true,
                    )
                }
            }
        }
        OutlinedButton(onClick = { change(food.copy(special = food.special + SpecialStep("", 5))) }) { Text("Add an instruction") }
    }
}

@Composable
private fun FinishSection(food: Food, settings: PlannerSettings, viewModel: PlannerViewModel, change: (Food) -> Unit) {
    Section("Finishing") {
        food.finish.forEachIndexed { i, finish ->
            fun edit(edited: FinishStep) = change(food.copy(finish = food.finish.with(i, edited)))
            RemovableCard("Finish ${i + 1}", { change(food.copy(finish = food.finish.without(i))) }) {
                PickerWithNew("Job", "New finishing job", finish.what, jobOptions(settings.finishes, finish.what), { edit(finish.copy(what = it)) }) { name ->
                    if (settings.finishes.none { it.name.equals(name, ignoreCase = true) }) {
                        viewModel.saveSettings(settings.copy(finishes = settings.finishes + NamedItem(PlannerRepository.newId(name), name)))
                    }
                    name
                }
                NumberInput("Minutes to wait (0 if none)", finish.minutes, { edit(finish.copy(minutes = it ?: 0.0)) }, Modifier.fillMaxWidth())
            }
        }
        OutlinedButton(onClick = { change(food.copy(finish = food.finish + FinishStep(""))) }) { Text("Add finishing") }
    }
}

@Composable
private fun FittingIn(data: PlannerData, food: Food, change: (Food) -> Unit) {
    fun usesOven(f: Food) = f.cook.any { it.kind(data.settings) == MethodKind.OVEN }
    Section("Fitting in with other foods") {
        NumberInput("Minutes it can wait once ready", food.hold.toDouble(), { change(food.copy(hold = it?.toInt() ?: 10)) }, Modifier.fillMaxWidth(), whole = true)
        if (food.cook.any { it.per100 }) {
            NumberInput("Usual weight (g)", food.weight, { change(food.copy(weight = it?.takeIf { n -> n > 0 })) }, Modifier.fillMaxWidth(), whole = true)
        }
        if (usesOven(food)) {
            Picker(
                "Shares a tray with", food.sharesWith,
                listOf("" to "Nothing, it has its own") + data.foods.filter { it.id != food.id && usesOven(it) }.map { it.id to it.name },
                { change(food.copy(sharesWith = it)) }, Modifier.fillMaxWidth(),
            )
        }
        Picker(
            "Where the times come from", food.basis,
            listOf("pack" to "The pack", "mine" to "What works for me", "guess" to "A guess, still to check"),
            { change(food.copy(basis = it)) }, Modifier.fillMaxWidth(),
        )
        TextInput("Notes", food.notes, { change(food.copy(notes = it)) }, singleLine = false, maxLength = 1000)
    }
}
