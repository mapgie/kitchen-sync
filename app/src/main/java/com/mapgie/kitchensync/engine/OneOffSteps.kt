package com.mapgie.kitchensync.engine

import com.mapgie.kitchensync.data.model.ApplianceJob
import com.mapgie.kitchensync.data.model.Kitchen
import com.mapgie.kitchensync.data.model.Meal
import com.mapgie.kitchensync.data.model.OneOff
import kotlin.math.max
import kotlin.math.min

/*
 * Steps someone adds to one meal, often while it's being cooked. They're laid over the finished
 * plan, and the planner never sees them, so adding one can't move anything or change an oven.
 */

private const val ONE_OFF = "oneoff-"

private val OneOff.heatKey get() = "$ONE_OFF$id-heat"
private val OneOff.inKey get() = "$ONE_OFF$id-in"
private val OneOff.outKey get() = "$ONE_OFF$id-out"

/** Every key in [Meal.ticks] and [Meal.log] that belongs to this step. */
fun OneOff.keys() = listOf(heatKey, inKey, outKey)

/** What this step is called in [Meal.moves] and [MealPlan.times], where foods go by their ids. */
val OneOff.oneOffFood get() = "$ONE_OFF$id"

internal fun isOneOff(key: String) = key.startsWith(ONE_OFF)

/** The one-off step that [job] is part of. */
fun Meal.oneOffOf(job: PlanJob): OneOff? = oneOffs.find { it.keys().any(job.keys::contains) }

/** It has gone in, or been begun. */
fun Meal.hasStarted(step: OneOff) = isDone(step.inKey) || step.inKey in log

/** The oven it's for is hot, because it's in there or that oven has been heated for it. */
internal fun Meal.hasHeated(step: OneOff) = hasStarted(step) || isDone(step.heatKey)

/** The step that [job] offers to change: the one-off's next thing to do, so it's offered once. */
fun Meal.changeableAt(job: PlanJob): OneOff? = oneOffOf(job)?.takeIf { step ->
    !isDone(step.outKey) && (if (hasStarted(step)) step.outKey else step.inKey) in job.keys
}

/** Somewhere a one-off step can happen. Null for both means it needs no appliance. */
data class StepPlace(val job: ApplianceJob?, val appliance: Int?, val name: String)

/** Everywhere this meal can use, in the order of the kitchen's list. */
fun placesFor(meal: Meal, kitchen: Kitchen): List<StepPlace> = kitchen.appliances.flatMapIndexed { n, one ->
    if (one.off || n in meal.leaveOut) return@flatMapIndexed emptyList()
    one.does.sorted().map { job -> StepPlace(job, n, if (one.does.size == 1 || job == ApplianceJob.BAKE) one.name else "${one.name}: ${job.title}") }
} + StepPlace(null, null, "No appliance")

private val ApplianceJob.title get() = when (this) {
    ApplianceJob.BAKE -> "oven"
    ApplianceJob.GRILL -> "grill"
    ApplianceJob.MICROWAVE -> "microwave"
    ApplianceJob.HOB -> "hob"
}

/** When [step] goes in and comes out, in minutes before serving. What has really happened wins. */
internal fun MealPlan.timesOf(step: OneOff, meal: Meal, kitchen: Kitchen): Pair<Int, Int> {
    fun logged(key: String) = meal.log[key]?.let { nearest(serve - it) }
    val start = logged(step.inKey) ?: meal.moves[step.oneOffFood]?.let { nearest(serve - it) } ?: plannedStart(step, kitchen)
    return start to (logged(step.outKey) ?: (start - step.minutes))
}

/** When [step] would go in if it hadn't been moved. */
private fun MealPlan.plannedStart(step: OneOff, kitchen: Kitchen): Int = when {
    step.start != null -> nearest(serve - step.start)
    step.ready != null -> nearest(serve - step.ready) + step.minutes
    // With everything else, which leaves time for plating
    else -> end + kitchen.plate + step.minutes
}

/** This plan with the meal's one-off steps in it. Nothing that was in it changes. */
internal fun MealPlan.withOneOffs(meal: Meal, kitchen: Kitchen): MealPlan =
    meal.oneOffs.fold(this) { plan, step -> plan.with(step, meal, kitchen) }

private fun MealPlan.with(step: OneOff, meal: Meal, kitchen: Kitchen): MealPlan {
    val (from, to) = timesOf(step, meal, kitchen)
    val appliance = step.appliance?.let(kitchen.appliances::getOrNull)
    val oven = step.appliance.takeIf { step.job == ApplianceJob.BAKE && appliance?.bakes == true }
    val where = appliance?.name?.lowerFirst()
    val planned = oven?.let(ovens::getOrNull)
    // Nothing else is baked in it, so it has to be heated for this
    val heat = if (planned != null && planned.temp == null) {
        meal.log[step.heatKey]?.let { nearest(serve - it) } ?: (from + kitchen.preheat)
    } else {
        null
    }

    val inTitle = when (step.job) {
        ApplianceJob.BAKE -> "${step.name} into ${where ?: "the oven"}"
        ApplianceJob.GRILL -> "${step.name} under the grill"
        ApplianceJob.MICROWAVE -> "${step.name} into the microwave"
        ApplianceJob.HOB -> "${step.name} onto the hob"
        null -> step.name
    }
    val outTitle = if (step.job == null || step.job == ApplianceJob.HOB) "${step.name} done" else "${step.name} out"
    val inside = step.appliance.takeIf { oven == null }
    val added = buildList {
        if (heat != null) {
            add(PlanJob(
                listOf(step.heatKey), heat, "Preheat $where to ${step.temp?.tidy()}°C${if (planned?.fan == true) " fan" else ""}",
                "Allow about ${kitchen.preheat} minutes. For ${step.name.lowerFirst()}.", JobKind.HEAT, oven, step.heatKey in meal.log,
            ))
        }
        add(PlanJob(listOf(step.inKey), from, inTitle, "For ${minutesText(step.minutes)}. Added just for this meal.", JobKind.IN, oven, step.inKey in meal.log, inside, listOf(step.oneOffFood)))
        add(PlanJob(listOf(step.outKey), to, outTitle, "", JobKind.OUT, oven, step.outKey in meal.log, inside, listOf(step.oneOffFood)))
    }
    val kind = when (step.job) {
        ApplianceJob.BAKE -> BarKind.OVEN
        ApplianceJob.GRILL -> BarKind.GRILL
        ApplianceJob.MICROWAVE -> BarKind.MICROWAVE
        ApplianceJob.HOB -> BarKind.HOB
        null -> BarKind.OTHER
    }
    // The chart stops at serving, so a bar can't go past it
    fun bar(row: String, from: Int, to: Int, kind: BarKind, what: String, food: String?) =
        PlanBar(if (oven != null) BarGroup.OVEN else BarGroup.TOP, oven, row, from, max(to, end), kind, what, food = food)
    val newBars = listOfNotNull(
        heat?.let { bar("Preheat", it, min(from, it), BarKind.HEAT, "${appliance?.name}, preheating", null) },
        bar(step.name, from, to, kind, "${step.name}, ${if (oven != null) "in $where" else outName(step.job)}", step.inKey),
    ).filter { it.from > it.to }

    val waits = listOfNotNull(
        heat?.let { Countdown(step.heatKey, listOf(step.inKey), it, it - kitchen.preheat, appliance?.name.orEmpty(), listOf(step.inKey, step.outKey), "${appliance?.name} hot", "For ${step.name.lowerFirst()}.") },
        Countdown(step.inKey, listOf(step.outKey), from, to, step.name, listOf(step.outKey)),
    ).filter { it.starts - it.ends >= LONG_ENOUGH }

    return copy(
        // Sorting keeps the order of steps at the same time, so what was there stays first
        jobs = (jobs + added).sortedByDescending { it.before },
        bars = bars + newBars,
        ovens = if (heat == null) ovens else ovens.mapIndexed { n, it -> if (n == oven) it.copy(temp = step.temp) else it },
        start = max(start, added.maxOf { it.before }),
        warnings = warnings + if (step.inKey in meal.log) emptyList() else worriesAbout(step, meal, kitchen),
        countdowns = countdowns + waits,
        times = times + (step.oneOffFood to FoodTime(step.name, from, to, if (step.oneOffFood in meal.moves) plannedStart(step, kitchen) else null, listOf(step.oneOffFood))),
    )
}

private fun outName(job: ApplianceJob?) = when (job) {
    ApplianceJob.GRILL -> "under the grill"
    ApplianceJob.MICROWAVE -> "in the microwave"
    ApplianceJob.HOB -> "on the hob"
    else -> "added for this meal"
}

/** When oven [n] is hot, from the first food going in to the last coming out. Null when nothing bakes in it. */
private fun MealPlan.hot(n: Int): Span? {
    val baking = bars.filter { it.kind == BarKind.OVEN && it.oven == n }.ifEmpty { return null }
    return Span(baking.maxOf { it.from }, baking.minOf { it.to })
}

/** What else is in [place] at some point between [from] and [to]. */
private fun MealPlan.busyWith(place: StepPlace, from: Int, to: Int, kitchen: Kitchen): List<PlanBar> {
    val n = place.appliance ?: return emptyList()
    val kind = when (place.job) {
        ApplianceJob.BAKE -> BarKind.OVEN
        ApplianceJob.GRILL -> BarKind.GRILL
        ApplianceJob.MICROWAVE -> BarKind.MICROWAVE
        else -> BarKind.HOB
    }
    return bars.filter { bar ->
        // Only food with a choice of grill or microwave says which one. Otherwise it's the only one there is.
        val job = jobs.find { it.kind == JobKind.IN && it.before == bar.from && it.keys.any { key -> key == bar.food || key.startsWith("${bar.food}-") } }
        bar.kind == kind && Span(from, to).overlaps(Span(bar.from, bar.to)) && (bar.oven ?: job?.inside ?: n) == n
    }
}

/** What to know about using [place] between [from] and [to]. */
data class PlaceNote(
    val text: String,
    /** It may not work out, though nobody is stopped from trying. */
    val worry: Boolean = false,
    /** It's cold, so it needs a temperature and time to heat up. */
    val cold: Boolean = false,
)

/** How [place] looks for a step from [from] to [to], going by a [plan] that doesn't have the step in it. */
fun noteAbout(plan: MealPlan, place: StepPlace, from: Int, to: Int, kitchen: Kitchen): PlaceNote {
    val one = place.appliance?.let(kitchen.appliances::get) ?: return PlaceNote("Just a time and a reminder")
    val busy = plan.busyWith(place, from, to, kitchen)
    fun at(before: Int) = clockTime(plan.serve, before)
    fun until(bars: List<PlanBar>) = at(bars.minOf { it.to })
    val hot = plan.hot(place.appliance)
    return when (place.job) {
        ApplianceJob.BAKE -> {
            val temp = plan.ovens.getOrNull(place.appliance)?.temp
            val inside = listOf(ApplianceJob.GRILL, ApplianceJob.MICROWAVE).filter { it in one.does }
                .flatMap { plan.busyWith(place.copy(job = it), from + if (temp == null) kitchen.preheat else 0, to, kitchen) }
            val most = (listOf(from) + busy.map { it.from }).filter { it <= from }.maxOfOrNull { t -> busy.count { it.from >= t && it.to < t } } ?: 0
            val free = one.trays - most
            when {
                inside.isNotEmpty() -> PlaceNote("Its ${if (inside.first().kind == BarKind.GRILL) "grill" else "microwave"} is in use until ${until(inside)}", worry = true, cold = temp == null)
                temp == null || hot == null -> PlaceNote("Off. Needs about ${kitchen.preheat} min to heat", cold = true)
                free <= 0 -> PlaceNote("${temp.tidy()}°C, but full until ${until(busy)}", worry = true)
                from > hot.from -> PlaceNote("${temp.tidy()}°C, but not hot until ${at(hot.from)}", worry = true)
                to < hot.to -> PlaceNote("${temp.tidy()}°C. Leave it on after ${at(hot.to)}")
                else -> PlaceNote("${temp.tidy()}°C, room for $free more ${if (free == 1) "tray" else "trays"}")
            }
        }
        ApplianceJob.HOB -> if (busy.size >= one.rings) PlaceNote("Every ring is in use", worry = true) else PlaceNote("${one.rings - busy.size} of ${one.rings} rings free")
        else -> when {
            busy.isNotEmpty() -> PlaceNote("In use until ${until(busy)}", worry = true)
            hot != null && hot.overlaps(Span(from, to)) -> PlaceNote("Busy as an oven until ${at(hot.to)}", worry = true)
            else -> PlaceNote("Free")
        }
    }
}

/** Said on the Cook screen, as the plan can change after the step was added. */
private fun MealPlan.worriesAbout(step: OneOff, meal: Meal, kitchen: Kitchen): List<String> {
    val (from, to) = timesOf(step, meal, kitchen)
    val place = placesFor(meal, kitchen).find { it.job == step.job && it.appliance == step.appliance }
        ?: return listOf("${step.name} was going in something this meal can’t use now. Change where it goes.")
    val note = noteAbout(this, place, from, to, kitchen)
    val name = place.name.lowerFirst()
    val temp = step.appliance?.takeIf { step.job == ApplianceJob.BAKE }?.let(ovens::getOrNull)?.temp
    return listOfNotNull(
        if (note.worry) "${step.name}: check ${name}. ${note.text}." else null,
        if (temp != null && step.temp != null && temp != step.temp) {
            "${step.name} was going in at ${step.temp.tidy()}°C, but $name is at ${temp.tidy()}°C now."
        } else {
            null
        },
        if (to < end) "${step.name} won’t be ready until ${clockTime(serve, to)}, after you serve." else null,
    )
}

/** Worth a timer, the same as for any other step. */
private const val LONG_ENOUGH = 5

private fun String.lowerFirst() = replaceFirstChar { it.lowercaseChar() }
private fun minutesText(n: Int) = "$n ${if (n == 1) "minute" else "minutes"}"
