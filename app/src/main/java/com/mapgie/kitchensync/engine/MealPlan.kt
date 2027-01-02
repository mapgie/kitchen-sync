package com.mapgie.kitchensync.engine

/** The key the Cook screen ticks for "Serve up". */
const val SERVE_KEY = "serve"

/**
 * The timed plan for a meal. Every time in it is in minutes before serving, so
 * 0 is serving and 30 is half an hour before.
 */
data class MealPlan(
    val jobs: List<PlanJob>,
    val bars: List<PlanBar>,
    val ovens: List<PlannedOven>,
    /** Prep to finish before cooking starts. */
    val before: List<PrepJob>,
    val beforeTotal: Int,
    val portions: List<FoodPortion>,
    val start: Int,
    /** When the food is really ready. Negative when logged times have made the meal late. */
    val end: Int,
    val late: Int,
    val warnings: List<String>,
    /** Serving time as a minute of the day. */
    val serve: Int,
    /** The long waits between steps, which someone may want a timer for. */
    val countdowns: List<Countdown> = emptyList(),
    /** When each food is cooked, by its id, or by [oneOffFood] for a one-off step. */
    val times: Map<String, FoodTime> = emptyMap(),
    /** Every bowl to fill, in order, with any for later at the end. */
    val bowls: List<PlannedBowl> = emptyList(),
)

/** A long wait from one step to the next thing to do with that food, such as from putting it in to taking it out. */
data class Countdown(
    /** The job that starts it. */
    val from: String,
    /** The jobs it's waiting for. Empty when there's nothing left to do but serve. */
    val to: List<String>,
    val starts: Int,
    val ends: Int,
    val food: String,
    /** Jobs that show the wait is over once any is ticked: the ones it's for, and whatever follows them. */
    val overWhen: List<String>,
    /** What has happened when it ends, if that isn't simply the next job. */
    val title: String? = null,
    val detail: String = "",
)

enum class JobKind { WAIT, IN, OUT, TURN, DO, HEAT, PREP, SERVE }

/** One line of "what to do when". Jobs done in one trip to the oven are joined, so [keys] can hold several. */
data class PlanJob(
    val keys: List<String>,
    val before: Int,
    val title: String,
    val detail: String,
    val kind: JobKind,
    /** Oven index, or null when no oven is involved. */
    val oven: Int?,
    /** It has happened, so its time is fixed. */
    val logged: Boolean,
    /** For grilling or microwaving when there's more than one appliance for it: the one used, by its place in the kitchen. */
    val inside: Int? = null,
    /** The foods it's for, as in [MealPlan.times]. Empty for heating an oven. */
    val foods: List<String> = emptyList(),
) {
    /** Food can do without these. Putting it in to cook, taking it out and heating the oven can't be left out. */
    val canSkip get() = kind in SKIPPABLE && keys.none(COOKS::containsMatchIn)

    private companion object {
        val SKIPPABLE = setOf(JobKind.WAIT, JobKind.TURN, JobKind.DO, JobKind.PREP)

        /** Food with nothing to do but serve it is a [JobKind.DO]. */
        val COOKS = Regex("-c\\d+$")
    }
}

enum class BarGroup { PREP, SIDE, OVEN, TOP }

enum class BarKind { HEAT, PREP, WAIT, REST, OVEN, HOB, GRILL, MICROWAVE, OTHER }

data class BarMark(val before: Int, val text: String)

/** One coloured section of the chart. */
data class PlanBar(
    val group: BarGroup,
    /** Oven index when [group] is [BarGroup.OVEN]. */
    val oven: Int?,
    val row: String,
    val from: Int,
    val to: Int,
    val kind: BarKind,
    val what: String,
    val marks: List<BarMark> = emptyList(),
    /** The food it belongs to, or null for preheating. */
    val food: String? = null,
)

/** [temp] is what to set this oven to, which isn't the food's own temperature when only one of them is for a fan oven. */
data class PlannedOven(
    val name: String, val trays: Int, val temp: Double?, val fan: Boolean = true,
    /** Ids of the foods that bake in it. */
    val foods: List<String> = emptyList(),
    /** [temp] as the foods have it. */
    val foodTemp: Double? = null,
    /** Set when the foods in it want different temperatures. */
    val shared: SharedOven? = null,
)

data class PrepJob(val key: String, val name: String, val what: String, val minutes: Int, val raw: Boolean, val food: String)

/** How much of a pack a meal needs. [share] is 1 for a whole pack. */
data class Portion(val share: Double, val text: String)

data class FoodPortion(val food: String, val name: String, val portion: Portion)
