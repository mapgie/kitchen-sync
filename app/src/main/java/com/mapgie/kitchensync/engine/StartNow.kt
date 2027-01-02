package com.mapgie.kitchensync.engine

import com.mapgie.kitchensync.data.model.Food
import com.mapgie.kitchensync.data.model.Meal
import com.mapgie.kitchensync.data.model.PlannerSettings
import com.mapgie.kitchensync.ui.planner.day
import java.time.LocalDateTime

/** When the first step that isn't skipped is, in minutes before serving. Null when there's none. */
fun MealPlan.begins(meal: Meal): Int? = jobs.filterNot { it.keys.all(meal::isSkipped) }.maxOfOrNull { it.before }

/** What starting a meal this minute would do to it. */
data class StartNow(
    /** The meal with its new date and serving time. A new cook of it when [again] is set, still with the old id. */
    val meal: Meal,
    /** Minutes of prep to finish before the first timed step. */
    val prep: Int,
    val firstStep: LocalDateTime,
    val serve: LocalDateTime,
    /** This meal has been cooked, so it's left as it is and cooked again as a new one. */
    val again: Boolean,
)

/**
 * Moves [meal] so that it begins at [now], keeping every step as far from serving as it was.
 * Any prep to do first comes before the first timed step. Steps that are skipped take no time,
 * and prep that's ticked has been done.
 *
 * Null when there's nothing to time, or when it's already being cooked: a ticked step has
 * happened, so the rest is moved by logging times or changing the serving time.
 */
fun startNow(meal: Meal, foods: Map<String, Food>, settings: PlannerSettings, now: LocalDateTime): StartNow? {
    if (meal.finishedIn != null && meal.day()?.let { it < now.toLocalDate() } != true) return null
    // The rest of a meal that nobody got round to is still waiting to be cooked
    val isWaiting = meal.startedIn != null && meal.ticks.none { it.value }
    val again = meal.day()?.let { it < now.toLocalDate() } == true && !isWaiting || meal.isDone(SERVE_KEY)
    val fresh = if (again) meal.uncooked() else meal.copy(moves = emptyMap())
    val plan = planMeal(fresh, foods, settings)
    val begins = plan.begins(fresh) ?: return null
    if (fresh.log.isNotEmpty() || plan.jobs.any { job -> job.keys.any(fresh::isDone) }) return null

    val prep = plan.before.filterNot { fresh.isDone(it.key) || fresh.isSkipped(it.key) }.sumOf { it.minutes }
    val firstStep = now.withSecond(0).withNano(0).plusMinutes(prep.toLong())
    val serve = firstStep.plusMinutes(begins.toLong())
    return StartNow(
        // The date is the day it's served, which late in the evening is tomorrow
        meal = fresh.copy(date = serve.toLocalDate().toString(), serve = clockTime(serve.hour * 60 + serve.minute, 0)),
        prep = prep,
        firstStep = firstStep,
        serve = serve,
        again = again,
    )
}
