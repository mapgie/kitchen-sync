package com.mapgie.kitchensync.data.model

/** What a cooking method uses. Decides which rules and limits the plan applies to it. */
enum class MethodKind { NONE, OVEN, GRILL, HOB, MICROWAVE, OTHER }

/** When hands-on prep happens: all finished before cooking starts, or fitted in alongside it. */
enum class PrepWhen { BEFORE, ALONGSIDE }

/** Where the chart shows waiting and resting. */
enum class RestIn { OVEN, OWN }

/** What [SpecialStep.at] is counted from. For [TIMES] it is how many times to repeat, evenly spaced. */
enum class SpecialFrom { START, END, HALF, TIMES }

/** [wait] means hands are free, such as taking meat out of the fridge. Waiting is always timed. */
data class PrepStep(val what: String, val minutes: Double = 0.0, val wait: Boolean = false)

data class AltTemp(val temp: Double, val minutes: Double)

/**
 * One stage of cooking. [minutes] is per 100g when [per100] is set.
 *
 * [temp] is free text because a grill takes "medium" where an oven takes "180".
 * [also] holds other oven temperatures the food is known to work at.
 */
data class CookStep(
    val method: String,
    val minutes: Double,
    val label: String = "",
    val temp: String = "",
    val per100: Boolean = false,
    val stay: Boolean = false,
    val note: String = "",
    val also: List<AltTemp> = emptyList(),
) {
    val ovenTemp: Double get() = temp.toDoubleOrNull() ?: 0.0
}

/**
 * Something to do while the food cooks, such as turning it.
 *
 * [step] is the place in [Food.cook] of the step it belongs to and is timed within. Without one, [at]
 * is counted from the start or end of all the cooking, or spread over the longest step.
 */
data class SpecialStep(val text: String, val at: Int = 0, val from: SpecialFrom = SpecialFrom.END, val step: Int? = null)

/** [minutes] is waiting time, such as a rest. Zero means a quick job, such as covering with foil. */
data class FinishStep(val what: String, val minutes: Double = 0.0)

data class Food(
    val id: String,
    val name: String,
    val category: String = "",
    val tags: List<String> = emptyList(),
    /** Usual weight in grams. */
    val weight: Double? = null,
    val prep: List<PrepStep> = emptyList(),
    val cook: List<CookStep> = emptyList(),
    val special: List<SpecialStep> = emptyList(),
    val finish: List<FinishStep> = emptyList(),
    /** How many minutes the finished food can wait before serving. */
    val hold: Int = 10,
    /** One pack lasts this many meals... */
    val lasts: Double? = null,
    /** ...for this many people. */
    val feeds: Double? = null,
    /** Id of the food whose oven tray this one goes on. */
    val sharesWith: String = "",
    val notes: String = "",
    /** Where the times came from: "pack", "mine" or "guess". */
    val basis: String = "pack",
    val favourite: Boolean = false,
) {
    /** Keeps the cooking steps [keep] picks by place. Instructions follow their step, or belong to none if it has gone. */
    fun withCookSteps(keep: (Int) -> Boolean): Food {
        val kept = cook.indices.filter(keep)
        return copy(
            cook = kept.map(cook::get),
            special = special.map { s -> s.copy(step = s.step?.let(kept::indexOf)?.takeIf { it >= 0 }) },
        )
    }
}

data class MealItem(
    val food: String,
    val weight: Double? = null,
    val prep: PrepWhen? = null,
    /** 1-based oven number, or null to let the plan choose. */
    val oven: Int? = null,
)

data class Meal(
    val id: String,
    val name: String,
    /** ISO date, or blank for none. */
    val date: String = "",
    /** 24 hour "HH:MM". */
    val serve: String = "16:00",
    val prep: PrepWhen = PrepWhen.BEFORE,
    val restIn: RestIn? = null,
    val people: Int? = null,
    val days: Int = 1,
    val items: List<MealItem> = emptyList(),
    val ticks: Map<String, Boolean> = emptyMap(),
    /** Jobs nobody is going to do. They keep their place, and nothing else moves. */
    val skips: Map<String, Boolean> = emptyMap(),
    /** Job key to the minute of the day it happened: the time entered, or the planned one when it was just ticked. */
    val log: Map<String, Int> = emptyMap(),
    /** Job key to the oven, counting from 0, it was done in. The plan keeps that food there. */
    val ovens: Map<String, Int> = emptyMap(),
    /** How many more meals the leftovers made. No longer asked or shown, but kept with the meals that have it. */
    val extra: Int = 0,
    val favourite: Boolean = false,
    /** Ids of [MealTag]s. One that isn't in the settings is kept, in case it only hasn't arrived yet. */
    val tags: List<String> = emptyList(),
) {
    /** The same plan with nothing done yet, for cooking it from the beginning. */
    fun uncooked() = copy(ticks = emptyMap(), skips = emptyMap(), log = emptyMap(), ovens = emptyMap(), extra = 0)

    fun isDone(key: String) = ticks[key] == true
    /** A tick wins, in case one phone skips a step as the other does it. */
    fun isSkipped(key: String) = skips[key] == true && !isDone(key)
}

data class Category(
    val id: String,
    val name: String,
    /** Raw meat or fish, so it is prepped last. */
    val raw: Boolean = false,
    val course: String = "",
    val colour: String = "",
    /** A [CategoryIcon.id], or blank to go by the name. Kept as saved, in case a newer version added it. */
    val icon: String = "",
)

data class CookMethod(val id: String, val name: String, val kind: MethodKind = MethodKind.OTHER)

data class NamedItem(val id: String, val name: String, val wait: Boolean = false)

data class Oven(val name: String, val trays: Int = 2)

data class Kitchen(
    val ovens: List<Oven> = listOf(Oven("Oven")),
    val rings: Int = 4,
    /** Index of the oven the grill is inside, or null when it is separate. */
    val grillInOven: Int? = null,
    /** Minutes for slicing and plating. */
    val plate: Int = 5,
    /** Minutes to preheat an oven. */
    val preheat: Int = 20,
    val fan: Boolean = true,
    /** How many people the household usually cooks for. */
    val people: Int? = null,
    val restIn: RestIn = RestIn.OVEN,
)

data class PlannerSettings(
    val categories: List<Category> = emptyList(),
    val methods: List<CookMethod> = emptyList(),
    val preps: List<NamedItem> = emptyList(),
    val finishes: List<NamedItem> = emptyList(),
    val tagGroups: List<NamedItem> = emptyList(),
    /** Tag to the id of the tag group it is sorted into. */
    val tagIn: Map<String, String> = emptyMap(),
    /** For whole meals. [tagGroups] and [tagIn] are for foods. */
    val mealTags: List<MealTagGroup> = emptyList(),
    val kitchen: Kitchen = Kitchen(),
)

/** Everything a household shares. */
data class PlannerData(
    val settings: PlannerSettings,
    val foods: List<Food>,
    val meals: List<Meal>,
)
