package com.mapgie.kitchensync.ui.planner

import com.mapgie.kitchensync.data.model.Meal
import com.mapgie.kitchensync.data.model.MealLabel
import com.mapgie.kitchensync.data.model.PlannerData

/**
 * A search of meals. Every word in [query] has to be somewhere in a meal: in its name, in a food it has, or in a tag.
 * A word can also be the start of its mealtime, if this phone shows those ([mealtimes]).
 */
class MealSearch(query: String, private val mealtimes: Boolean) {
    val words = query.lowercase().split(' ').filter { it.isNotEmpty() }

    fun finds(meal: Meal, data: PlannerData): Boolean {
        val texts = (listOf(meal.name) + foodNames(meal, data) + mealTagNames(meal, data.settings)).map { it.lowercase() }
        val mealtime = if (mealtimes) MealLabel.of(meal)?.title?.lowercase().orEmpty() else ""
        return words.all { word -> texts.any { word in it } || mealtime.startsWith(word) }
    }

    fun isIn(text: String): Boolean = foundIn(text).isNotEmpty()

    /** Where the words are in [text]. */
    fun foundIn(text: String): List<IntRange> =
        words.flatMap { word -> Regex(Regex.escape(word), RegexOption.IGNORE_CASE).findAll(text).map { it.range } }

    /** [names] with the ones searched for first, so that they aren't among those a card has no room for. */
    fun foundFirst(names: List<String>): List<String> = names.sortedByDescending(::isIn)
}

fun foodNames(meal: Meal, data: PlannerData): List<String> =
    meal.items.mapNotNull { item -> data.foods.find { it.id == item.food }?.name }

/** What a search of [data] looks through, as a hint of what to type. */
fun searchHint(data: PlannerData, mealtimes: Boolean): String {
    val kinds = listOfNotNull("Name", "food", "tag".takeIf { data.settings.mealTags.any { it.tags.isNotEmpty() } }, "mealtime".takeIf { mealtimes })
    return kinds.dropLast(1).joinToString(", ") + " or " + kinds.last()
}
