package com.mapgie.kitchensync.data.model

/** What swiping a card sideways does. Chosen for each list and direction in Settings > Swipe actions, as in choreDash. */
enum class SwipeAction(val title: String) {
    NONE("Nothing"),
    FAVOURITE("Favourite"),
    EDIT("Edit"),
    MAKE_AGAIN("Make again"),

    /** Uncovers a button for each, where the others act as soon as the card is let go. */
    EDIT_AND_MAKE_AGAIN("Edit and make again"),
}

enum class SwipeDirection(val title: String) { LEFT("Swipe left"), RIGHT("Swipe right") }

/** What each swipe does on one list's cards. */
data class SwipePair(val left: SwipeAction, val right: SwipeAction) {
    operator fun get(direction: SwipeDirection) = if (direction == SwipeDirection.LEFT) left else right

    /** What to say where a list of favourites is empty. [what] is what the list holds, such as "a meal". */
    fun noFavourites(what: String): String = "No favourites yet. " + when (SwipeAction.FAVOURITE) {
        right -> "Swipe $what to the right to add it."
        left -> "Swipe $what to the left to add it."
        else -> "Open $what and tap its heart to add it."
    }
}

/** A list with cards that can be swiped, what its swipes can do, and what they do until someone chooses. */
enum class SwipeList(val title: String, val choices: List<SwipeAction>, val usual: SwipePair) {
    MEALS("Meals", SwipeAction.entries, SwipePair(left = SwipeAction.EDIT_AND_MAKE_AGAIN, right = SwipeAction.FAVOURITE)),
    FOODS("Foods", listOf(SwipeAction.NONE, SwipeAction.FAVOURITE, SwipeAction.EDIT), SwipePair(left = SwipeAction.EDIT, right = SwipeAction.FAVOURITE));

    /** What was saved, by name. Anything missing, or that this list can't do, goes back to the usual. */
    fun saved(left: String?, right: String?): SwipePair {
        fun choice(name: String?) = choices.find { it.name == name }
        return SwipePair(choice(left) ?: usual.left, choice(right) ?: usual.right)
    }
}
