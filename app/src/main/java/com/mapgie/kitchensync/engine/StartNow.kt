package com.mapgie.kitchensync.engine

import com.mapgie.kitchensync.data.model.Food
import com.mapgie.kitchensync.data.model.Meal
import com.mapgie.kitchensync.data.model.PlannerSettings
import com.mapgie.kitchensync.ui.planner.day
import java.time.LocalDateTime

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
 * Any prep to do first and not yet ticked comes before the first timed step.
 *
 * Null when there's nothing to time, or when it's already being cooked: a ticked step has
 * happened, so the rest is moved by logging times or changing the serving time.
 */
fun startNow(meal: Meal, foods: Map<String, Food>, settings: PlannerSettings, now: LocalDateTime): StartNow? {
    val again = meal.day()?.let { it < now.toLocalDate() } == true || meal.ticks[SERVE_KEY] == true
    val fresh = if (again) meal.uncooked() else meal
    val plan = planMeal(fresh, foods, settings)
    if (plan.jobs.isEmpty()) return null
    if (fresh.log.isNotEmpty() || plan.jobs.any { job -> job.keys.any { fresh.ticks[it] == true } }) return null

    val prep = plan.before.filter { fresh.ticks[it.key] != true }.sumOf { it.minutes }
    val firstStep = now.withSecond(0).withNano(0).plusMinutes(prep.toLong())
    val serve = firstStep.plusMinutes(plan.start.toLong())
    return StartNow(
        // The date is the day it's served, which late in the evening is tomorrow
        meal = fresh.copy(date = serve.toLocalDate().toString(), serve = clockTime(serve.hour * 60 + serve.minute, 0)),
        prep = prep,
        firstStep = firstStep,
        serve = serve,
        again = again,
    )
}
