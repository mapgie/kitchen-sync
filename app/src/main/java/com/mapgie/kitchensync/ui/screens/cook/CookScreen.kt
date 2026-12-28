package com.mapgie.kitchensync.ui.screens.cook

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.mapgie.kitchensync.data.model.Meal
import com.mapgie.kitchensync.data.model.PlannerData
import com.mapgie.kitchensync.engine.MealPlan
import com.mapgie.kitchensync.engine.PlanBar
import com.mapgie.kitchensync.engine.PlanJob
import com.mapgie.kitchensync.engine.clockTime
import com.mapgie.kitchensync.engine.nearest
import com.mapgie.kitchensync.engine.planMeal
import com.mapgie.kitchensync.ui.components.ColourLabel
import com.mapgie.kitchensync.ui.components.ConfirmButton
import com.mapgie.kitchensync.ui.components.NumberInput
import com.mapgie.kitchensync.ui.components.Picker
import com.mapgie.kitchensync.ui.components.SoftText
import com.mapgie.kitchensync.ui.components.TimeDialog
import com.mapgie.kitchensync.ui.components.TimeDropdowns
import com.mapgie.kitchensync.ui.planner.PlannerViewModel
import com.mapgie.kitchensync.ui.planner.dayText
import com.mapgie.kitchensync.ui.planner.day
import com.mapgie.kitchensync.ui.planner.degrees
import com.mapgie.kitchensync.ui.planner.leftoversText
import com.mapgie.kitchensync.ui.planner.nextMeal
import com.mapgie.kitchensync.ui.planner.plural
import com.mapgie.kitchensync.ui.planner.sizeText
import com.mapgie.kitchensync.ui.theme.LocalChartColors
import kotlinx.coroutines.delay
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import kotlin.math.ceil

private const val SERVE_KEY = "serve"
private const val CHILL_KEY = "chill"

@Composable
fun CookScreen(data: PlannerData, viewModel: PlannerViewModel, onEditMeal: () -> Unit) {
    val now by produceState(LocalDateTime.now()) {
        while (true) {
            delay(5_000)
            value = LocalDateTime.now()
        }
    }
    val today = now.toLocalDate()
    val meal = data.meals.find { it.id == viewModel.cookingId } ?: nextMeal(data.meals, today)
    if (meal == null) {
        NothingToCook(onPlan = { viewModel.newMeal(); onEditMeal() })
        return
    }
    // Ticks don't change the plan, so ticking a job doesn't work it all out again
    val plan = remember(meal.copy(ticks = emptyMap()), data.foods, data.settings) {
        planMeal(meal, data.foods.associateBy { it.id }, data.settings)
    }
    CookPlan(data, meal, plan, now, viewModel, onEditMeal)
}

@Composable
private fun NothingToCook(onPlan: () -> Unit) {
    Column(Modifier.fillMaxSize().padding(24.dp), Arrangement.spacedBy(12.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) {
        Text("Nothing to cook yet", style = MaterialTheme.typography.headlineMedium)
        Text(
            "Put a meal together from your foods, and the timings show up here.",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Button(onClick = onPlan) { Text("Plan a meal") }
    }
}

/** Where the cook is in the plan. */
internal data class Progress(
    /** Minutes before serving, or null when it isn't time for this meal. */
    val left: Int?,
    /** The next job to do. */
    val next: PlanJob?,
    val text: String,
)

internal fun progress(plan: MealPlan, meal: Meal, now: LocalDateTime): Progress {
    val today = now.toLocalDate()
    val left = nearest(plan.serve - now.hour * 60 - now.minute)
        .takeIf { meal.day() == today && it in plan.end..plan.start }
    // Jobs whose time has passed are skipped, so it keeps up with someone who doesn't tick things off
    val next = left?.let { plan.jobs.firstOrNull { job -> job.before <= it && !job.keys.all { key -> meal.ticks[key] == true } } }
    val first = plan.jobs.firstOrNull()
    val text = when {
        next != null && left != null ->
            if (next.before == left) "Now: ${next.title}" else "Next, in ${left - next.before} min: ${next.title}"
        left != null -> "Everything’s done. Serve up."
        first == null -> "Add some foods to this meal."
        meal.day() == today && now.hour * 60 + now.minute > plan.serve -> "Serving time was ${meal.serve}."
        meal.day() == today -> "First job: ${first.title}"
        else -> "${dayText(meal.day(), today)}. First job: ${first.title}"
    }
    return Progress(left, next, text)
}

@Composable
private fun CookPlan(data: PlannerData, meal: Meal, plan: MealPlan, now: LocalDateTime, viewModel: PlannerViewModel, onEditMeal: () -> Unit) {
    val today = now.toLocalDate()
    val progress = progress(plan, meal, now)
    var selected by remember(meal.id) { mutableStateOf<String?>(null) }
    // The job whose real time is being entered, by its keys, because a new time makes new jobs
    var timing by rememberSaveable(meal.id) { mutableStateOf<String?>(null) }
    val leftovers = leftoversText(meal, today)

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
        item {
            Deck(data, meal, plan, today, progress, plan.bars.find { it.what == selected }, viewModel) { selected = it?.what }
        }
        item { BeforeYouStart(meal, plan, viewModel) }
        item { HowMuch(data, meal, plan, today) }
        if (plan.before.isNotEmpty()) {
            item {
                val done = plan.before.all { meal.ticks[it.key] == true }
                Heading("Prep to do first") { SoftText(if (done) "All done" else "About ${plural(plan.beforeTotal, "minute", "minutes")}") }
            }
            items(plan.before, key = { it.key }) { prep ->
                StepRow(
                    title = "${prep.name}: ${prep.what.replaceFirstChar { it.lowercaseChar() }}",
                    detail = if (prep.minutes > 0) "About ${prep.minutes} min" else "",
                    done = meal.ticks[prep.key] == true,
                    onTick = { viewModel.tick(meal.id, listOf(prep.key), it) },
                )
            }
        }
        item {
            Heading("What to do when") {
                Row {
                    TextButton(onClick = { viewModel.editMeal(meal); onEditMeal() }) { Text("Change meal") }
                    ConfirmButton("Start again", "Clear every tick and time for this meal?", { viewModel.restart(meal) })
                }
            }
            SoftText(
                "Tap a time to enter when you really did it. What follows from it will move.",
                Modifier.padding(horizontal = 16.dp).padding(bottom = 8.dp),
            )
        }
        items(plan.jobs, key = { it.id }) { job ->
            StepRow(
                title = job.title,
                detail = job.detail,
                done = job.keys.all { meal.ticks[it] == true },
                onTick = { viewModel.tick(meal.id, job.keys, it) },
                time = clockTime(plan.serve, job.before),
                onTime = { timing = job.id.takeIf { it != timing } },
                logged = job.logged,
                status = if (job != progress.next) null else if (job.before == progress.left) "Now" else "Next",
                oven = job.oven?.takeIf { plan.ovens.size > 1 }?.let { it to plan.ovens[it].name },
                timeEditor = if (timing != job.id) null else {
                    {
                        RealTime(
                            minuteOfDay = (plan.serve - job.before).mod(24 * 60),
                            logged = job.logged,
                            onLog = { viewModel.logTime(meal.id, job.keys, it); timing = null },
                            onCancel = { timing = null },
                        )
                    }
                },
            )
        }
        item {
            StepRow("Serve up", "", meal.ticks[SERVE_KEY] == true, { viewModel.tick(meal.id, listOf(SERVE_KEY), it) }, clockTime(plan.serve, plan.end))
        }
        if (leftovers != null) {
            item {
                StepRow("Chill the leftovers", leftovers, meal.ticks[CHILL_KEY] == true, { viewModel.tick(meal.id, listOf(CHILL_KEY), it) }, "After")
            }
        }
        item { Afterwards(data, meal, viewModel) }
    }
}

private val PlanJob.id get() = keys.joinToString("|")

/** Opens under a step to enter when it really happened. [onLog] gets null to take the time away again. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RealTime(minuteOfDay: Int, logged: Boolean, onLog: (Int?) -> Unit, onCancel: () -> Unit) {
    var time by rememberSaveable { mutableIntStateOf(minuteOfDay) }
    val intoView = remember { BringIntoViewRequester() }
    // A step near the bottom of the screen would otherwise open out of sight
    LaunchedEffect(Unit) { intoView.bringIntoView() }
    Surface(
        Modifier.fillMaxWidth().padding(start = 8.dp, end = 8.dp, bottom = 8.dp).bringIntoViewRequester(intoView),
        shape = RoundedCornerShape(12.dp),
    ) {
        Column(Modifier.padding(8.dp), Arrangement.spacedBy(8.dp)) {
            Text("I did this at", style = MaterialTheme.typography.bodyLarge)
            TimeDropdowns(time, { time = it })
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { onLog(time) }) { Text("Save") }
                OutlinedButton(onClick = { LocalTime.now().let { onLog(it.hour * 60 + it.minute) } }) { Text("Just now") }
                if (logged) OutlinedButton(onClick = { onLog(null) }) { Text("Remove") }
                TextButton(onClick = onCancel) { Text("Cancel") }
            }
        }
    }
}

@Composable
private fun Heading(title: String, trailing: @Composable () -> Unit = {}) {
    Row(
        Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 24.dp, bottom = 4.dp),
        Arrangement.SpaceBetween,
        Alignment.CenterVertically,
    ) {
        Text(title, Modifier.weight(1f).semantics { heading() }, style = MaterialTheme.typography.titleLarge)
        trailing()
    }
}

/** The dark panel at the top: which meal, when, what's next and the chart. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Deck(
    data: PlannerData,
    meal: Meal,
    plan: MealPlan,
    today: LocalDate,
    progress: Progress,
    selected: PlanBar?,
    viewModel: PlannerViewModel,
    onSelect: (PlanBar?) -> Unit,
) {
    val colours = LocalChartColors.current
    var choosingServe by rememberSaveable { mutableStateOf(false) }
    Surface(color = colours.deck, contentColor = colours.onDeck) {
        Column(Modifier.fillMaxWidth().padding(16.dp), Arrangement.spacedBy(16.dp)) {
            Card {
                Picker(
                    label = "Meal",
                    value = meal.id,
                    options = data.meals.map { it.id to "${it.name}, ${dayText(it.day(), today)}" },
                    onChange = { viewModel.cookingId = it; onSelect(null) },
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp).padding(top = 4.dp, bottom = 12.dp),
                )
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(32.dp), itemVerticalAlignment = Alignment.CenterVertically) {
                BigTime("Start at", clockTime(plan.serve, plan.start), highlight = true)
                BigTime("Serve at", clockTime(plan.serve, 0), highlight = false)
                TextButton(onClick = { choosingServe = true }) { Text("Change", color = colours.accent) }
            }
            Text(
                progress.text,
                Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
            PlanChart(plan, degrees(data.settings.kitchen), progress.left, selected, onSelect)
        }
    }
    if (choosingServe) {
        TimeDialog(
            title = "Serve at",
            minuteOfDay = plan.serve,
            onDone = { viewModel.setServe(meal.id, clockTime(it, 0)); choosingServe = false },
            onDismiss = { choosingServe = false },
        )
    }
}

@Composable
private fun BigTime(label: String, time: String, highlight: Boolean) {
    val colours = LocalChartColors.current
    Column {
        Text(label, style = MaterialTheme.typography.bodyMedium)
        Text(
            time,
            style = MaterialTheme.typography.displayMedium,
            fontWeight = FontWeight.Bold,
            color = if (highlight) colours.accent else colours.onDeck,
        )
    }
}

@Composable
private fun NoteCard(content: @Composable () -> Unit) {
    Card(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(top = 16.dp),
        colors = CardDefaults.cardColors(MaterialTheme.colorScheme.secondaryContainer, MaterialTheme.colorScheme.onSecondaryContainer),
    ) {
        Column(Modifier.padding(16.dp), Arrangement.spacedBy(8.dp)) { content() }
    }
}

@Composable
private fun BeforeYouStart(meal: Meal, plan: MealPlan, viewModel: PlannerViewModel) {
    if (plan.warnings.isNotEmpty()) {
        NoteCard {
            Text("Check before you start", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            plan.warnings.forEach { Text("• $it", style = MaterialTheme.typography.bodyMedium) }
        }
    }
    if (plan.late > 0) {
        // Rounded up to the next five minutes, as serving times are
        val serve = ceil((plan.serve + plan.late) / 5.0).toInt() * 5
        NoteCard {
            Text(
                "With the times you’ve entered, dinner will be ready at about ${clockTime(plan.serve, plan.end)}, ${plan.late} min late.",
                style = MaterialTheme.typography.bodyMedium,
            )
            Button(onClick = { viewModel.setServe(meal.id, clockTime(serve, 0)) }) { Text("Move serving to ${clockTime(serve, 0)}") }
        }
    }
}

@Composable
private fun HowMuch(data: PlannerData, meal: Meal, plan: MealPlan, today: LocalDate) {
    val size = sizeText(meal, data.settings.kitchen, today)
    if (plan.portions.isEmpty() && size.isEmpty()) return
    Heading("How much to make")
    Column(Modifier.padding(horizontal = 16.dp), Arrangement.spacedBy(4.dp)) {
        if (size.isNotEmpty()) Text("$size.")
        plan.portions.forEach { Text("${it.name}: ${it.portion.text}", fontWeight = FontWeight.Medium) }
        if (plan.portions.any { it.portion.share < .98 }) {
            SoftText("Part of a pack can cook faster than the time given, so check it early.")
        }
    }
}

/** One thing to do. With [onTime], the time can be tapped to enter the real one in [timeEditor]. */
@Composable
private fun StepRow(
    title: String,
    detail: String,
    done: Boolean,
    onTick: (Boolean) -> Unit,
    time: String? = null,
    onTime: (() -> Unit)? = null,
    logged: Boolean = false,
    status: String? = null,
    oven: Pair<Int, String>? = null,
    timeEditor: (@Composable () -> Unit)? = null,
) {
    val colours = LocalChartColors.current
    val highlight = if (status != null) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surface
    Column {
        Column(Modifier.background(highlight, if (status != null) RoundedCornerShape(16.dp) else RoundedCornerShape(0.dp))) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 6.dp)) {
                Checkbox(done, onTick, Modifier.semantics { contentDescription = title })
                when {
                    time == null -> Unit
                    onTime == null -> Text(time, Modifier.width(76.dp).padding(start = 12.dp, top = 12.dp), style = MaterialTheme.typography.titleMedium)
                    else -> TextButton(
                        onTime,
                        Modifier.width(76.dp).heightIn(min = 48.dp).semantics {
                            contentDescription = "$time, $title. Enter the real time"
                            stateDescription = if (timeEditor != null) "Open" else "Closed"
                        },
                        contentPadding = PaddingValues(4.dp),
                    ) {
                        Text(time, style = MaterialTheme.typography.titleMedium, textDecoration = TextDecoration.Underline)
                    }
                }
                Column(Modifier.weight(1f).padding(start = 4.dp, top = 12.dp, bottom = 8.dp, end = 12.dp), Arrangement.spacedBy(2.dp)) {
                    status?.let { Text(it, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold) }
                    Text(
                        title,
                        Modifier.alpha(if (done) .7f else 1f),
                        style = MaterialTheme.typography.titleMedium,
                        textDecoration = if (done) TextDecoration.LineThrough else null,
                    )
                    if (logged) Text("Your time", style = MaterialTheme.typography.labelLarge)
                    if (detail.isNotEmpty()) SoftText(detail)
                    oven?.let { (index, name) -> ColourLabel(name, colours.oven(index)) }
                }
            }
            timeEditor?.invoke()
        }
        HorizontalDivider()
    }
}

@Composable
private fun Afterwards(data: PlannerData, meal: Meal, viewModel: PlannerViewModel) {
    Heading("Afterwards")
    Column(Modifier.padding(horizontal = 16.dp), Arrangement.spacedBy(12.dp)) {
        SoftText("Fill this in once you know. None of it changes the timings above.")
        Picker(
            label = "What’s left over",
            value = meal.extra,
            options = listOf(0 to "Nothing, or I don’t know yet") + (1..5).map { it to "Enough for ${plural(it, "more meal", "more meals")}" },
            onChange = { viewModel.setExtraMeals(meal.id, it) },
            modifier = Modifier.fillMaxWidth(),
        )
        val foods = meal.items.mapNotNull { item -> data.foods.find { it.id == item.food } }
        if (foods.isNotEmpty()) {
            Text("How many meals did each pack last?", style = MaterialTheme.typography.titleMedium)
            SoftText("This is saved to the food, ready for next time.")
            foods.forEach { food -> PackLasts(food.id, food.name, food.lasts) { viewModel.setPackLasts(food.id, it) } }
        }
    }
}

@Composable
private fun PackLasts(id: String, name: String, lasts: Double?, onChange: (Int?) -> Unit) {
    var typed by remember(id) { mutableStateOf(lasts) }
    // Wait for a pause in typing, so "12" isn't saved as 1 and then 12
    LaunchedEffect(typed) {
        if (typed != lasts) {
            delay(800)
            onChange(typed?.toInt()?.takeIf { it > 0 })
        }
    }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(name, Modifier.weight(1f))
        NumberInput("Meals", lasts, { typed = it }, Modifier.width(110.dp), whole = true)
    }
}
