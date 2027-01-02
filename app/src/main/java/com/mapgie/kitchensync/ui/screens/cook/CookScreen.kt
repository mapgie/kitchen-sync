package com.mapgie.kitchensync.ui.screens.cook

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.EventRepeat
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.mapgie.kitchensync.alarm.CookTimer
import com.mapgie.kitchensync.alarm.CookingTimers
import com.mapgie.kitchensync.alarm.TimerOffer
import com.mapgie.kitchensync.alarm.bellKeys
import com.mapgie.kitchensync.alarm.isOn
import com.mapgie.kitchensync.alarm.latestOffers
import com.mapgie.kitchensync.alarm.otherPhone
import com.mapgie.kitchensync.alarm.notAlreadyTimed
import com.mapgie.kitchensync.alarm.timerOffers
import com.mapgie.kitchensync.data.model.Meal
import com.mapgie.kitchensync.data.model.OneOff
import com.mapgie.kitchensync.data.model.PlannerData
import com.mapgie.kitchensync.engine.MealPlan
import com.mapgie.kitchensync.engine.PlanBar
import com.mapgie.kitchensync.engine.PlanJob
import com.mapgie.kitchensync.engine.PlannedBowl
import com.mapgie.kitchensync.engine.PrepJob
import com.mapgie.kitchensync.engine.SERVE_KEY
import com.mapgie.kitchensync.engine.begins
import com.mapgie.kitchensync.engine.changeableAt
import com.mapgie.kitchensync.engine.clockTime
import com.mapgie.kitchensync.engine.foodsMovedBy
import com.mapgie.kitchensync.engine.lateBy
import com.mapgie.kitchensync.engine.movedAt
import com.mapgie.kitchensync.engine.movesTo
import com.mapgie.kitchensync.engine.planMeal
import com.mapgie.kitchensync.engine.readyText
import com.mapgie.kitchensync.engine.serveFor
import com.mapgie.kitchensync.engine.wait
import com.mapgie.kitchensync.engine.whyFixed
import com.mapgie.kitchensync.ui.components.AppCard
import com.mapgie.kitchensync.ui.components.BowlToUse
import com.mapgie.kitchensync.ui.components.ColourLabel
import com.mapgie.kitchensync.ui.components.ConfirmButton
import com.mapgie.kitchensync.ui.components.LocalShowMealtimes
import com.mapgie.kitchensync.ui.components.SoftText
import com.mapgie.kitchensync.ui.components.StartNow
import com.mapgie.kitchensync.ui.components.TimeEntry
import com.mapgie.kitchensync.ui.planner.PlannerViewModel
import com.mapgie.kitchensync.ui.planner.day
import com.mapgie.kitchensync.ui.planner.dayText
import com.mapgie.kitchensync.ui.planner.leftoversText
import com.mapgie.kitchensync.ui.planner.nextMeal
import com.mapgie.kitchensync.ui.planner.plural
import com.mapgie.kitchensync.ui.planner.sizeText
import com.mapgie.kitchensync.ui.theme.Dimens
import com.mapgie.kitchensync.ui.theme.LocalChartColors
import com.mapgie.kitchensync.ui.theme.bowl
import kotlin.math.ceil
import kotlinx.coroutines.delay
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

private const val CHILL_KEY = "chill"

@Composable
fun CookScreen(
    data: PlannerData,
    viewModel: PlannerViewModel,
    timers: List<CookTimer>,
    changeTimers: (suspend CookingTimers.() -> Unit) -> Unit,
    onEditMeal: () -> Unit,
    onNewFood: () -> Unit,
    onKitchen: () -> Unit,
    /** Opens the page for adding a one-off step, or changing the one it's given. */
    onAddStep: (Meal, OneOff?) -> Unit = { _, _ -> },
    /** Opens the page for moving what isn't done to another day. */
    onPostpone: (Meal) -> Unit = {},
    /** Whether a shared kitchen is on its way, so there may be meals in a moment. */
    fetching: Boolean = false,
    bells: StepBells? = null,
) {
    val now by produceState(LocalDateTime.now()) {
        while (true) {
            delay(5_000)
            value = LocalDateTime.now()
        }
    }
    val today = now.toLocalDate()
    val meal = data.meals.find { it.id == viewModel.cookingId } ?: nextMeal(data.meals, today)
    if (meal == null) {
        if (fetching) {
            Box(Modifier.fillMaxSize(), Alignment.Center) { SoftText("Getting the shared kitchen…", Modifier.semantics { liveRegion = LiveRegionMode.Polite }) }
        } else {
            val mealtimes = LocalShowMealtimes.current
            FirstSteps(data, onKitchen, onNewFood, onPlan = { viewModel.newMeal(mealtimes); onEditMeal() })
        }
        return
    }
    // Ticks don't change the plan, so ticking a job doesn't work it all out again
    val plan = remember(meal.copy(ticks = emptyMap(), timers = emptyMap()), data.foods, data.settings) {
        planMeal(meal, data.foods.associateBy { it.id }, data.settings)
    }
    val zone = ZoneId.systemDefault()
    val offers = timerOffers(plan, meal, today, zone)
    // The latest are picked first, so hiding one doesn't bring back an older one at the top
    val latest = latestOffers(offers).notAlreadyTimed(timers)
    CookPlan(data, meal, plan, now, viewModel, onEditMeal, { onAddStep(meal, it) }, { onPostpone(meal) }, offers.notAlreadyTimed(timers), latest, bells) { offer, modifier ->
        StepTimer(
            // Read afresh, as the screen's own clock can be a few seconds behind a timer just set
            offer, timers, Instant.now(), { it.otherPhone(data) },
            onSet = { changeTimers { set(it) } },
            onCancel = { changeTimers { cancel(it) } },
            modifier,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CookPlan(
    data: PlannerData,
    meal: Meal,
    plan: MealPlan,
    now: LocalDateTime,
    viewModel: PlannerViewModel,
    onEditMeal: () -> Unit,
    onAddStep: (OneOff?) -> Unit,
    onPostpone: () -> Unit,
    offers: List<TimerOffer>,
    latest: List<TimerOffer>,
    bells: StepBells?,
    timer: @Composable (TimerOffer, Modifier) -> Unit,
) {
    val today = now.toLocalDate()
    val progress = progress(plan, meal, now)
    var selected by remember(meal.id) { mutableStateOf<String?>(null) }
    // The job whose real time is being entered, by its first key, because a new time makes new jobs
    var timing by rememberSaveable(meal.id) { mutableStateOf<String?>(null) }
    // The keys of the job last given a time, marked until another one is acted on
    var changed by rememberSaveable(meal.id) { mutableStateOf(emptyList<String>()) }
    val leftovers = leftoversText(meal, today)
    // The rest of it is another day's
    val isLeft = meal.finishedIn != null
    val list = rememberLazyListState()
    val place = remember(meal.id) { StepHolder(list) }
    LaunchedEffect(place, list.isScrollInProgress) { if (list.isScrollInProgress) place.letGo() }
    // Set to choose when a step will be done, not when it was, whatever its time
    var planning by rememberSaveable(meal.id) { mutableStateOf(false) }
    // Why the step that was just held can't be moved, by its first key
    var fixed by remember(meal.id) { mutableStateOf<Pair<String, String>?>(null) }
    val mover = remember(meal.id) { StepMover(list) }
    ScrollAtEdges(mover)
    val foods = remember(data.foods) { data.foods.associateBy { it.id } }
    fun planWith(moves: Map<String, Int>) = planMeal(meal.copy(moves = meal.moves + moves), foods, data.settings)
    // Shown until the move has been saved, or the step would jump back for a moment
    var dropped by remember(meal.id) { mutableStateOf(emptyMap<String, Int>()) }
    LaunchedEffect(dropped, meal.moves) {
        if (dropped.isNotEmpty()) {
            if (!meal.moves.entries.containsAll(dropped.entries)) delay(3_000)
            dropped = emptyMap()
        }
    }
    val moves = mover.moves.ifEmpty { dropped }
    // The list as it would be if the step were let go now. The top of the screen waits until it is.
    val shown = remember(plan, moves) { if (moves.isEmpty()) plan else planWith(moves) }
    SideEffect { place.settle(meal, shown, timing) }
    fun acting(job: PlanJob) {
        fixed = null
        place.hold(plan, job)
        if (job.keys.none { it in changed }) changed = emptyList()
    }
    fun move(job: PlanJob, moves: Map<String, Int?>) {
        fixed = null
        timing = null
        changed = job.keys
        viewModel.moveFoods(meal.id, moves)
    }
    val perMinute = with(LocalDensity.current) { 8.dp.toPx() }
    val drag = Modifier.pressAndDrag(
        onLift = { y ->
            val job = mover.stepAt(plan, y)
            val why = job?.let { plan.whyFixed(it, meal) }
            fixed = if (job != null && why != null) job.keys.first() to why else null
            if (job != null && why == null) {
                timing = null
                mover.lift(plan, job, y, progress.left, perMinute)
            }
            mover.isHolding
        },
        onMove = mover::moveTo,
        onDrop = {
            val job = shown.jobs.find(mover::isHeld)
            val chosen = mover.moves
            if (job != null && chosen.isNotEmpty()) {
                dropped = chosen
                place.hold(shown, job)
                move(job, chosen)
            }
            mover.letGo()
        },
        onCancel = mover::letGo,
    )
    val step: @Composable (PlanJob) -> Unit = { job ->
        val held = mover.isHeld(job)
        val along = if (mover.moves.isEmpty() || held) null else mover.wasAt(job)?.takeIf { it != job.before }
        val isDone = job.keys.all(meal::isDone)
        val moved = if (isDone || mover.isHolding) null else shown.movedAt(job)
        val canMove = plan.whyFixed(job, meal) == null
        fun at(before: Int) = clockTime(plan.serve, before)
        val oneOff = meal.changeableAt(job)
        val zone = ZoneId.systemDefault()
        val bellFor = if (bells == null) emptySet() else bellKeys(plan, meal, job, now.atZone(zone).toInstant(), today, zone)
        val dings = bells?.on?.isOn(meal, bellFor, today) == true
        StepRow(
            title = job.title,
            detail = job.detail,
            done = job.keys.all { meal.ticks[it] == true },
            onTick = { acting(job); viewModel.tick(meal.id, job.keys, it) },
            skipped = meal.hasSkipped(job),
            onSkip = { it: Boolean -> acting(job); viewModel.skip(meal.id, job.keys, it) }.takeIf { job.canSkip },
            time = clockTime(plan.serve, job.before),
            onTime = { fixed = null; planning = false; timing = if (timing in job.keys) null else job.keys.first() },
            onPlan = if (canMove) ({ fixed = null; planning = true; timing = job.keys.first() }) else null,
            held = if (held) ({ mover.shift(job) }) else null,
            along = along != null,
            mark = when {
                held -> mover.wasAt(job)?.takeIf { it != job.before }?.let { "Moving from ${at(it)}" } ?: "Drag to move"
                along != null -> "Moves too, from ${at(along)}"
                else -> moved?.let { movedText(it, ::at) }
            },
            onUndo = if (moved == null) null else ({ acting(job); move(job, shown.foodsMovedBy(job).associateWith { null }) }),
            note = {
                fixed?.takeIf { it.first in job.keys }?.let { StepNote(it.second) }
                moved?.let { food ->
                    shown.lateBy(food)?.let { late ->
                        val serve = shown.serveFor(food)
                        StepNote(
                            "${food.name} will be ready at ${at(food.ready)}, ${wait(late)} after you serve. Moving serving keeps this at ${at(job.before)}, and moves what you haven’t started.",
                            "Move serving to $serve",
                        ) { viewModel.setServe(meal.id, serve, keepMoves = true) }
                    }
                }
            },
            logged = job.logged,
            onChange = oneOff?.let { step -> { onAddStep(step) } },
            status = progress.statusOf(job),
            changed = job.keys.any { it in changed },
            bell = if (bells == null || bellFor.isEmpty()) null else {
                { StepBell(job.title, dings) { bells.change(meal, bellFor, today, it) } }
            },
            label = {
                if (bells != null && dings) SoftText("Dings ${bells.before} before")
                if (held) shown.foodsMovedBy(job).mapNotNull(shown.times::get).forEach { Text(shown.readyText(it), style = MaterialTheme.typography.labelLarge) }
                OvenLabel(plan, job)
                Bowls(plan, job)
                offers.filter { offer -> offer.from.any { it in job.keys } }.forEach { timer(it, Modifier) }
            },
            timeEditor = if (timing !in job.keys) null else {
                {
                    if (canMove) {
                        StepTime(
                            plan, job, doing = planning || progress.left?.let { job.before < it } == true, progress.left,
                            preview = { planWith(plan.movesTo(job, it)) },
                            onDone = { acting(job); changed = job.keys; timing = null; viewModel.logTime(meal.id, job.keys, it) },
                            onDoneNow = { acting(job); changed = job.keys; timing = null; viewModel.logTime(meal.id, job.keys, LocalTime.now().let { it.hour * 60 + it.minute }) },
                            onMove = { acting(job); move(job, plan.movesTo(job, it)) },
                            onCancel = { timing = null },
                        )
                    } else RealTime(
                        minuteOfDay = (plan.serve - job.before).mod(24 * 60),
                        logged = job.logged,
                        onLog = { acting(job); changed = job.keys; timing = null; viewModel.logTime(meal.id, job.keys, it) },
                        onCancel = { timing = null },
                    )
                }
            },
        )
    }

    // Room to drag a step past serving, which is at the bottom of the screen
    LazyColumn(Modifier.fillMaxSize().then(drag), list, contentPadding = PaddingValues(bottom = if (mover.isHolding) 240.dp else Dimens.section)) {
        item {
            Deck(data, meal, plan, today, progress, plan.bars.find { it.what == selected }, viewModel, latest, timer) { selected = it?.what }
        }
        item { BeforeYouStart(meal, plan, viewModel) }
        if (meal.startedIn != null || meal.finishedIn != null) item { OtherPartCard(data, meal, today) { viewModel.cookingId = it } }
        item { HowMuch(data, meal, plan, today) }
        fun howLong(prep: List<PrepJob>) =
            if (prep.all { meal.isDone(it.key) || meal.isSkipped(it.key) }) "All done" else "About ${plural(prep.sumOf { it.minutes }, "minute", "minutes")}"
        fun bowlCards(bowls: List<PlannedBowl>) = items(bowls, key = { "bowl ${it.key}" }) { bowl ->
            BowlCard(
                bowl, plan, meal, { viewModel.change(meal.id, it) }, { viewModel.skip(meal.id, listOf(bowl.key), it) },
                Modifier.padding(horizontal = Dimens.page).padding(bottom = Dimens.cardGap),
            )
        }
        val toFill = plan.bowls.filter { !it.waiting }
        val bowlKeys = toFill.map { it.key }
        val (laterBowls, bowlsNow) = toFill.partition { it.later }
        if (bowlsNow.isNotEmpty()) {
            item {
                val timed = plan.before.filter { it.key in bowlKeys }
                Heading(bowlsTitle(plan)) { if (timed.size == bowlsNow.size) SoftText(howLong(timed)) }
            }
            bowlCards(bowlsNow)
        }
        if (laterBowls.isNotEmpty()) {
            item { Heading(if (bowlsNow.isEmpty()) "Fill ${plural(laterBowls.size, "bowl", "bowls")} later" else "Later") }
            bowlCards(laterBowls)
        }
        val otherPrep = plan.before.filter { it.key !in bowlKeys }
        if (otherPrep.isNotEmpty()) {
            item { Heading("Prep to do first") { SoftText(howLong(otherPrep)) } }
            items(otherPrep, key = { it.key }) { prep ->
                StepRow(
                    title = "${prep.name}: ${prep.what.replaceFirstChar { it.lowercaseChar() }}",
                    detail = if (prep.minutes > 0) "About ${prep.minutes} min" else "",
                    done = meal.ticks[prep.key] == true,
                    onTick = { viewModel.tick(meal.id, listOf(prep.key), it) },
                    skipped = meal.isSkipped(prep.key),
                    onSkip = { viewModel.skip(meal.id, listOf(prep.key), it) },
                )
            }
        }
        item {
            Heading("What to do when") {
                Row {
                    TextButton(onClick = { viewModel.editMeal(meal); onEditMeal() }) { Text("Change meal") }
                    // What's left is a meal of its own by now, so this one can't begin again without it
                    if (!isLeft) ConfirmButton("Start again", "Clear every tick and time for this meal?", { changed = emptyList(); viewModel.restart(meal) })
                }
            }
            SoftText(
                "Ticking a step sets it at the time shown. If you did it at another time, tap the time to change it, and what follows will move.",
                Modifier.padding(horizontal = Dimens.page).padding(bottom = Dimens.related),
            )
            if (!isLeft) SoftText(
                "To do a food later or sooner, press and hold one of its steps and drag it, or tap its time.",
                Modifier.padding(horizontal = Dimens.page).padding(bottom = Dimens.related),
            )
            if (!isLeft) FlowRow(Modifier.padding(horizontal = Dimens.page).padding(bottom = Dimens.related), horizontalArrangement = Arrangement.spacedBy(Dimens.related)) {
                OutlinedButton({ onAddStep(null) }, Modifier.heightIn(min = 48.dp)) {
                    Icon(Icons.Filled.Add, contentDescription = null, Modifier.padding(end = Dimens.related))
                    Text("Add a step")
                }
                if (meal.postpone && !meal.isDone(SERVE_KEY)) {
                    OutlinedButton(onPostpone, Modifier.heightIn(min = 48.dp)) {
                        Icon(Icons.Filled.EventRepeat, contentDescription = null, Modifier.padding(end = Dimens.related))
                        Text("Postpone")
                    }
                }
            }
        }
        items(shown.jobs.take(shown.servedAt), key = { it.id }) { step(it) }
        if (!isLeft) item(SERVE_ROW) {
            StepRow("Serve up", "", meal.ticks[SERVE_KEY] == true, { viewModel.tick(meal.id, listOf(SERVE_KEY), it) }, clockTime(plan.serve, plan.end))
        }
        items(shown.jobs.drop(shown.servedAt), key = { it.id }) { step(it) }
        if (leftovers != null && !isLeft) {
            item {
                StepRow("Chill the leftovers", leftovers, meal.ticks[CHILL_KEY] == true, { viewModel.tick(meal.id, listOf(CHILL_KEY), it) }, "After")
            }
        }
    }
}

private enum class StepStatus(val text: String) { NOW("Now"), NEXT("Next") }

/** Marks the same jobs in the list as the top of the screen does. Nothing is next until cooking starts. */
private fun Progress.statusOf(job: PlanJob): StepStatus? {
    if (left == null) return null
    val coming = if (main?.due == true) then else main
    return when {
        main?.due == true && job in main.jobs -> StepStatus.NOW
        coming != null && job in coming.jobs -> StepStatus.NEXT
        else -> null
    }
}

/** Opens under a step to enter when it really happened. [onLog] gets null to take the time away again. */
@Composable
private fun RealTime(minuteOfDay: Int, logged: Boolean, onLog: (Int?) -> Unit, onCancel: () -> Unit) {
    TimeEntry("I did this at", minuteOfDay, onLog, onCancel, Modifier.padding(start = 8.dp, end = 8.dp, bottom = 8.dp)) {
        OutlinedButton(onClick = { LocalTime.now().let { onLog(it.hour * 60 + it.minute) } }) { Text("Just now") }
        if (logged) OutlinedButton(onClick = { onLog(null) }) { Text("Remove") }
    }
}

@Composable
private fun Heading(title: String, trailing: @Composable () -> Unit = {}) {
    Row(
        Modifier.fillMaxWidth().padding(start = Dimens.page, end = Dimens.related, top = Dimens.section, bottom = Dimens.related),
        Arrangement.SpaceBetween,
        Alignment.CenterVertically,
    ) {
        Text(title, Modifier.weight(1f).semantics { heading() }, style = MaterialTheme.typography.titleLarge)
        trailing()
    }
}

/** The coloured band at the top: which meal, when, what to do now and the chart. */
@Composable
private fun Deck(
    data: PlannerData,
    meal: Meal,
    plan: MealPlan,
    today: LocalDate,
    progress: Progress,
    selected: PlanBar?,
    viewModel: PlannerViewModel,
    offers: List<TimerOffer>,
    timer: @Composable (TimerOffer, Modifier) -> Unit,
    onSelect: (PlanBar?) -> Unit,
) {
    val colours = LocalChartColors.current
    Surface(color = colours.deck, contentColor = colours.onDeck) {
        Column(Modifier.fillMaxWidth().padding(horizontal = Dimens.page).padding(top = 4.dp, bottom = Dimens.page), Arrangement.spacedBy(Dimens.cardGap)) {
            Column {
                MealTitle(data.meals, meal, today) { viewModel.cookingId = it; onSelect(null) }
                Times(meal, plan, today) { viewModel.setServe(meal.id, it) }
            }
            plan.ovens.forEach { oven ->
                oven.shared?.takeUnless { it.confirmed || it.started }?.let { shared ->
                    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(colours.panel, MaterialTheme.colorScheme.onSurface)) {
                        OvenQuestion(shared, { viewModel.setOvenTemp(meal.id, shared.key, it) }, Modifier.padding(Dimens.card))
                    }
                }
            }
            WhatNow(
                plan, plan.begins(meal), progress, offers, timer,
                startNow = { modifier, colour ->
                    StartNow(data, meal, today, { viewModel.startNow(meal) }) { onClick ->
                        OutlinedButton(
                            onClick, modifier,
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = colour),
                            border = BorderStroke(1.dp, colour),
                        ) { Text("Start now") }
                    }
                },
                onSkip = { jobs -> viewModel.skip(meal.id, jobs.flatMap { it.keys }, true) },
                onDone = { jobs -> viewModel.tick(meal.id, jobs.flatMap { it.keys }, true) },
            )
            PlanChart(plan, progress.left, selected, onSelect)
        }
    }
}

/** The meal's name as the screen's title. Tapping it opens the list of meals. */
@Composable
private fun MealTitle(meals: List<Meal>, meal: Meal, today: LocalDate, onChoose: (String) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        Row(
            Modifier
                .heightIn(min = 48.dp)
                .semantics {
                    role = Role.DropdownList
                    heading()
                    stateDescription = if (open) "Open" else "Closed"
                }
                .clickable(onClickLabel = "choose another meal") { open = true },
            Arrangement.spacedBy(Dimens.line),
            Alignment.CenterVertically,
        ) {
            Text(meal.name, Modifier.weight(1f, fill = false), style = MaterialTheme.typography.headlineMedium)
            Icon(Icons.Filled.ArrowDropDown, contentDescription = null)
        }
        DropdownMenu(open, { open = false }) {
            meals.forEach { other ->
                DropdownMenuItem(
                    text = {
                        Column {
                            Text(other.name, style = MaterialTheme.typography.titleMedium)
                            SoftText(dayText(other.day(), today))
                        }
                    },
                    onClick = { open = false; onChoose(other.id) },
                    modifier = Modifier.semantics { selected = other.id == meal.id },
                    trailingIcon = if (other.id == meal.id) {
                        { Icon(Icons.Filled.Check, contentDescription = null) }
                    } else {
                        null
                    },
                )
            }
        }
    }
}

/** The day, and when to start and serve, on one quiet line. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Times(meal: Meal, plan: MealPlan, today: LocalDate, onServe: (String) -> Unit) {
    var choosing by rememberSaveable(meal.id) { mutableStateOf(false) }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(Dimens.card), itemVerticalAlignment = Alignment.CenterVertically) {
        Text(dayText(meal.day(), today))
        plan.begins(meal)?.let { LabelledTime("Start", clockTime(plan.serve, it)) }
        if (meal.finishedIn != null) return@FlowRow
        LabelledTime("Serve", clockTime(plan.serve, 0))
        TextButton(
            onClick = { choosing = !choosing },
            Modifier.semantics {
                contentDescription = "Change serving time"
                stateDescription = if (choosing) "Open" else "Closed"
            },
            contentPadding = PaddingValues(horizontal = Dimens.related),
        ) { Text("Change", color = LocalChartColors.current.accent) }
    }
    if (choosing) {
        TimeEntry(
            label = "Serve at",
            minuteOfDay = plan.serve,
            onSave = { onServe(clockTime(it, 0)); choosing = false },
            onCancel = { choosing = false },
        )
    }
}

@Composable
private fun LabelledTime(label: String, time: String) {
    Text(
        buildAnnotatedString {
            append("$label ")
            withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(time) }
        },
    )
}

/** The answer to "what do I do?": the job for now, or the one coming up, with what follows it underneath. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WhatNow(
    plan: MealPlan,
    begins: Int?,
    progress: Progress,
    offers: List<TimerOffer>,
    timer: @Composable (TimerOffer, Modifier) -> Unit,
    startNow: @Composable (Modifier, Color) -> Unit,
    onSkip: (List<PlanJob>) -> Unit,
    onDone: (List<PlanJob>) -> Unit,
) {
    // Not while the first step is right on time, or once it's done
    val canStart = progress.left == null || progress.left != begins && plan.jobs.none { it.logged }
    val scheme = MaterialTheme.colorScheme
    val panel = LocalChartColors.current.panel
    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(panel, scheme.onSurface)) {
        progress.note?.let {
            Text(it, Modifier.padding(Dimens.card).semantics { liveRegion = LiveRegionMode.Polite }, style = MaterialTheme.typography.titleLarge)
            if (canStart) startNow(Modifier.padding(start = Dimens.card, bottom = Dimens.card), scheme.primary)
        }
        progress.main?.let { main ->
            // Filled only when there's something to do this minute
            Surface(color = if (main.due) scheme.primary else panel, contentColor = if (main.due) scheme.onPrimary else scheme.onSurface) {
                Column(Modifier.fillMaxWidth().padding(Dimens.card), Arrangement.spacedBy(Dimens.related)) {
                    Text(main.label, style = MaterialTheme.typography.titleMedium)
                    main.jobs.forEach { job ->
                        Column(verticalArrangement = Arrangement.spacedBy(Dimens.line)) {
                            // Only the job is spoken when it changes, not every minute of the countdown
                            Text(job.title, Modifier.semantics { liveRegion = LiveRegionMode.Polite }, style = MaterialTheme.typography.titleLarge)
                            if (job.detail.isNotEmpty()) Text(job.detail, style = MaterialTheme.typography.bodyMedium)
                            OvenLabel(plan, job)
                            Bowls(plan, job)
                        }
                    }
                    if (main.due || canStart) {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(Dimens.related)) {
                            if (main.due) {
                                Button(
                                    onClick = { onDone(main.jobs) },
                                    colors = ButtonDefaults.buttonColors(scheme.onPrimary, scheme.primary),
                                ) { Text(if (main.jobs.size > 1) "All done" else "Done") }
                            }
                            // With several jobs, each is skipped from the list, so none goes by mistake
                            main.jobs.singleOrNull()?.takeIf { main.due && it.canSkip }?.let { job ->
                                TextButton(
                                    { onSkip(listOf(job)) },
                                    Modifier.semantics { contentDescription = "Skip ${job.title}" },
                                    colors = ButtonDefaults.textButtonColors(contentColor = scheme.onPrimary),
                                ) { Text("Skip") }
                            }
                            if (canStart) startNow(Modifier, if (main.due) scheme.onPrimary else scheme.primary)
                        }
                    }
                }
            }
        }
        progress.then?.let { then ->
            if (progress.main?.due != true) HorizontalDivider(Modifier.padding(horizontal = Dimens.card))
            Column(Modifier.fillMaxWidth().padding(horizontal = Dimens.card, vertical = Dimens.cardGap)) {
                SoftText(then.label)
                then.jobs.forEach { Text(it.title, style = MaterialTheme.typography.titleMedium) }
            }
        }
        // For the step just ticked, which has gone from the card
        offers.forEach {
            HorizontalDivider(Modifier.padding(horizontal = Dimens.card))
            timer(it, Modifier.padding(horizontal = Dimens.card, vertical = Dimens.cardGap))
        }
    }
}

/** Which oven a job is for, when there's more than one. */
@Composable
private fun OvenLabel(plan: MealPlan, job: PlanJob) {
    if (plan.ovens.size > 1) job.oven?.let { ColourLabel(plan.ovens[it].name, LocalChartColors.current.oven(it)) }
}

/** The bowl a job fills, by name, and what's in the ones it uses. */
@Composable
private fun Bowls(plan: MealPlan, job: PlanJob) {
    plan.bowls.filter { it.key in job.keys }.forEach { ColourLabel("Bowl ${it.number}", MaterialTheme.colorScheme.bowl(it.number)) }
    plan.bowls.filter { it.usedKey in job.keys }.forEach { BowlToUse(it, Modifier.padding(top = Dimens.line)) }
}

@Composable
private fun NoteCard(content: @Composable () -> Unit) {
    Card(
        Modifier.fillMaxWidth().padding(horizontal = Dimens.page).padding(top = Dimens.page),
        colors = CardDefaults.cardColors(MaterialTheme.colorScheme.secondaryContainer, MaterialTheme.colorScheme.onSecondaryContainer),
    ) {
        Column(Modifier.padding(Dimens.card), Arrangement.spacedBy(Dimens.related)) { content() }
    }
}

@Composable
private fun BeforeYouStart(meal: Meal, plan: MealPlan, viewModel: PlannerViewModel) {
    plan.ovens.forEach { oven ->
        oven.shared?.takeIf { it.confirmed || it.started }?.let { shared ->
            NoteCard { OvenAnswer(shared) { viewModel.setOvenTemp(meal.id, shared.key, it) } }
        }
    }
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
            Button(onClick = { viewModel.setServe(meal.id, clockTime(serve, 0), keepMoves = true) }) { Text("Move serving to ${clockTime(serve, 0)}") }
        }
    }
}

@Composable
private fun HowMuch(data: PlannerData, meal: Meal, plan: MealPlan, today: LocalDate) {
    val size = sizeText(meal, data.settings.kitchen, today)
    if (plan.portions.isEmpty() && size.isEmpty()) return
    Heading("How much to make")
    AppCard(Modifier.padding(horizontal = Dimens.page)) {
        Column(Modifier.padding(Dimens.card), Arrangement.spacedBy(Dimens.line)) {
            if (size.isNotEmpty()) Text("$size.")
            plan.portions.forEach { Text("${it.name}: ${it.portion.text}", fontWeight = FontWeight.Medium) }
            if (plan.portions.any { it.portion.share < .98 }) {
                SoftText("Part of a pack can cook faster than the time given, so check it early.")
            }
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
    status: StepStatus? = null,
    /** It was the last to be given a time, so it can be found again among steps that have moved. */
    changed: Boolean = false,
    label: @Composable () -> Unit = {},
    timeEditor: (@Composable () -> Unit)? = null,
    skipped: Boolean = false,
    onSkip: ((Boolean) -> Unit)? = null,
    bell: (@Composable () -> Unit)? = null,
    onChange: (() -> Unit)? = null,
    /** Opens [timeEditor] to choose when to do it, for someone who can't drag. */
    onPlan: (() -> Unit)? = null,
    /** Set while it's being dragged: how far to draw it from its place in the list. */
    held: (() -> Float)? = null,
    /** It's moving because another step of the same food is. */
    along: Boolean = false,
    /** Says that it's moving, or has moved. */
    mark: String? = null,
    onUndo: (() -> Unit)? = null,
    note: @Composable () -> Unit = {},
) {
    // Softer than the card at the top, which leads. "Next" is only outlined.
    val marked = when (status) {
        StepStatus.NOW -> Modifier.background(MaterialTheme.colorScheme.secondaryContainer, MaterialTheme.shapes.medium)
        StepStatus.NEXT -> Modifier.border(1.dp, MaterialTheme.colorScheme.outline, MaterialTheme.shapes.medium)
        null -> Modifier
    }
    // Thicker than "Next", and it has words too
    val primary = MaterialTheme.colorScheme.primary
    val ring = when {
        held != null || changed -> Modifier.border(3.dp, primary, MaterialTheme.shapes.medium)
        along -> Modifier.dashedBorder(primary)
        else -> Modifier
    }
    val lifted = if (held == null) Modifier else {
        Modifier.zIndex(1f).graphicsLayer { translationY = held() }.shadow(12.dp, MaterialTheme.shapes.medium)
            .background(MaterialTheme.colorScheme.surfaceContainerLowest, MaterialTheme.shapes.medium)
    }
    Column(lifted) {
        Column(marked.then(ring)) {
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
                            if (onPlan != null) customActions = listOf(CustomAccessibilityAction("Choose when to do it") { onPlan(); true })
                        },
                        contentPadding = PaddingValues(4.dp),
                    ) {
                        Text(time, style = MaterialTheme.typography.titleMedium, textDecoration = TextDecoration.Underline)
                    }
                }
                Column(Modifier.weight(1f).padding(start = 4.dp, top = 12.dp, bottom = 8.dp, end = 12.dp), Arrangement.spacedBy(2.dp)) {
                    if (mark != null) MoveMark(mark) else if (changed) {
                        Row(Modifier.semantics { liveRegion = LiveRegionMode.Polite }, Arrangement.spacedBy(Dimens.line), Alignment.CenterVertically) {
                            Icon(Icons.Filled.Edit, contentDescription = null, Modifier.size(16.dp))
                            Text("Last changed", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                        }
                    }
                    if (skipped) Text("Skipped", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                    status?.let { Text(it.text, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold) }
                    Text(
                        title,
                        Modifier.alpha(if (done || skipped) .7f else 1f),
                        style = MaterialTheme.typography.titleMedium,
                        textDecoration = if (done) TextDecoration.LineThrough else null,
                    )
                    if (logged) Text("Time set", style = MaterialTheme.typography.labelLarge)
                    if (detail.isNotEmpty()) SoftText(detail)
                    label()
                }
                // Stacked, so that a bell and a button leave room for the words
                Column(horizontalAlignment = Alignment.End) {
                    bell?.invoke()
                    Row {
                        if (onSkip != null && !done) {
                            TextButton(
                                { onSkip(!skipped) },
                                Modifier.semantics { contentDescription = if (skipped) "Undo skipping $title" else "Skip $title" },
                            ) { Text(if (skipped) "Undo" else "Skip") }
                        }
                        if (onUndo != null) {
                            TextButton(onUndo, Modifier.semantics { contentDescription = "Undo moving $title" }) { Text("Undo") }
                        }
                        if (onChange != null && !done) {
                            TextButton(onChange, Modifier.semantics { contentDescription = "Change $title" }) { Text("Change") }
                        }
                    }
                }
            }
            timeEditor?.invoke()
            note()
        }
        HorizontalDivider()
    }
}

private fun Modifier.dashedBorder(colour: Color) = drawBehind {
    val width = 2.dp.toPx()
    drawRoundRect(
        colour, Offset(width / 2, width / 2), Size(size.width - width, size.height - width), CornerRadius(16.dp.toPx()),
        Stroke(width, pathEffect = PathEffect.dashPathEffect(floatArrayOf(8.dp.toPx(), 5.dp.toPx()))),
    )
}
