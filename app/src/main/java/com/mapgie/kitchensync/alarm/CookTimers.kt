package com.mapgie.kitchensync.alarm

import com.mapgie.kitchensync.data.model.Meal
import com.mapgie.kitchensync.data.model.PlannerData
import com.mapgie.kitchensync.engine.Countdown
import com.mapgie.kitchensync.engine.MealPlan
import com.mapgie.kitchensync.engine.SERVE_KEY
import com.mapgie.kitchensync.engine.planMeal
import com.mapgie.kitchensync.ui.planner.day
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import kotlinx.serialization.json.put
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/*
 * Which timers a cook can set, and what one is. Free of Android, so CookTimersTest can hold it
 * to its word. Nothing here ever rings unless somebody sets it.
 */

/** A timer someone could set, now that the step it counts from is ticked. */
data class TimerOffer(
    val mealId: String,
    val mealName: String,
    /** The ticked jobs it counts from. */
    val from: List<String>,
    /** When the wait began, in minutes before serving. */
    val starts: Int,
    /** What to do when it rings. */
    val title: String,
    val detail: String,
    /** The whole wait. */
    val minutes: Int,
    /** When the wait ends, had the timer been set as the step was done. */
    val due: Instant,
    /** Ticking any of these jobs means the wait is over. */
    val overWhen: List<String>,
    /** The jobs it's for. Skipping them stops it. */
    val to: List<String>,
    /**
     * What's ready when it ends, the same for every wait that ends there, whichever step starts it.
     * Empty when it ends with something else, such as the oven being hot.
     */
    val until: List<String> = emptyList(),
) {
    /** Minutes to go, or null when that's no different from the whole wait, or it has passed. */
    fun remaining(now: Instant): Int? = minutesLeft(due, now).takeIf { it in 1 until minutes }

    fun full(now: Instant) = timer(now.plus(Duration.ofMinutes(minutes.toLong())))
    fun rest() = timer(due).copy(due = due)

    private fun timer(ends: Instant) = CookTimer(mealId, mealName, from, title, detail, ends, overWhen, to = to, until = until)
}

/** A timer that's running on this phone, whichever phone set it. */
data class CookTimer(
    val mealId: String,
    val mealName: String,
    val from: List<String>,
    val title: String,
    val detail: String,
    val ends: Instant,
    val overWhen: List<String>,
    /** For "time remaining", when the plan says the wait ends. It moves if the step's done time does. */
    val due: Instant? = null,
    /** The jobs it's for. Skipping them stops it. */
    val to: List<String> = emptyList(),
    /** When it was set. Null for one set by an older version. */
    val started: Instant? = null,
    /** As in [TimerOffer.until]. Empty for a quick timer too, and for one set by an older version. */
    val until: List<String> = emptyList(),
    /** Names it on every phone that has it. Blank for one set by an older version, which is never shared. */
    val id: String = "",
    /** It was set on another phone. */
    val theirs: Boolean = false,
) {
    /**
     * The same wait, whichever length was chosen and whichever step it was set from. One step can
     * start two: to the next step, and to the end of cooking.
     */
    fun isSameWait(meal: String, from: List<String>, to: List<String>, until: List<String>): Boolean {
        val isSameStep = from.any { it in this.from } && (to.any { it in this.to } || to.isEmpty() && this.to.isEmpty())
        return mealId == meal && (isSameStep || until.any { it in this.until })
    }
}

fun CookTimer.isFor(offer: TimerOffer) = isSameWait(offer.mealId, offer.from, offer.to, offer.until)

private fun CookTimer.startsWith(offer: TimerOffer) = from.any { it in offer.from }

/**
 * Leaves out what a timer set from another step already covers. The end of cooking can be timed
 * from putting food in, or from the last thing done to it on the way, and it's one timer either way.
 */
fun List<TimerOffer>.notAlreadyTimed(timers: List<CookTimer>) = filter { offer ->
    val running = timers.filter { it.isFor(offer) }
    running.isEmpty() || running.any { it.startsWith(offer) }
}

/** Steps that are ticked, whose next step isn't. Each stays until the step it's for is ticked off. */
fun timerOffers(plan: MealPlan, meal: Meal, today: LocalDate, zone: ZoneId): List<TimerOffer> {
    fun jobOf(key: String?) = key?.let { plan.jobs.find { job -> key in job.keys } }
    val serve = (meal.day() ?: today).atStartOfDay().plusMinutes(plan.serve.toLong()).atZone(zone).toInstant()

    return plan.countdowns
        .filter { meal.isDone(it.from) && it.over().none(meal::isDone) }
        // Foods turned or taken out in one trip share a timer
        .groupBy { listOf(jobOf(it.from)?.keys, jobOf(it.to.firstOrNull())?.keys ?: it.food, it.ends, it.title) }
        .values.map { together ->
            val first = together.first()
            val next = jobOf(first.to.firstOrNull())
            TimerOffer(
                mealId = meal.id,
                mealName = meal.name,
                from = together.map { it.from },
                starts = first.starts,
                title = first.title ?: next?.title ?: "${first.food} ready",
                detail = if (first.title != null) first.detail else next?.detail.orEmpty(),
                minutes = first.starts - first.ends,
                due = serve.minus(Duration.ofMinutes(first.ends.toLong())),
                overWhen = together.flatMap { it.over() }.distinct(),
                to = together.flatMap { it.to }.distinct(),
                until = together.filter { it.title == null }.flatMap { it.to.ifEmpty { listOf("${it.food} ready") } }.distinct(),
            )
        }
}

/** The ones for whatever was done last. */
fun latestOffers(offers: List<TimerOffer>): List<TimerOffer> {
    val last = offers.minOfOrNull { it.starts }
    return offers.filter { it.starts == last }
}

private fun Countdown.over() = overWhen + SERVE_KEY

/** The step it was for has been done or skipped, here or on the other phone, or its meal has gone. */
fun CookTimer.isOver(data: PlannerData): Boolean {
    if (mealId.isEmpty()) return false
    val meal = data.meals.find { it.id == mealId } ?: return true
    return overWhen.any(meal::isDone) || to.isNotEmpty() && to.all(meal::isSkipped)
}

/**
 * "Time remaining" counts from when the step was done, so correcting that time moves it. If the
 * wait turns out to be over already, it ends now. A timer for a number of minutes stays as set.
 */
fun CookTimer.following(data: PlannerData, now: Instant, zone: ZoneId): CookTimer {
    val meal = data.meals.find { it.id == mealId }?.takeIf { due != null } ?: return this
    val plan = planMeal(meal, data.foods.associateBy { it.id }, data.settings)
    val moved = timerOffers(plan, meal, now.atZone(zone).toLocalDate(), zone).filter(::isFor)
        .let { same -> same.find(::startsWith) ?: same.firstOrNull() }?.due ?: return this
    // A meal without a date is always today's, so after midnight it seems to be a day later
    val isAnotherDay = Duration.between(due, moved).abs() > Duration.ofHours(12)
    return if (moved == due || isAnotherDay) this else copy(due = moved, ends = maxOf(moved, now))
}

/**
 * A timer this late, say because the phone was off, is dropped. Ringing long afterwards
 * helps nobody, and opening the app must never set off old timers.
 */
val TOO_LATE: Duration = Duration.ofMinutes(10)

/** Rounded up, so that it says 1 until the last second has gone. */
fun minutesLeft(ends: Instant, now: Instant): Int = ceilDiv(Duration.between(now, ends).toMillis(), 60_000L).toInt()

private fun ceilDiv(a: Long, b: Long) = -Math.floorDiv(-a, b)

/** "4:05", or "1:04:05". */
fun countdownText(ends: Instant, now: Instant): String {
    val seconds = ceilDiv(Duration.between(now, ends).toMillis(), 1000L).coerceAtLeast(0)
    val (hours, minutes, rest) = Triple(seconds / 3600, seconds / 60 % 60, "%02d".format(seconds % 60))
    return if (hours > 0) "$hours:%02d:$rest".format(minutes) else "$minutes:$rest"
}

/** What a ringing phone says. */
fun ringingTitle(ringing: List<CookTimer>) = ringing.singleOrNull()?.title ?: "${ringing.size} timers finished"
fun ringingText(ringing: List<CookTimer>) =
    ringing.singleOrNull()?.detail ?: ringing.joinToString("\n") { "• ${it.title}" }

/** A plain kitchen timer that belongs to no meal, so nothing but Cancel ends it early. */
fun quickTimer(minutes: Int, now: Instant, name: String = "") = CookTimer(
    "", "", emptyList(), name.trim().ifEmpty { "$minutes minute timer" }, "Time’s up.", now.plus(Duration.ofMinutes(minutes.toLong())), emptyList(),
)

/** Longer names wouldn't fit on the alarm. */
const val MAX_NAME = 40

/** The longest quick timer. */
const val MAX_MINUTES = 24 * 60

/** [presets] with [minutes] added, shortest first. */
fun withPreset(presets: List<Int>, minutes: Int): List<Int> =
    if (minutes in 1..MAX_MINUTES) (presets + minutes).distinct().sorted() else presets

fun List<CookTimer>.encode(): String = buildJsonArray {
    forEach { timer -> add(JsonObject(timer.toJson() + mapOf("id" to JsonPrimitive(timer.id), "theirs" to JsonPrimitive(timer.theirs)))) }
}.toString()

/** Everything about a timer that's the same on every phone. */
internal fun CookTimer.toJson() = buildJsonObject {
    put("meal", mealId)
    put("mealName", mealName)
    put("from", buildJsonArray { from.forEach { add(it) } })
    put("title", title)
    put("detail", detail)
    put("ends", ends.toEpochMilli())
    put("to", buildJsonArray { to.forEach { add(it) } })
    put("until", buildJsonArray { until.forEach { add(it) } })
    started?.let { put("started", it.toEpochMilli()) }
    due?.let { put("due", it.toEpochMilli()) }
    put("overWhen", buildJsonArray { overWhen.forEach { add(it) } })
}

fun decodeTimers(text: String?): List<CookTimer> = runCatching {
    Json.parseToJsonElement(text!!).jsonArray.map { it.jsonObject }.map { saved ->
        saved.toTimer().copy(id = saved["id"]?.jsonPrimitive?.content.orEmpty(), theirs = saved["theirs"]?.jsonPrimitive?.content == "true")
    }
}.getOrDefault(emptyList())

/** Throws if anything is missing. */
internal fun JsonObject.toTimer(): CookTimer {
    fun text(name: String) = getValue(name).jsonPrimitive.content
    fun texts(name: String) = getValue(name).jsonArray.map { it.jsonPrimitive.content }
    fun moment(name: String) = this[name]?.let { Instant.ofEpochMilli(it.jsonPrimitive.long) }
    return CookTimer(
        text("meal"), text("mealName"), texts("from"), text("title"), text("detail"), moment("ends")!!, texts("overWhen"),
        moment("due"), if ("to" in this) texts("to") else emptyList(), moment("started"),
        if ("until" in this) texts("until") else emptyList(),
    )
}
