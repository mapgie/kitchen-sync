package com.mapgie.kitchensync.alarm

import com.mapgie.kitchensync.data.model.Meal
import com.mapgie.kitchensync.data.model.PlannerData
import com.mapgie.kitchensync.engine.SERVE_KEY
import com.mapgie.kitchensync.engine.begins
import com.mapgie.kitchensync.engine.planMeal
import com.mapgie.kitchensync.ui.planner.day
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId

/*
 * How a timer gets to the other phone, for meals set to ring on both. It travels in the meal, as
 * ticks do. Each phone copies it into its own timers and says so in the meal, so a phone takes a
 * timer once and the one that set it can tell whether the other has it.
 */

/** A timer as the phones sharing it see it. */
internal class SharedTimer(
    val timer: CookTimer,
    /** The phones that have it, or had it until it rang. */
    val on: Set<String>,
    /** Set once somebody has stopped it for everyone. */
    val ended: Ending?,
)

/** Leaves out any this version can't read. */
private fun Meal.sharedTimers(): Map<String, SharedTimer> = timers.mapNotNull { (id, _) -> sharedTimer(id)?.let { id to it } }.toMap()

private fun Meal.sharedTimer(id: String): SharedTimer? = runCatching {
    val saved = timers.getValue(id)
    SharedTimer(
        saved.toTimer().copy(id = id),
        saved[ON]?.jsonObject.orEmpty().filterValues { it.jsonPrimitive.content == "true" }.keys,
        // An ending a newer version added still means it's over
        saved[ENDED]?.jsonPrimitive?.content?.let { name -> Ending.entries.find { it.name == name } ?: Ending.CANCELLED },
    )
}.getOrNull()

/** This timer as the other phone sees it, or null when it has never been shared. */
internal fun CookTimer.shared(data: PlannerData): SharedTimer? = data.meals.find { it.id == mealId }?.sharedTimer(id)

/** Setting a timer again for the same wait replaces it, whichever phones the two were set on. */
private fun SharedTimer.isReplacedBy(other: SharedTimer) =
    timer.isSameWait(other.timer.mealId, other.timer.from, other.timer.to, other.timer.until) &&
        compareValuesBy(timer, other.timer, { it.started }, { it.id }) < 0

internal class TimerChange(val mealId: String, val timerId: String, val patch: JsonObject)

internal class TimerSharing(
    /** What this phone should be running. */
    val timers: List<CookTimer>,
    /** The ones the other phone has stopped. */
    val ended: List<PastTimer>,
    /** What to save in the meals for the other phone. */
    val changes: List<TimerChange>,
)

/** Works out what phone [me], running [mine], should take from the other phone and tell it. */
internal fun shareTimers(mine: List<CookTimer>, data: PlannerData, me: String, now: Instant, zone: ZoneId): TimerSharing {
    val timers = mutableListOf<CookTimer>()
    val ended = mutableListOf<PastTimer>()
    val changes = mutableListOf<TimerChange>()
    fun has(timer: CookTimer, here: Boolean) =
        changes.add(TimerChange(timer.mealId, timer.id, JsonObject(mapOf(ON to JsonObject(mapOf(me to JsonPrimitive(here)))))))

    val together = data.meals.filter { it.ringBoth }.associate { it.id to it.sharedTimers() }
    mine.forEach { timer ->
        val shared = together[timer.mealId]
        val theirs = shared?.get(timer.id)
        when {
            // Its meal has gone, or it's a quick timer. Neither is anything to do with the other phone.
            timer.id.isEmpty() || data.meals.none { it.id == timer.mealId } -> timers += timer
            // Set there, and since then the meal was told to ring on one phone, or was started again
            timer.theirs && theirs == null -> {
                ended += timer.past(Ending.CANCELLED, now)
                // Said only if it's still there, so turning the setting back on brings it back
                if (timer.shared(data) != null) has(timer, false)
            }
            shared == null -> timers += timer
            theirs == null -> {
                timers += timer
                changes += TimerChange(
                    timer.mealId, timer.id,
                    JsonObject(timer.toJson() + (ON to JsonObject(mapOf(me to JsonPrimitive(true))))),
                )
            }
            theirs.ended != null -> ended += timer.past(theirs.ended, now)
            shared.values.any(theirs::isReplacedBy) -> Unit
            else -> {
                timers += timer.copy(title = theirs.timer.title)
                if (me !in theirs.on) has(timer, true)
            }
        }
    }
    together.values.forEach { shared ->
        shared.values.filter { new ->
            new.ended == null && me !in new.on && mine.none { it.id == new.timer.id } && shared.values.none(new::isReplacedBy) &&
                !new.timer.isOver(data) && (new.timer.following(data, now, zone).let { it.due ?: it.ends }) >= now.minus(TOO_LATE)
        }.forEach { new ->
            timers += new.timer.copy(theirs = true)
            has(new.timer, true)
        }
    }
    return TimerSharing(timers, ended, changes)
}

internal fun ended(ending: Ending) = JsonObject(mapOf(ENDED to JsonPrimitive(ending.name)))
internal fun renamed(name: String) = JsonObject(mapOf("title" to JsonPrimitive(name)))

/** Says whether the other phone has this timer, for a meal that rings on both. Null for any other timer. */
fun CookTimer.otherPhone(data: PlannerData): String? {
    if (data.meals.find { it.id == mealId }?.ringBoth != true) return null
    val shared = shared(data) ?: return null
    return if (shared.on.size > 1) "On both phones." else "Not on the other phone yet. It needs Kitchen Sync open there."
}

/**
 * The meal that phones should be listening for timers for. From half an hour before its first
 * step until it's served, or two hours after it should have been.
 */
fun cookingTogether(data: PlannerData, now: LocalDateTime): Meal? = data.meals.find { meal ->
    if (!meal.ringBoth || meal.isDone(SERVE_KEY)) return@find false
    val day = meal.day() ?: now.toLocalDate()
    // Saves working out the plan of every old meal
    if (day !in now.toLocalDate().minusDays(1)..now.toLocalDate().plusDays(1)) return@find false
    val plan = planMeal(meal, data.foods.associateBy { it.id }, data.settings)
    val serve = day.atStartOfDay().plusMinutes(plan.serve.toLong())
    val starts = serve.minusMinutes((plan.begins(meal) ?: 0).toLong() + plan.beforeTotal + 30)
    now in starts..serve.plusHours(2)
}

private const val ON = "on"
private const val ENDED = "ended"
