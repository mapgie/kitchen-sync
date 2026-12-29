package com.mapgie.kitchensync.alarm

import com.mapgie.kitchensync.data.model.Meal
import com.mapgie.kitchensync.data.model.PlannerData
import com.mapgie.kitchensync.engine.JobKind
import com.mapgie.kitchensync.engine.MealPlan
import com.mapgie.kitchensync.engine.PlanJob
import com.mapgie.kitchensync.engine.planMeal
import com.mapgie.kitchensync.ui.planner.day
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/*
 * Which steps can ding, and when. Free of Android, like CookTimers.kt. A ding is one short sound
 * and a buzz just before a step, with nothing to dismiss. Each is off until someone taps its bell.
 */

/** A step whose bell is on, on this phone. [day] is when it was tapped, which is the day of a meal without a date. */
data class StepDing(val mealId: String, val key: String, val day: LocalDate) {
    /** The day before still counts, as a late dinner can go on past midnight. */
    fun isOver(data: PlannerData, today: LocalDate): Boolean {
        val meal = data.meals.find { it.id == mealId } ?: return true
        return (meal.day() ?: day) < today.minusDays(1)
    }

    // A meal's id has no spaces, and a key might
    fun encode() = "$day $mealId $key"

    companion object {
        fun decode(text: String): StepDing? = runCatching {
            val (day, meal, key) = text.split(' ', limit = 3)
            StepDing(meal, key, LocalDate.parse(day))
        }.getOrNull()
    }
}

/** How long before a step it can ding, in seconds. */
val DING_CHOICES = listOf(5, 10, 30, 60, 120, 300)
const val DEFAULT_DING_SECONDS = 5

/** "5 seconds" or "1 minute". */
fun dingText(seconds: Int): String = when {
    seconds < 60 -> "$seconds seconds"
    seconds == 60 -> "1 minute"
    else -> "${seconds / 60} minutes"
}

/** Any later than this after its step, and a ding would only confuse. */
val DING_TOO_LATE: Duration = Duration.ofSeconds(30)

/** A step of one food, or a one-off step: which it belongs to, then which step it is. */
private val STEP = Regex("(.+)-(?:([cwsf])\\d+(?:-\\d+)?|out|in|(p)\\d+)")

/**
 * The jobs with nothing before them to set a timer from, so nothing else would tell anyone they're
 * due: heating an oven, a food's first prep, and its first step of cooking. Food that goes in as
 * the oven gets hot isn't one, because heating the oven offers a timer.
 */
fun MealPlan.firstSteps(meal: Meal): Set<String> {
    val heating = jobs.filter { it.kind == JobKind.HEAT }.flatMap { it.keys }.toSet()
    val timed = countdowns.filter { it.from in heating }.flatMap { it.to }.toSet()
    val firsts = jobs.flatMap { job -> job.keys.map { it to job.before } }
        .filterNot { (key, _) -> key in heating || meal.isSkipped(key) }
        // Prep never offers a timer, so cooking has its own first step
        .groupBy { (key, _) -> STEP.matchEntire(key)?.let { it.groupValues[1] to it.groupValues[3] } }
        .filterKeys { it != null }
        .flatMap { (_, steps) -> steps.maxOf { it.second }.let { first -> steps.filter { it.second == first } } }
        .map { it.first }
    return heating + (firsts - timed)
}

/** When a job [before] minutes before serving is due. */
private fun MealPlan.due(meal: Meal, day: LocalDate, before: Int, zone: ZoneId): Instant =
    (meal.day() ?: day).atStartOfDay().plusMinutes((serve - before).toLong()).atZone(zone).toInstant()

private fun Meal.isWaiting(key: String) = !isDone(key) && !isSkipped(key)

/** The keys [job]'s bell is for. Empty when it has no bell: it isn't a first step, it's done, or it's due already. */
fun bellKeys(plan: MealPlan, meal: Meal, job: PlanJob, now: Instant, today: LocalDate, zone: ZoneId): Set<String> {
    if (job.logged || plan.due(meal, today, job.before, zone) <= now) return emptySet()
    return job.keys.filterTo(mutableSetOf()) { meal.isWaiting(it) } intersect plan.firstSteps(meal)
}

/** A meal without a date is always today's, so a bell tapped yesterday doesn't count. */
fun Collection<StepDing>.isOn(meal: Meal, keys: Set<String>, today: LocalDate) =
    any { it.mealId == meal.id && it.key in keys && (meal.day() != null || it.day == today) }

/** When each step to ding for is due. Steps at the same moment share one. */
fun Collection<StepDing>.moments(data: PlannerData, zone: ZoneId): Set<Instant> = groupBy { it.mealId }.flatMapTo(sortedSetOf()) { (id, dings) ->
    val meal = data.meals.find { it.id == id } ?: return@flatMapTo emptyList()
    val plan = planMeal(meal, data.foods.associateBy { it.id }, data.settings)
    val firsts = plan.firstSteps(meal)
    dings.mapNotNull { ding ->
        val job = plan.jobs.find { ding.key in it.keys && !it.logged }
        if (job == null || ding.key !in firsts || !meal.isWaiting(ding.key)) null else plan.due(meal, ding.day, job.before, zone)
    }
}
