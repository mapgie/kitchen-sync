package com.mapgie.kitchensync.ui.screens.cook

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.mapgie.kitchensync.alarm.MAX_NAME
import com.mapgie.kitchensync.data.model.ApplianceJob
import com.mapgie.kitchensync.data.model.Meal
import com.mapgie.kitchensync.data.model.OneOff
import com.mapgie.kitchensync.data.model.PlannerData
import com.mapgie.kitchensync.engine.StepPlace
import com.mapgie.kitchensync.engine.PlaceNote
import com.mapgie.kitchensync.engine.clockTime
import com.mapgie.kitchensync.engine.hasStarted
import com.mapgie.kitchensync.engine.nearest
import com.mapgie.kitchensync.engine.noteAbout
import com.mapgie.kitchensync.engine.placesFor
import com.mapgie.kitchensync.engine.planMeal
import com.mapgie.kitchensync.engine.timesOf
import com.mapgie.kitchensync.ui.components.ConfirmButton
import com.mapgie.kitchensync.ui.components.FilledFilterChip
import com.mapgie.kitchensync.ui.components.FormScreen
import com.mapgie.kitchensync.ui.components.NumberInput
import com.mapgie.kitchensync.ui.components.Section
import com.mapgie.kitchensync.ui.components.Segmented
import com.mapgie.kitchensync.ui.components.SmallNumber
import com.mapgie.kitchensync.ui.components.SoftText
import com.mapgie.kitchensync.ui.components.TextInput
import com.mapgie.kitchensync.ui.components.TimeDropdowns
import com.mapgie.kitchensync.ui.planner.day
import com.mapgie.kitchensync.ui.theme.Dimens
import java.time.LocalDateTime

private enum class StepWhen(val title: String) { SERVE("To serve"), NOW("Start now"), TIME("Pick a time") }

private val LENGTHS = listOf(5, 10, 15, 20, 30, 45)

/** Adds a step to [meal] only, or changes [changing]. Everything already in the plan stays where it is. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AddStepScreen(
    data: PlannerData,
    meal: Meal,
    changing: OneOff?,
    onSave: (OneOff) -> Unit,
    onRemove: (OneOff) -> Unit,
    onClose: () -> Unit,
    now: LocalDateTime = remember { LocalDateTime.now() },
) {
    val kitchen = data.settings.kitchen
    // Without the step itself, or it would be in its own way
    val plan = remember(meal, data) {
        planMeal(meal.copy(oneOffs = meal.oneOffs.filter { it.id != changing?.id }), data.foods.associateBy { it.id }, data.settings)
    }
    val places = placesFor(meal, kitchen)
    val minuteNow = now.hour * 60 + now.minute

    var name by rememberSaveable { mutableStateOf(changing?.name.orEmpty()) }
    var minutes by rememberSaveable { mutableIntStateOf(changing?.minutes ?: 20) }
    var place by rememberSaveable { mutableIntStateOf(places.indexOfFirst { changing != null && it.job == changing.job && it.appliance == changing.appliance }) }
    var temp by rememberSaveable { mutableStateOf(changing?.temp) }
    var whenever by rememberSaveable { mutableStateOf(if (changing?.start != null) StepWhen.NOW else if (changing?.ready != null) StepWhen.TIME else StepWhen.SERVE) }
    var ready by rememberSaveable { mutableIntStateOf(changing?.ready ?: plan.serve) }
    var problem by rememberSaveable { mutableStateOf<String?>(null) }

    val chosen = places.getOrNull(place)
    val started = changing != null && meal.hasStarted(changing)
    /** The step as it would be in [place]. A cold oven heats up before anything goes in. */
    fun stepIn(place: StepPlace?): Pair<OneOff, PlaceNote?> {
        val step = OneOff(
            changing?.id.orEmpty(), name.trim(), minutes, place?.job, place?.appliance,
            start = (changing?.start ?: minuteNow).takeIf { whenever == StepWhen.NOW },
            ready = ready.takeIf { whenever == StepWhen.TIME },
        )
        if (place == null) return step to null
        val (from, to) = plan.timesOf(step, meal, kitchen)
        val note = noteAbout(plan, place, from, to, kitchen)
        val hot = if (place.job == ApplianceJob.BAKE) plan.ovens.getOrNull(place.appliance ?: -1)?.temp else null
        val isNew = changing?.start == null || changing.job != place.job || changing.appliance != place.appliance
        val heating = note.cold && step.start != null && isNew
        return step.copy(
            temp = if (note.cold) temp else hot,
            start = if (heating) (minuteNow + kitchen.preheat).mod(24 * 60) else step.start,
        ) to note
    }

    /** What adding [step] will do, said before it's added. */
    fun result(step: OneOff, note: PlaceNote?): List<String> {
        val (from, to) = plan.timesOf(step, meal, kitchen)
        fun at(before: Int) = clockTime(plan.serve, before)
        val begins = from + if (note?.cold == true) kitchen.preheat else 0
        val isPast = meal.day() == now.toLocalDate() && begins > nearest(plan.serve - minuteNow)
        return listOfNotNull(
            if (note?.cold == true) "Preheat at ${at(begins)}" else null,
            if (step.job == null) "Start at ${at(from)}, done at ${at(to)}" else "In at ${at(from)}, out at ${at(to)}",
            if (isPast) "It’s too late for that. Start now instead." else null,
            if (to < plan.end) "That’s after you serve at ${at(plan.end)}." else null,
        )
    }

    FormScreen(
        title = if (changing == null) "Add a step" else "Change step",
        saveLabel = if (changing == null) "Add to this meal" else "Save",
        problem = problem,
        onSave = {
            val (step, note) = if (started) changing!!.copy(name = name.trim(), minutes = minutes) to null else stepIn(chosen)
            problem = when {
                step.name.isEmpty() -> "Give it a name first."
                chosen == null && !started -> "Choose where it goes."
                note?.cold == true && temp == null -> "Add a temperature for ${chosen!!.name.replaceFirstChar { it.lowercaseChar() }}."
                else -> null
            }
            if (problem == null) { onSave(step); onClose() }
        },
        onCancel = onClose,
        more = { changing?.let { ConfirmButton("Remove", "Remove this step?", { onRemove(it); onClose() }) } },
    ) {
        TextInput("What is it?", name, { name = it }, placeholder = "Leftover fillet", maxLength = MAX_NAME)
        Section("How long?") {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(Dimens.related)) {
                LENGTHS.forEach { length -> FilledFilterChip(minutes == length, "$length min", { minutes = length }) }
                SmallNumber("Minutes", minutes, 1..999, { minutes = it })
            }
        }
        if (started) {
            SoftText("It has already started, so where it is and when it went in stay as they are.")
            return@FormScreen
        }
        Section("When?") {
            Segmented(StepWhen.entries.map { it to it.title }, whenever, { whenever = it })
            if (whenever == StepWhen.TIME) {
                Text("Ready at")
                TimeDropdowns(ready, { ready = it })
            }
        }
        Section("Where?") {
            Column(Modifier.selectableGroup(), Arrangement.spacedBy(Dimens.related)) {
                places.forEachIndexed { n, one ->
                    val (step, note) = stepIn(one)
                    PlaceRow(one, note, n == place, if (n == place) result(step, note) else emptyList()) { place = n }
                    if (n == place && note?.cold == true) {
                        NumberInput("Temperature, °C", temp, { temp = it?.takeIf { t -> t > 0 } }, Modifier.width(200.dp), whole = true)
                    }
                }
            }
        }
    }
}

/** One place it could go, and how that place is doing at the time. A big target, for messy hands. */
@Composable
private fun PlaceRow(place: StepPlace, note: PlaceNote?, on: Boolean, result: List<String>, onChoose: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val shape = MaterialTheme.shapes.medium
    Row(
        Modifier.fillMaxWidth().heightIn(min = 60.dp).clip(shape)
            .background(if (on) scheme.primaryContainer else scheme.surfaceContainer)
            .border(if (on) 1.5.dp else 0.dp, if (on) scheme.primary else scheme.surfaceContainer, shape)
            .selectable(on, role = Role.RadioButton, onClick = onChoose)
            .padding(horizontal = Dimens.card, vertical = Dimens.related),
        Arrangement.spacedBy(Dimens.cardGap),
        Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(place.name, style = MaterialTheme.typography.titleMedium, color = if (on) scheme.onPrimaryContainer else scheme.onSurface)
            Row(horizontalArrangement = Arrangement.spacedBy(Dimens.line), verticalAlignment = Alignment.CenterVertically) {
                val soft = if (on) scheme.onPrimaryContainer else scheme.onSurfaceVariant
                if (note?.worry == true) Icon(Icons.Default.WarningAmber, contentDescription = "Check", Modifier.size(18.dp), tint = soft)
                Text(note?.text.orEmpty(), style = MaterialTheme.typography.bodyMedium, color = soft)
            }
            Column(Modifier.semantics { liveRegion = LiveRegionMode.Polite }) {
                result.forEach { Text(it, style = MaterialTheme.typography.titleMedium, color = scheme.onPrimaryContainer) }
            }
        }
        if (on) Icon(Icons.Default.Check, contentDescription = null, tint = scheme.onPrimaryContainer)
    }
}
