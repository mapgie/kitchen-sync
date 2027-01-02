package com.mapgie.kitchensync.engine

import com.mapgie.kitchensync.data.model.Meal
import com.mapgie.kitchensync.data.model.PrepStep

/** One bowl to fill for a meal. Filling it is a prep job, ticked by [key]. */
data class PlannedBowl(
    /** Counted over the whole meal, in the order to fill them. */
    val number: Int,
    val key: String,
    val food: String,
    val name: String,
    val contents: List<String>,
    /** The job that uses it, or null when nobody has said. */
    val usedKey: String?,
    /** Whether that's on the hob. */
    val intoPan: Boolean,
    /** Filled just before it's used, and not with the others. */
    val later: Boolean,
    /** Raw meat or fish. */
    val raw: Boolean = false,
    /** Filled on the day this meal was postponed from, so there's only using it left. */
    val waiting: Boolean = false,
) {
    /** What ticks one of [contents]. */
    fun itemKey(index: Int) = "$key$ITEM$index"
    val itemKeys get() = contents.indices.map(::itemKey)
}

private const val ITEM = "-i"

/** The ticks for what's in a bowl, for the prep [keys] that fill one. */
fun Meal.bowlTicks(keys: List<String>): List<String> = ticks.keys.filter { tick -> keys.any { tick.startsWith(it + ITEM) } }

/** Whether something is in its bowl. Ticking the whole bowl puts everything in. */
fun Meal.isIn(bowl: PlannedBowl, index: Int) = isDone(bowl.key) || isDone(bowl.itemKey(index))

fun Meal.isFilled(bowl: PlannedBowl) = bowl.contents.indices.all { isIn(bowl, it) }

/** A change to some ticks. */
data class TickChange(val keys: List<String>, val done: Boolean)

/** What to change, in order, when one thing goes in a bowl or comes out. The last one in ticks the whole bowl. */
fun Meal.fill(bowl: PlannedBowl, index: Int, done: Boolean): List<TickChange> {
    val others = bowl.contents.indices - index
    return when {
        done && others.all { isIn(bowl, it) } -> listOf(TickChange(bowl.itemKeys + bowl.key, true))
        done -> listOf(TickChange(listOf(bowl.itemKey(index)), true))
        // Unticking the bowl empties it, so what's still in goes back afterwards
        isDone(bowl.key) -> listOf(TickChange(listOf(bowl.key, bowl.itemKey(index)), false), TickChange(others.map(bowl::itemKey), true)).filter { it.keys.isNotEmpty() }
        else -> listOf(TickChange(listOf(bowl.itemKey(index)), false))
    }
}

/** When the bowl is emptied, in minutes before serving. */
fun MealPlan.usedAt(bowl: PlannedBowl): Int? = jobs.find { bowl.usedKey in it.keys }?.before

/** When to fill the bowl. Null for one to fill before cooking starts, which has no time. */
fun MealPlan.filledAt(bowl: PlannedBowl): Int? = jobs.find { bowl.key in it.keys }?.before

/** An earlier bowl that's empty by the time a later one is filled, so it can be washed and used again. */
fun MealPlan.freeFor(bowl: PlannedBowl): PlannedBowl? {
    val taken = mutableSetOf<Int>()
    bowls.filter { it.later }.forEach { late ->
        val at = filledAt(late) ?: return@forEach
        // Never one that raw meat or fish has been in
        val free = bowls.lastOrNull { other -> !other.later && !other.raw && other.number !in taken && usedAt(other)?.let { it > at } == true }
        if (late == bowl) return free
        free?.let { taken += it.number }
    }
    return null
}

/** What's in a bowl, on one line. */
val PlannedBowl.contentsText get() = contentsText(contents)

internal fun contentsText(contents: List<String>) = contents.mapIndexed { i, item -> if (i == 0) item else item.lowerFirst() }.joinToString(", ")

/** The prep job's words for a bowl, for the list of steps and for versions of the app from before bowls. */
fun PrepStep.withBowlName(): PrepStep {
    val items = bowl?.map { it.trim() }?.filter { it.isNotEmpty() } ?: return this
    return copy(bowl = items, what = if (items.isEmpty()) "" else "Put ${listText(items.map { it.lowerFirst() })} in a bowl")
}
