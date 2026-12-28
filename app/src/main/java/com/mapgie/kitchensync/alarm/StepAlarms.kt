package com.mapgie.kitchensync.alarm

import com.mapgie.kitchensync.data.model.Meal
import com.mapgie.kitchensync.data.model.PlannerData
import com.mapgie.kitchensync.engine.MealPlan
import com.mapgie.kitchensync.engine.planMeal
import com.mapgie.kitchensync.ui.planner.day
import com.mapgie.kitchensync.ui.planner.plural
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import kotlinx.serialization.json.put
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/*
 * When alarms ring, and what they say. Free of Android, so StepAlarmsTest can hold it to its word.
 *
 * Alarms are never stored: they're worked out from the plan each time, so a step that
 * moves or gets ticked off takes its alarm with it.
 */

/** Which style an alarm arrives in. Saved by name. */
enum class AlarmStyle {
    /** Rings on the alarm volume until answered. */
    ALARM,
    NOTIFICATION,
    SILENT;

    companion object {
        fun of(name: String) = entries.find { it.name == name } ?: ALARM
    }
}

/** A step still to do, and when the plan says to do it. */
data class StepAlarm(
    val mealId: String,
    val keys: List<String>,
    val title: String,
    val detail: String,
    val at: Instant,
    /** False for a reminder to begin something, which "Done" would wrongly tick off. */
    val canTick: Boolean = true,
) {
    val ids get() = keys.map { "$mealId$ID_SEPARATOR$it" }
}

private const val ID_SEPARATOR = "\n"

/** Turns alarm ids back into the job keys to tick, by meal. */
fun keysByMeal(ids: List<String>): Map<String, List<String>> =
    ids.groupBy({ it.substringBefore(ID_SEPARATOR) }, { it.substringAfter(ID_SEPARATOR) })

/** Every step still to do in meals from yesterday on. Yesterday's count because a late dinner can pass midnight. */
fun stepAlarms(data: PlannerData, today: LocalDate, zone: ZoneId): List<StepAlarm> {
    val foods = data.foods.associateBy { it.id }
    return data.meals.flatMap { meal ->
        val day = meal.day()?.takeIf { it >= today.minusDays(1) } ?: return@flatMap emptyList()
        // One meal that can't be planned mustn't cost the others their alarms
        val plan = runCatching { planMeal(meal, foods, data.settings) }.getOrNull() ?: return@flatMap emptyList()
        stepsLeft(meal, plan, day.atStartOfDay().plusMinutes(plan.serve.toLong()).atZone(zone).toInstant())
    }
}

private fun stepsLeft(meal: Meal, plan: MealPlan, serve: Instant): List<StepAlarm> {
    fun at(before: Int) = serve.minus(Duration.ofMinutes(before.toLong()))
    fun ticked(key: String) = meal.ticks[key] == true

    if (plan.jobs.isEmpty() && plan.before.isEmpty()) return emptyList()
    return buildList {
        if (plan.beforeTotal > 0 && plan.before.none { ticked(it.key) }) {
            add(
                StepAlarm(
                    meal.id, plan.before.map { it.key }, "Start the prep",
                    "${meal.name}: about ${plural(plan.beforeTotal, "minute", "minutes")} of prep before cooking starts.",
                    at(plan.start + plan.beforeTotal), canTick = false,
                ),
            )
        }
        plan.jobs.filterNot { it.logged || it.keys.all(::ticked) }
            .forEach { add(StepAlarm(meal.id, it.keys, it.title, it.detail, at(it.before))) }
        if (!ticked(SERVE_KEY)) add(StepAlarm(meal.id, listOf(SERVE_KEY), "Serve up", meal.name, at(plan.end)))
    }
}

/** The key the Cook screen ticks for "Serve up". */
private const val SERVE_KEY = "serve"

/** What has already rung on this phone, and what it was asked to ring again. */
data class AlarmMemory(
    val rung: Map<String, Instant> = emptyMap(),
    val snoozed: Map<String, Instant> = emptyMap(),
) {
    fun afterRinging(steps: List<StepAlarm>, now: Instant): AlarmMemory {
        val ids = steps.flatMap { it.ids }
        return AlarmMemory(rung + ids.associateWith { now }, snoozed - ids.toSet()).without(before = now.minus(KEEP))
    }

    fun snooze(ids: List<String>, until: Instant) = copy(snoozed = snoozed + ids.associateWith { until })

    private fun without(before: Instant) =
        AlarmMemory(rung.filterValues { it >= before }, snoozed.filterValues { it >= before })

    fun encode(): String {
        fun times(from: Map<String, Instant>) = JsonObject(from.mapValues { JsonPrimitive(it.value.toEpochMilli()) })
        return buildJsonObject {
            put("rung", times(rung))
            put("snoozed", times(snoozed))
        }.toString()
    }

    companion object {
        private val KEEP = Duration.ofDays(2)

        fun decode(text: String?): AlarmMemory = runCatching {
            val saved = Json.parseToJsonElement(text!!).jsonObject
            fun times(name: String) =
                saved.getValue(name).jsonObject.mapValues { Instant.ofEpochMilli(it.value.jsonPrimitive.long) }
            AlarmMemory(times("rung"), times("snoozed"))
        }.getOrDefault(AlarmMemory())
    }
}

/** What to ring now, and when to wake up next. */
data class AlarmPlan(
    val due: List<StepAlarm>,
    /** In the past when something is due. */
    val nextRing: Instant?,
    /** When to look for changes from the other phone, if this one is asleep. */
    val nextCheck: Instant?,
) {
    /** When to wake up and ring. After a ring that [failed], it waits a moment before trying again. */
    fun ringAt(now: Instant, failed: Boolean = false): Instant? =
        nextRing?.let { if (failed) maxOf(it, now.plus(RETRY)) else it }
}

fun alarmPlan(steps: List<StepAlarm>, memory: AlarmMemory, now: Instant): AlarmPlan {
    val rings = steps.mapNotNull { step -> step.nextRing(memory)?.let { step to it } }
        .filter { (_, at) -> at >= now.minus(TOO_LATE) }
    val ahead = rings.map { it.second }.filter { it > now }.minOrNull()
    return AlarmPlan(
        due = rings.filter { it.second <= now }.map { it.first },
        nextRing = rings.minOfOrNull { it.second },
        nextCheck = ahead?.let { next ->
            val cookingFrom = next.minus(WATCH_BEFORE)
            if (now < cookingFrom) cookingFrom else now.plus(CHECK_EVERY).takeIf { it < next }
        },
    )
}

/** Null once it has rung, unless the plan has since moved it later. */
private fun StepAlarm.nextRing(memory: AlarmMemory): Instant? {
    ids.mapNotNull(memory.snoozed::get).maxOrNull()?.let { return it }
    val rung = ids.map { memory.rung[it] ?: return at }.max()
    return at.takeIf { it > rung.plus(NUDGE) }
}

/** Steps missed by more than this, say with the phone switched off, are left alone. */
private val TOO_LATE = Duration.ofMinutes(10)

private val RETRY = Duration.ofMinutes(1)

/** The plan shuffles steps by a minute to keep them apart. That isn't worth ringing twice for. */
private val NUDGE = Duration.ofSeconds(90)

private val WATCH_BEFORE = Duration.ofHours(1)
private val CHECK_EVERY = Duration.ofMinutes(5)

/** How long "Again in 2 min" waits. */
val SNOOZE: Duration = Duration.ofMinutes(2)

/** One ring. Steps due together share it. */
data class Alert(
    val ids: List<String>,
    /** The ones "Done" ticks off. */
    val tickIds: List<String>,
    val title: String,
    val text: String,
    val at: Instant,
) {
    /** Everything that posts, silences or clears this alert has to use the same number. */
    val notifyId get() = ids.joinToString().hashCode()
}

fun alertFor(due: List<StepAlarm>): Alert {
    val steps = due.sortedBy { it.at }
    val only = steps.singleOrNull()
    return Alert(
        ids = steps.flatMap { it.ids },
        tickIds = steps.filter { it.canTick }.flatMap { it.ids },
        title = only?.title ?: "${steps.size} things to do now",
        text = only?.detail ?: steps.joinToString("\n") { "• ${it.title}" },
        at = steps.first().at,
    )
}
