package com.mapgie.kitchensync.engine

import com.mapgie.kitchensync.data.model.CookStep
import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.min

/** Foods in one oven that want different temperatures, so someone has to choose what it's set to. */
data class SharedOven(
    /** For [com.mapgie.kitchensync.data.model.Meal.ovenTemps]. */
    val key: String,
    /** As it goes in a sentence, such as "oven 1". */
    val oven: String,
    /** As they go at the start of one. */
    val foods: List<String>,
    /** The temperature each food would like, hottest first. The hottest is the one suggested. */
    val options: List<SharedTemp>,
    /** The one the plan is using. */
    val using: SharedTemp,
    /** Someone has chosen it. Until then the plan goes by the hottest. */
    val confirmed: Boolean,
    /** The oven has been heated or has food in it, so it's too late to choose. */
    val started: Boolean,
)

/** [temp] is as the foods have it. [text] is what to set the oven to, such as "200°C fan". */
data class SharedTemp(
    val temp: Double,
    val text: String,
    /** Foods that are meant to cook at this temperature. */
    val suits: List<String>,
    /** What it does to each of the others, in words. */
    val changes: List<String>,
)

/** The key a choice is saved under. It goes by the foods, so a different mix of them is asked about again. */
internal fun ovenKey(foods: List<String>) = foods.sorted().joinToString("|")

/** How a food's time was worked out for the temperature its oven is at. */
internal enum class Fit {
    /** It's the food's own temperature. */
    OWN,
    /** The food has a time saved for this temperature too. */
    SAVED,
    ESTIMATE,
    /** Hotter than it should be, but it must cook through, so it isn't given less time. */
    KEPT,
    /** Too different to estimate. */
    FAR,
}

internal class OvenTime(val minutes: Int, val fit: Fit)

/** How long [step] takes in an oven at [temp]. A [careful] food never gets less time on an estimate. */
internal fun ovenTime(step: CookStep, weight: Double, temp: Double, careful: Boolean): OvenTime {
    val own = step.ovenTemp
    val usual = stageMinutes(step, weight)
    return when {
        temp == own -> OvenTime(usual, Fit.OWN)
        step.also.any { it.temp == temp } -> OvenTime(stageMinutes(step, weight, temp), Fit.SAVED)
        abs(temp - own) > MOST_DEGREES || min(temp, own) <= COOKED_AT -> OvenTime(usual, Fit.FAR)
        careful && temp > own -> OvenTime(usual, Fit.KEPT)
        else -> {
            val minutes = if (step.per100) step.minutes * weight / 100 else step.minutes
            OvenTime(wholeMinutes(minutes * heating(temp) / heating(own)), Fit.ESTIMATE)
        }
    }
}

/**
 * In proportion to how long food takes to get from the fridge to cooked in an oven at [temp], if it warms faster
 * the bigger the difference between them. Only the ratio of two of these means anything, and only roughly.
 */
private fun heating(temp: Double) = ln((temp - FRIDGE) / (temp - COOKED_AT))

/** The furthest an oven can be from a food's own temperature before an estimate isn't worth giving. */
private const val MOST_DEGREES = 20.0
private const val FRIDGE = 5.0
private const val COOKED_AT = 85.0
