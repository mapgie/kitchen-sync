package com.mapgie.kitchensync.ui.planner

import com.mapgie.kitchensync.data.model.Meal
import com.mapgie.kitchensync.data.model.MealLook
import com.mapgie.kitchensync.data.model.MealTag
import com.mapgie.kitchensync.data.model.MealTagGroup
import com.mapgie.kitchensync.data.model.PlannerSettings
import com.mapgie.kitchensync.data.planner.PlannerRepository.Companion.newId
import com.mapgie.kitchensync.ui.theme.PlannerColors

/** How long a meal takes, from its first step to serving, in steps few enough to tell apart as dots. */
enum class CookingTime(val title: String, private val under: Int) {
    UNDER_15("Under 15 minutes", 15),
    UNDER_30("Under 30 minutes", 30),
    UNDER_HOUR("Under an hour", 60),
    UNDER_2_HOURS("Under 2 hours", 120),
    LONGER("2 hours or more", Int.MAX_VALUE);

    companion object {
        /** Null for a meal with nothing to time. */
        fun of(minutes: Int?): CookingTime? = minutes?.takeIf { it > 0 }?.let { m -> entries.first { m < it.under } }
    }
}

/** The order colours are given out in. Those whose patterns look most alike come last: zigzags beside waves, and bricks beside squares. */
private val GIVEN_OUT = listOf("rose", "amber", "blue", "green", "violet", "pink", "teal", "sand", "lime", "copper")

/** The tag categories to colour by, or null when that's off or there are none. */
fun MealLook.groupIn(settings: PlannerSettings): MealTagGroup? =
    if (colourByTag) chosenGroup(settings) else null

/** The one that was picked, or the first if it has been deleted or none was. */
fun MealLook.chosenGroup(settings: PlannerSettings): MealTagGroup? =
    settings.mealTags.find { it.id == group } ?: settings.mealTags.firstOrNull()

/** The tag that gives [meal] its colour: the highest in the list, if it has several. */
fun MealTagGroup.tagOf(meal: Meal): MealTag? = tags.find { it.id in meal.tags }

/** The name of [tag]'s colour. One without a colour of its own, or with one this version doesn't know, goes by its place in the list. */
fun MealTagGroup.colourOf(tag: MealTag): String =
    tag.colour.takeIf { it in PlannerColors.categories } ?: GIVEN_OUT[tags.indexOfFirst { it.id == tag.id }.coerceAtLeast(0) % GIVEN_OUT.size]

/** The colour the fewest tags here have, so no two are the same until they've run out. */
fun MealTagGroup.nextColour(): String {
    val used = tags.groupingBy { colourOf(it) }.eachCount()
    return GIVEN_OUT.minBy { used[it] ?: 0 }
}

/** The names of all [meal]'s tags, in the order of the lists. */
fun mealTagNames(meal: Meal, settings: PlannerSettings): List<String> =
    settings.mealTags.flatMap { it.tags }.filter { it.id in meal.tags }.map { it.name }

fun List<MealTagGroup>.changeGroup(id: String, how: (MealTagGroup) -> MealTagGroup) = map { if (it.id == id) how(it) else it }

fun MealTagGroup.changeTag(id: String, how: (MealTag) -> MealTag) = withTags { all -> all.map { if (it.id == id) how(it) else it } }

/** These tags changed. Colours are saved first, because one that comes from its place in the list would change when that place does. */
fun MealTagGroup.withTags(how: (List<MealTag>) -> List<MealTag>) = copy(tags = how(tags.map { it.copy(colour = colourOf(it)) }))

/** A new tag for this category, or the one already called that. */
fun MealTagGroup.tagNamed(name: String): MealTag =
    tags.find { it.name.equals(name, ignoreCase = true) } ?: MealTag(newId(name), name, nextColour())

/** Adds [tag] unless it's here already. */
fun MealTagGroup.plus(tag: MealTag) = if (tags.any { it.id == tag.id }) this else withTags { it + tag }
