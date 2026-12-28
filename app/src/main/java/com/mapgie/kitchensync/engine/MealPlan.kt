package com.mapgie.kitchensync.engine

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
    /** The time comes from the log rather than the plan. */
    val logged: Boolean,
)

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

data class PlannedOven(val name: String, val trays: Int, val temp: Double?)

data class PrepJob(val key: String, val name: String, val what: String, val minutes: Int, val raw: Boolean, val food: String)

/** How much of a pack a meal needs. [share] is 1 for a whole pack. */
data class Portion(val share: Double, val text: String)

data class FoodPortion(val food: String, val name: String, val portion: Portion)
