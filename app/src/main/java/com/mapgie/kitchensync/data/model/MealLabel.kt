package com.mapgie.kitchensync.data.model

/** What a meal can be labelled as. [id] is saved with the meal, so it never changes. */
enum class MealLabel(val id: String, val title: String) {
    BREAKFAST("breakfast", "Breakfast"),
    LUNCH("lunch", "Lunch"),
    DINNER("dinner", "Dinner"),
    SNACK("snack", "Snack"),
    ;

    companion object {
        /** Null for a meal without a label, or with one a newer version added. */
        fun of(meal: Meal): MealLabel? = entries.find { it.id == meal.label }

        /** The label a serving time, "HH:MM", suggests. Null at times that could be more than one of them. */
        fun suggestedFor(serve: String): MealLabel? = when (serve.substringBefore(':').toIntOrNull()) {
            in 5..10 -> BREAKFAST
            in 11..14 -> LUNCH
            in 16..21 -> DINNER
            else -> null
        }
    }
}

/**
 * This meal served at [serve]. While a new meal still has the label its time suggested, the label
 * follows the time. One that was chosen, taken off or already saved stays as it is.
 */
fun Meal.servedAt(serve: String): Meal {
    val suggested = id.isEmpty() && label.isNotEmpty() && label == MealLabel.suggestedFor(this.serve)?.id
    val next = MealLabel.suggestedFor(serve)
    return copy(serve = serve, label = if (suggested && next != null) next.id else label)
}
