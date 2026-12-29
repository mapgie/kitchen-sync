package com.mapgie.kitchensync.data.model

/** A label for whole meals, such as "Italian". Separate from the tags on foods. [colour] is a name in PlannerColors.categories. */
data class MealTag(val id: String, val name: String, val colour: String = "")

/** A way of sorting meals that someone made up, such as "Cuisine". A meal with several of its [tags] is coloured by the first in the list. */
data class MealTagGroup(val id: String, val name: String, val tags: List<MealTag> = emptyList())

/** How a phone shows its meal cards. Kept on the phone, so two people can sort the same meals differently. */
data class MealLook(
    /** A dot beside each meal's length, from green for quick to red for long. */
    val timeDots: Boolean = false,
    /** The date takes the colour of the meal's tag in [group]. */
    val colourByTag: Boolean = false,
    /** A [MealTagGroup.id], or blank for the first there is. */
    val group: String = "",
    /** The tag that gives the colour is named on the card too. */
    val badges: Boolean = false,
)
