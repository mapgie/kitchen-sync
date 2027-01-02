package com.mapgie.kitchensync.ui.planner

import com.mapgie.kitchensync.data.model.Meal
import com.mapgie.kitchensync.engine.partsOf
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

/**
 * When each food and each meal was last cooked, worked out from the [meals] themselves, so deleting one takes its date
 * away. Meals are matched by name, as one that's made again is a new meal. One that was postponed counts on the day it
 * was finished.
 */
class LastCooked(private val meals: List<Meal>, today: LocalDate) {
    /** Newest first. */
    private val cooked = meals.mapNotNull { meal -> meal.day()?.takeIf { meal.wasCooked && it <= today }?.let { meal to it } }.sortedByDescending { it.second }
    private val foods: Map<String, LocalDate> = buildMap {
        cooked.forEach { (meal, day) ->
            val parts = partsOf(meal)
            meal.items.filter { meal.cooked(it.food, parts) }.forEach { putIfAbsent(it.food, day) }
        }
    }

    fun food(id: String): LocalDate? = foods[id]

    /** The last time a meal with its name was cooked, which may have been this one. The other half of a postponed meal isn't another time. */
    fun meal(meal: Meal): LocalDate? {
        val halves = partsOf(meal).map { it.id } - meal.id
        return cooked.firstOrNull { (other, _) -> other.id !in halves && other.name.trim().equals(meal.name.trim(), ignoreCase = true) }?.second
    }

    private fun partsOf(meal: Meal) = if (meal.startedIn == null && meal.finishedIn == null) listOf(meal) else meals.partsOf(meal.id)
}

private val STEP = Regex("(c|p|w|s|f)\\d+(-\\d+)?|out")

/** Skipping a food's steps, and never ticking any, means it was left out. Some of a postponed meal's foods may not have been begun. */
private fun Meal.cooked(food: String, parts: List<Meal>): Boolean {
    fun of(keys: Map<String, Boolean>) = keys.any { (key, on) -> on && key.startsWith("$food-") && STEP.matches(key.removePrefix("$food-")) }
    if (finishedIn != null) return of(ticks)
    return parts.any { of(it.ticks) } || parts.none { of(it.skips) }
}

private val SAME_YEAR = DateTimeFormatter.ofPattern("EEE d MMM", Locale.UK)
private val OTHER_YEAR = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.UK)

/** "Last cooked Sun 13 Dec, 3 weeks ago". Dates more than about ten months back have their year. */
fun lastCookedText(day: LocalDate, today: LocalDate): String {
    val days = ChronoUnit.DAYS.between(day, today)
    val date = day.format(if (days < 300) SAME_YEAR else OTHER_YEAR)
    return when {
        days == 0L -> "Last cooked today"
        days == 1L -> "Last cooked yesterday"
        days < 14 -> "Last cooked $date, $days days ago"
        days < 61 -> "Last cooked $date, ${(days + 3) / 7} weeks ago"
        days < 365 -> "Last cooked $date, ${ChronoUnit.MONTHS.between(day, today).coerceAtLeast(2)} months ago"
        else -> "Last cooked $date"
    }
}
