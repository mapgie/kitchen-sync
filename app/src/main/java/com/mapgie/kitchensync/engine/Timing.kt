package com.mapgie.kitchensync.engine

import com.mapgie.kitchensync.data.model.CookStep
import com.mapgie.kitchensync.data.model.Food
import com.mapgie.kitchensync.data.model.Kitchen
import com.mapgie.kitchensync.data.model.Meal
import com.mapgie.kitchensync.data.model.People
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max

internal const val DAY = 1440

/** Rounds up to whole minutes, forgiving tiny floating point overshoot. */
internal fun wholeMinutes(n: Double): Int = ceil(n - 1e-9).toInt()

/** Halves round up, unlike [kotlin.math.round], which sends them to the even number. */
internal fun roundHalfUp(n: Double): Int = floor(n + 0.5).toInt()

internal fun Double.tidy(): String = if (this == floor(this)) toLong().toString() else toString()

/** "HH:MM" as a minute of the day. */
fun minuteOfDay(time: String): Int {
    val parts = time.ifEmpty { "16:00" }.split(":")
    return (parts[0].toIntOrNull() ?: 0) * 60 + (parts.getOrNull(1)?.toIntOrNull() ?: 0)
}

/** Shortest way round the clock, so 23:50 to 00:10 is 20 minutes and not nearly a day. */
fun nearest(minutes: Int): Int = (minutes % DAY + DAY + DAY / 2) % DAY - DAY / 2

/** The clock time [before] minutes ahead of [serve]. */
fun clockTime(serve: Int, before: Int): String {
    val t = (serve - before).mod(DAY)
    return "%02d:%02d".format(java.util.Locale.ROOT, t / 60, t % 60)
}

/** How long a stage takes for this [weight], in an oven at [temp] if it's known to work there. */
fun stageMinutes(step: CookStep, weight: Double, temp: Double? = null): Int {
    val other = temp?.takeIf { it != step.ovenTemp }?.let { t -> step.also.find { it.temp == t } }
    val base = other?.minutes ?: step.minutes
    return wholeMinutes(if (step.per100) base * weight / 100 else base)
}

private val PACK_FRACTIONS = listOf(
    1.0 to "all of the pack",
    3.0 / 4 to "three quarters of the pack",
    2.0 / 3 to "two thirds of the pack",
    1.0 / 2 to "half the pack",
    1.0 / 3 to "a third of the pack",
    1.0 / 4 to "a quarter of the pack",
    1.0 / 5 to "a fifth of the pack",
    1.0 / 6 to "a sixth of the pack",
)

/** Who [meal] is for: its own number of people, or else the household. Null when neither is set. */
fun peopleFor(meal: Meal, kitchen: Kitchen): People? =
    meal.people?.takeIf { it.total > 0 } ?: kitchen.people?.takeIf { it.total > 0 }

/**
 * How much of a pack [meal] needs, or null when the food doesn't say how far a pack goes.
 * With no number of people on the meal, it uses the usual number for the kitchen, then the pack's own.
 */
fun portion(food: Food, meal: Meal, kitchen: Kitchen): Portion? {
    val lasts = food.lasts ?: 0.0
    val given = food.feeds ?: 0.0
    if (lasts == 0.0 && given == 0.0) return null
    val eating = peopleFor(meal, kitchen)?.total?.toDouble()
    val household = kitchen.people?.total?.takeIf { it > 0 }?.toDouble()
    val feeds = food.feeds ?: household ?: eating ?: 1.0
    val people = eating ?: feeds
    val share = people * meal.days / ((food.lasts ?: 1.0) * feeds)
    val named = PACK_FRACTIONS.find { abs(it.first - share) < .02 }
    val text = when {
        named != null -> named.second
        share <= 1 -> "about ${max(1, roundHalfUp(share * 100))}% of the pack"
        abs(share - roundHalfUp(share)) < .02 -> "${roundHalfUp(share)} packs"
        else -> "about ${(roundHalfUp(share * 10) / 10.0).tidy()} packs"
    }
    return Portion(share, text)
}

/** "5 min", or "1 hr 20 min". */
internal fun wait(minutes: Int): String = when {
    minutes < 60 -> "$minutes min"
    minutes % 60 == 0 -> "${minutes / 60} hr"
    else -> "${minutes / 60} hr ${minutes % 60} min"
}
