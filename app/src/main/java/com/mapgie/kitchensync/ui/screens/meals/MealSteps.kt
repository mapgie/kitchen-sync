package com.mapgie.kitchensync.ui.screens.meals

import com.mapgie.kitchensync.data.model.Meal
import com.mapgie.kitchensync.engine.MealPlan
import com.mapgie.kitchensync.engine.SERVE_KEY
import com.mapgie.kitchensync.engine.clockTime
import com.mapgie.kitchensync.ui.screens.cook.hasSkipped

enum class StepState(val text: String) { DONE("Done"), SKIPPED("Skipped") }

/** One step as the read-only view of a meal shows it. [state] is null for one that was never ticked or skipped. */
data class ViewedStep(val time: String?, val title: String, val detail: String, val state: StepState?)

/** Everything there is to do for [meal], prep first, at the times it happened or is planned for. */
internal fun viewedSteps(meal: Meal, plan: MealPlan): List<ViewedStep> {
    fun state(done: Boolean, skipped: Boolean) = if (done) StepState.DONE else StepState.SKIPPED.takeIf { skipped }
    val prep = plan.before.map {
        ViewedStep(
            null, "${it.name}: ${it.what.replaceFirstChar(Char::lowercaseChar)}", if (it.minutes > 0) "About ${it.minutes} min" else "",
            state(meal.isDone(it.key), meal.isSkipped(it.key)),
        )
    }
    val jobs = plan.jobs.map {
        ViewedStep(clockTime(plan.serve, it.before), it.title, it.detail, state(it.keys.all(meal::isDone), meal.hasSkipped(it)))
    }
    // A meal finished on another day was served then
    if (jobs.isEmpty() || meal.finishedIn != null) return prep + jobs
    return prep + jobs + ViewedStep(clockTime(plan.serve, plan.end), "Serve up", "", state(meal.isDone(SERVE_KEY), false))
}
