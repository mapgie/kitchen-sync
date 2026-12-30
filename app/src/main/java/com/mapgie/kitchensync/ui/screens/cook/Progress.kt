package com.mapgie.kitchensync.ui.screens.cook

import com.mapgie.kitchensync.data.model.Meal
import com.mapgie.kitchensync.engine.MealPlan
import com.mapgie.kitchensync.engine.PlanJob
import com.mapgie.kitchensync.engine.SERVE_KEY
import com.mapgie.kitchensync.engine.clockTime
import com.mapgie.kitchensync.engine.wait
import com.mapgie.kitchensync.ui.planner.day
import com.mapgie.kitchensync.ui.planner.dayText
import java.time.Duration
import java.time.LocalDateTime
import java.time.temporal.ChronoUnit

/** Jobs that start together, and when, such as "Now" or "Next, in 5 min". */
internal data class Moment(
    val label: String,
    val jobs: List<PlanJob>,
    /** It's time to do these. */
    val due: Boolean = false,
)

/** Where the cook is in the plan. */
internal data class Progress(
    /** Minutes before serving, or null when it isn't time for this meal. */
    val left: Int?,
    /** The one thing to look at: what to do now, or else what's coming up. */
    val main: Moment? = null,
    /** What follows [main]. */
    val then: Moment? = null,
    /** Said instead when there's no job to show. Null too once a meal is finished, when there's nothing left to say. */
    val note: String? = null,
    /** The food is ready, so there's time to say how it was. */
    val served: Boolean = false,
)

/**
 * A job stays "now" until it's ticked or the next one is due, so the plan keeps up
 * with someone who doesn't tick things off.
 */
internal fun progress(plan: MealPlan, meal: Meal, now: LocalDateTime): Progress {
    val today = now.toLocalDate()
    val minute = now.hour * 60 + now.minute
    // By date as well as time, because a late dinner can start the day before it's served
    val serve = meal.day()?.atStartOfDay()?.plusMinutes(plan.serve.toLong())
    val left = serve?.let { Duration.between(now.truncatedTo(ChronoUnit.MINUTES), it).toMinutes().toInt() }
        // Food that has been moved can still be cooking after serving. Its steps don't wait for ever for a tick
        ?.takeIf { left ->
            left <= plan.start && (left >= plan.end || plan.jobs.any { it.before < plan.end && it.before <= left + OVERDUE && !it.keys.all(meal::isDone) && !meal.hasSkipped(it) })
        }
    fun at(before: Int) = clockTime(plan.serve, before)
    fun undone(job: PlanJob) = !job.keys.all(meal::isDone)
    val jobs = plan.jobs.filterNot(meal::hasSkipped)
    fun together(jobs: List<PlanJob>) = jobs.groupBy { it.before }.toSortedMap(reverseOrder()).toList()

    // Serving time can pass before anyone has begun
    val cooked = meal.isDone(SERVE_KEY) || plan.jobs.any { job -> job.keys.any(meal::isDone) }
    if (plan.jobs.isEmpty()) return Progress(left, note = "Add some foods to this meal.")
    if (left == null) {
        if (meal.day() == today && minute > plan.serve) return Progress(null, note = "Serving time was ${meal.serve}.".takeIf { jobs.isEmpty() || jobs.any(::undone) }, served = cooked)
        val coming = together(jobs)
        if (coming.isEmpty()) return Progress(null, note = "Every step is skipped.")
        val starts = serve?.minusMinutes(coming[0].first.toLong())?.toLocalDate()
        val day = if (starts == today) "First" else "First, ${dayText(starts, today)}"
        return Progress(
            left = null,
            main = coming[0].let { (before, jobs) -> Moment("$day at ${at(before)}", jobs) },
            then = coming.getOrNull(1)?.let { (before, jobs) -> Moment("Then at ${at(before)}", jobs) },
        )
    }

    val latest = jobs.filter { it.before >= left }.minOfOrNull { it.before }
    val due = jobs.filter { it.before == latest && undone(it) }
    val coming = together(jobs.filter { it.before < left && undone(it) })
    fun next(moment: Pair<Int, List<PlanJob>>) = Moment("Next, in ${wait(left - moment.first)}", moment.second)
    return when {
        due.isNotEmpty() -> Progress(
            left = left,
            main = Moment(if (latest == left) "Now" else "Now, since ${at(due[0].before)}", due, due = true),
            then = coming.firstOrNull()?.let(::next),
        )
        coming.isNotEmpty() -> Progress(
            left = left,
            main = next(coming[0]),
            then = coming.getOrNull(1)?.let { (before, jobs) -> Moment("Then at ${at(before)}", jobs) },
        )
        // Someone who ticks ahead of time still has to wait for the food
        left > maxOf(plan.end, 0) -> Progress(left, note = "Everything’s done. Serve up in ${wait(left - maxOf(plan.end, 0))}.")
        else -> Progress(left, served = cooked)
    }
}

/** Whether Cook asks how a meal was. [notNow] is the meal someone last said not to ask about. */
data class Rating(val notNow: String, val onNotNow: (String) -> Unit) {
    /** One that already has something stays, so that it can be changed. */
    fun asks(meal: Meal, hasPhoto: Boolean) = meal.stars > 0 || hasPhoto || meal.id != notNow
}

/** How many minutes a step that's after serving stays due without a tick. */
private const val OVERDUE = 30

/** Nobody is going to do any of this job. */
internal fun Meal.hasSkipped(job: PlanJob) = job.keys.all(::isSkipped)
