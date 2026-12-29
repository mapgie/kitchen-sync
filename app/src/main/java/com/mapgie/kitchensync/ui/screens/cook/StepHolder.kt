package com.mapgie.kitchensync.ui.screens.cook

import androidx.compose.foundation.lazy.LazyListState
import com.mapgie.kitchensync.data.model.Meal
import com.mapgie.kitchensync.engine.MealPlan
import com.mapgie.kitchensync.engine.PlanJob
import kotlin.math.abs

/** The key of a job's row. It can change with a new time, as jobs done in one trip are joined, so look jobs up by [PlanJob.keys]. */
internal val PlanJob.id get() = keys.joinToString("|")

/** How many jobs come before "Serve up" in the list. Food that has been moved can be ready after it. */
internal val MealPlan.servedAt get() = jobs.count { it.before >= end }

/** Where the job at [at] is among the rows, counting "Serve up". */
private fun MealPlan.rowOf(at: Int) = if (at >= servedAt) at + 1 else at

/**
 * Keeps the Cook screen's list where someone was looking. A new time sorts the steps again, and left to itself the list
 * follows whichever row is at its top, wherever that has gone. This moves the list so that the step in hand stays put
 * on the screen, and the others move around it.
 */
internal class StepHolder(private val list: LazyListState) {
    /** Where a step's row was: how many rows come [above] all the steps, and how far down the screen it started. */
    private data class Row(val job: PlanJob, val above: Int, val offset: Int)

    private var held: Row? = null
    private var was: Pair<Meal, MealPlan>? = null

    private fun rows(plan: MealPlan): List<Row> {
        val seen = list.layoutInfo.visibleItemsInfo.associateBy { it.key }
        return plan.jobs.mapIndexedNotNull { i, job -> seen[job.id]?.let { Row(job, it.index - plan.rowOf(i), it.offset) } }
    }

    /** Call as [job] is ticked, skipped or given a time, to keep it where it is once that's saved. */
    fun hold(plan: MealPlan, job: PlanJob) {
        // The top of a step with its time entry open can be off the screen. It's brought back, or closing that would lose it.
        held = rows(plan).find { it.job == job }?.let { it.copy(offset = it.offset.coerceAtLeast(0)) }
        held?.let { put(plan, it) }
    }

    /** Someone has scrolled, so they're no longer looking at what was held. */
    fun letGo() { held = null }

    /** Call with every new plan, before it's drawn. [open] is a key of the step whose time is being entered. */
    fun settle(meal: Meal, plan: MealPlan, open: String?) {
        val (oldMeal, oldPlan) = was.also { was = meal to plan } ?: return
        if (oldPlan === plan && oldMeal == meal) return
        val mine = held.also { held = null }
        if (mine != null) return put(plan, mine)
        // From here on it's a change from somewhere else, such as the other phone
        if (list.isScrollInProgress) return
        val rows = rows(oldPlan)
        val row = rows.find { open in it.job.keys }
            // Above the steps nothing is sorted, so there the list is right to stay with its top row
            ?: rows.takeIf { it.firstOrNull()?.job?.id == list.layoutInfo.visibleItemsInfo.firstOrNull()?.key }
                ?.let { seen -> steadiest(seen.map { it.job }, plan.jobs, oldMeal.log, meal.log)?.let(seen::get) }
        row?.let { put(plan, it) }
    }

    private fun put(plan: MealPlan, row: Row) {
        val at = plan.jobs.indexOfFirst { job -> job.keys.any(row.job.keys::contains) }
        if (at >= 0) list.requestScrollToItem(row.above + plan.rowOf(at), -row.offset)
    }
}

/** Which of the steps on the screen to keep still when others change: the one that moves least, and not one just given a time. */
internal fun steadiest(seen: List<PlanJob>, jobs: List<PlanJob>, oldLog: Map<String, Int>, log: Map<String, Int>): Int? =
    seen.indices
        .filter { i -> seen[i].keys.none { oldLog[it] != log[it] } }
        .mapNotNull { i -> jobs.find { job -> job.keys.any(seen[i].keys::contains) }?.let { i to abs(it.before - seen[i].before) } }
        .minByOrNull { it.second }?.first
