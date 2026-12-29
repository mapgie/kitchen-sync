package com.mapgie.kitchensync.engine

import com.mapgie.kitchensync.data.model.Meal
import kotlin.math.abs
import kotlin.math.ceil

/*
 * Doing a food later or sooner than planned, by dragging one of its steps on Cook or choosing its time there.
 * The planner puts moved food at its own time (Meal.moves) once everything else has a place, so nothing else moves.
 */

/** When a food goes in and when it can be served, in minutes before serving. */
data class FoodTime(
    val name: String,
    val start: Int,
    val ready: Int,
    /** When the plan would have it go in, if it has been moved. */
    val was: Int? = null,
    /** Every food that moves with it, itself included, because they share a tray. */
    val together: List<String> = emptyList(),
)

/** The foods that move when [job] does. */
fun MealPlan.foodsMovedBy(job: PlanJob): List<String> = job.foods.flatMap { times[it]?.together ?: listOf(it) }.distinct()

/** For [Meal.moves], what doing [job] at [before] makes of the times its foods go in. */
fun MealPlan.movesTo(job: PlanJob, before: Int): Map<String, Int> = foodsMovedBy(job).mapNotNull { food ->
    times[food]?.let { food to (serve - (it.start - (job.before - before))).mod(DAY) }
}.toMap()

/** Why [job] can't be moved, to tell whoever tried, or null when it can. */
fun MealPlan.whyFixed(job: PlanJob, meal: Meal): String? {
    val at = clockTime(serve, job.before)
    fun hasBegun(food: String) = (meal.log.keys + meal.ticks.filterValues { it }.keys).any { STARTS.matchEntire(it)?.groupValues?.get(1) == food }
    return when {
        job.logged || job.keys.all(meal::isDone) -> "This is already done. If it was at another time, tap $at to enter it."
        job.kind == JobKind.HEAT -> "Heating follows the food. Move the food that goes in first, and this goes with it."
        job.kind == JobKind.PREP -> "Prep is fitted in before the food is needed. Move one of the food’s other steps instead."
        job.keys.all(meal::isSkipped) -> "This step is skipped. Undo that first to move it."
        foodsMovedBy(job).any(::hasBegun) -> "This food is already cooking, so this stays at $at. If you do it at another time, tap $at to enter it."
        foodsMovedBy(job).none { it in times } -> "This step can’t be moved."
        else -> null
    }
}

/** The food that [job] says has been moved: only the step where it goes in, so that it's said once. */
fun MealPlan.movedAt(job: PlanJob): FoodTime? = job.foods.firstNotNullOfOrNull { food ->
    val time = times[food]?.takeIf { it.was != null && it.was != it.start } ?: return@firstNotNullOfOrNull null
    val own = jobs.filter { food in it.foods }
    time.takeIf { job == (own.find { it.kind == JobKind.IN } ?: own.lastOrNull()) }
}

/** "Ready at 17:15, 5 min before serving". */
fun MealPlan.readyText(time: FoodTime): String {
    val early = time.ready - end
    val beside = if (early == 0) "when you serve" else "${wait(abs(early))} ${if (early > 0) "before serving" else "after serving"}"
    return "Ready at ${clockTime(serve, time.ready)}, $beside"
}

/** Minutes after serving that [time]'s food is ready, or null when it's in time. */
fun MealPlan.lateBy(time: FoodTime): Int? = (end - time.ready).takeIf { it > 0 }

/** A serving time that waits for [time]'s food, rounded up to five minutes as serving times are. */
fun MealPlan.serveFor(time: FoodTime): String = clockTime(ceil((serve - time.ready) / 5.0).toInt() * 5, 0)

/** [Meal.moves] for serving at [serve] instead: food that hasn't gone in moves by as much as serving does. */
fun Meal.movesFor(serve: String): Map<String, Int> {
    val later = nearest(minuteOfDay(serve) - minuteOfDay(this.serve))
    val begun = log.keys.mapNotNull { STARTS.matchEntire(it)?.groupValues?.get(1) }
    return if (later == 0) emptyMap() else moves.filterKeys { it !in begun }.mapValues { (it.value + later).mod(DAY) }
}

/** The first thing that cooks a food, or anything after it. */
private val STARTS = Regex("(.+)-(?:c\\d+|in|out)")
