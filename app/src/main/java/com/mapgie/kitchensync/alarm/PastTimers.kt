package com.mapgie.kitchensync.alarm

import com.mapgie.kitchensync.data.model.PlannerData
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.int
import kotlinx.serialization.json.long
import kotlinx.serialization.json.put
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** How a timer ended. */
enum class Ending { RANG, CANCELLED, STEP_DONE, STEP_SKIPPED, MEAL_DELETED, MISSED, DISMISSED }

/** A timer that has ended on this phone. */
data class PastTimer(
    val title: String,
    val mealName: String,
    val ending: Ending,
    val at: Instant,
    /** How long it was set for. Null when that isn't known. */
    val minutes: Int?,
) {
    /** A plain timer with the same name and length, even if this one was for a step. */
    fun again(now: Instant): CookTimer? = minutes?.let { quickTimer(it, now, title) }
}

/** How many are remembered. */
const val MAX_PAST = 20

fun CookTimer.past(ending: Ending, at: Instant) = PastTimer(
    title, mealName, ending, at,
    // To the nearest minute, as a tap lands part-way through one
    minutes = started?.let { ((Duration.between(it, ends).seconds + 30) / 60).toInt().coerceIn(1, MAX_MINUTES) },
)

/** Why [CookTimer.isOver] says so. */
fun CookTimer.endingIn(data: PlannerData): Ending {
    val meal = data.meals.find { it.id == mealId } ?: return Ending.MEAL_DELETED
    return if (overWhen.any(meal::isDone)) Ending.STEP_DONE else Ending.STEP_SKIPPED
}

/** Newest first, without the oldest once there are too many. */
fun List<PastTimer>.adding(ended: List<PastTimer>) = (ended.reversed() + this).sortedByDescending { it.at }.take(MAX_PAST)

/** "Rang at 17:41", with the day if it wasn't [today]. */
fun PastTimer.text(today: LocalDate, zone: ZoneId): String {
    val time = at.atZone(zone)
    val pattern = if (time.toLocalDate() == today) "'at' HH:mm" else "'on' EEE d MMM 'at' HH:mm"
    val whenever = time.format(DateTimeFormatter.ofPattern(pattern, Locale.UK))
    return when (ending) {
        Ending.RANG -> "Rang $whenever"
        Ending.CANCELLED -> "Cancelled $whenever"
        Ending.STEP_DONE -> "Stopped $whenever, when the step was done"
        Ending.STEP_SKIPPED -> "Stopped $whenever, when the step was skipped"
        Ending.MEAL_DELETED -> "Stopped $whenever, when the meal was deleted"
        // It hadn't rung here yet
        Ending.DISMISSED -> "Dismissed on the other phone $whenever"
        Ending.MISSED -> "Didn’t ring. It was due $whenever"
    }
}

fun List<PastTimer>.encodePast(): String = buildJsonArray {
    forEach { past ->
        add(
            buildJsonObject {
                put("title", past.title)
                put("mealName", past.mealName)
                put("ending", past.ending.name)
                put("at", past.at.toEpochMilli())
                past.minutes?.let { put("minutes", it) }
            },
        )
    }
}.toString()

fun decodePast(text: String?): List<PastTimer> = runCatching {
    Json.parseToJsonElement(text!!).jsonArray.map { it.jsonObject }.map { saved ->
        fun text(name: String) = saved.getValue(name).jsonPrimitive.content
        PastTimer(
            text("title"), text("mealName"), Ending.valueOf(text("ending")),
            Instant.ofEpochMilli(saved.getValue("at").jsonPrimitive.long), saved["minutes"]?.jsonPrimitive?.int,
        )
    }
}.getOrDefault(emptyList())
