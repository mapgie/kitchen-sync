package com.mapgie.kitchensync.data.model

import kotlinx.serialization.json.JsonObject

/** What a cooking method uses. Decides which rules and limits the plan applies to it. */
enum class MethodKind { NONE, OVEN, GRILL, HOB, MICROWAVE, OTHER }

/** When hands-on prep happens: all finished before cooking starts, or fitted in alongside it. */
enum class PrepWhen { BEFORE, ALONGSIDE }

/** Where the chart shows waiting and resting. */
enum class RestIn { OVEN, OWN }

/** What [SpecialStep.at] is counted from. For [TIMES] it is how many times to repeat, evenly spaced. */
enum class SpecialFrom { START, END, HALF, TIMES }

/** [wait] means hands are free, such as taking meat out of the fridge. Waiting is always timed. */
data class PrepStep(
    val what: String,
    val minutes: Double = 0.0,
    val wait: Boolean = false,
    /** What goes in, when this is filling a bowl. [what] then says the same in words. */
    val bowl: List<String>? = null,
    /** The place in [Food.cook] of the step that uses the bowl. */
    val usedIn: Int? = null,
    /** Fill it just before that step, and not with the rest of the prep. */
    val later: Boolean = false,
)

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
    /** Keeps the cooking steps [keep] picks by place. Instructions and bowls follow their step, or belong to none if it has gone. */
    fun withCookSteps(keep: (Int) -> Boolean): Food {
        val kept = cook.indices.filter(keep)
        fun moved(step: Int?) = step?.let(kept::indexOf)?.takeIf { it >= 0 }
        return copy(
            cook = kept.map(cook::get),
            special = special.map { it.copy(step = moved(it.step)) },
            prep = prep.map { it.copy(usedIn = moved(it.usedIn)) },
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

/**
 * A step added to one meal only, such as reheating leftovers. The plan is laid out without it, so it never moves anything.
 * Without a [start] or a [ready], both minutes of the day, it's ready to serve with the rest.
 */
data class OneOff(
    val id: String,
    val name: String,
    val minutes: Int,
    /** What it's done with, or null when it needs no appliance. */
    val job: ApplianceJob? = null,
    /** Which one, counting from 0. */
    val appliance: Int? = null,
    /** What its oven was going to be at when it was added. Adding it never changes that. */
    val temp: Double? = null,
    val start: Int? = null,
    val ready: Int? = null,
)

/** The other half of a meal cooked over two days: its id, its ISO [day] when they were split, and the keys of [steps] that are only there. */
data class OtherPart(val meal: String, val day: String, val steps: Set<String>)

/** Who a meal is for. Children eat as much as anyone when working out how much to make. */
data class People(val adults: Int = 0, val children: Int = 0) {
    val total get() = adults + children
}

data class Meal(
    val id: String,
    val name: String,
    /** ISO date, or blank for none. */
    val date: String = "",
    /** 24 hour "HH:MM". */
    val serve: String = "16:00",
    /** A [MealLabel.id], or blank for none. Kept as saved, in case a newer version added it. */
    val label: String = "",
    val prep: PrepWhen = PrepWhen.BEFORE,
    val restIn: RestIn? = null,
    /** Null to use the household size. */
    val people: People? = null,
    val days: Int = 1,
    val items: List<MealItem> = emptyList(),
    val ticks: Map<String, Boolean> = emptyMap(),
    /** Jobs nobody is going to do. They keep their place, and nothing else moves. */
    val skips: Map<String, Boolean> = emptyMap(),
    /** Job key to the minute of the day it happened: the time entered, or the planned one when it was just ticked. */
    val log: Map<String, Int> = emptyMap(),
    /** Job key to the appliance, counting from 0, it was done in. The plan keeps that food there. */
    val ovens: Map<String, Int> = emptyMap(),
    /** Appliances, counting from 0, that this meal does without. */
    val leaveOut: Set<Int> = emptySet(),
    /**
     * What to set an oven to when its foods want different temperatures, as the foods have it. The key is their ids,
     * sorted and joined with "|". An oven that has been heated or filled is here too, so that it stays as it was.
     */
    val ovenTemps: Map<String, Double> = emptyMap(),
    /** How many more meals the leftovers made. No longer asked or shown, but kept with the meals that have it. */
    val extra: Int = 0,
    val favourite: Boolean = false,
    /** Timers for this meal ring on every phone that shares it, not only the one that set them. */
    val ringBoth: Boolean = false,
    /** Those timers by id, as saved. alarm/SharedTimers.kt reads them. */
    val timers: Map<String, JsonObject> = emptyMap(),
    /** Ids of [MealTag]s. One that isn't in the settings is kept, in case it only hasn't arrived yet. */
    val tags: List<String> = emptyList(),
    /** Steps added for this one cook of it. */
    val oneOffs: List<OneOff> = emptyList(),
    /**
     * Foods someone chose a time for, by id, to the minute of the day each goes in. The rest of its steps go with it and
     * no other food moves. Kept once it has gone in, or the others would be planned around it after all.
     */
    val moves: Map<String, Int> = emptyMap(),
    /** Cook offers to move what isn't done to another day. */
    val postpone: Boolean = false,
    /** The meal this has the rest of, and every step that was done by then. The plan is for what's left. */
    val startedIn: OtherPart? = null,
    /** The meal that has the rest of this one. Its steps aren't in this plan any more. */
    val finishedIn: OtherPart? = null,
) {
    /** The same plan with nothing done yet, for cooking it another day. One-off steps were only for that day. */
    fun uncooked() = copy(ticks = emptyMap(), skips = emptyMap(), log = emptyMap(), ovens = emptyMap(), ovenTemps = emptyMap(), extra = 0, oneOffs = emptyList(), moves = emptyMap(), timers = emptyMap(), startedIn = null, finishedIn = null)

    /** The same meal when the kitchen's list changes. [now] gives an appliance's new place, or null when it has gone. */
    fun withAppliancesMoved(now: (Int) -> Int?) = copy(
        items = items.map { item -> item.copy(oven = item.oven?.let { now(it - 1) }?.plus(1)) },
        leaveOut = leaveOut.mapNotNull(now).toSet(),
        ovens = ovens.mapNotNull { (key, n) -> now(n)?.let { key to it } }.toMap(),
        // One whose appliance has gone still says what it needs
        oneOffs = oneOffs.map { it.copy(appliance = it.appliance?.let(now)) },
    )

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

/** What an appliance can be used for. It does one of the first three at a time, and a hob can be on during any of them. */
enum class ApplianceJob { BAKE, GRILL, MICROWAVE, HOB }

data class Appliance(
    val name: String,
    val does: Set<ApplianceJob> = setOf(ApplianceJob.BAKE),
    /** How many trays it holds when it bakes. */
    val trays: Int = 2,
    /** How many rings it has when it's a hob. */
    val rings: Int = 4,
    /** Whether it bakes with a fan. */
    val fan: Boolean = true,
    /** Only for baking when the other ovens are full or at the wrong temperature. */
    val last: Boolean = false,
    /** Broken, say. The plan does nothing with it, and the rest of this is kept for when it's back. */
    val off: Boolean = false,
) {
    val bakes get() = ApplianceJob.BAKE in does
}

/** How many degrees lower a fan oven is set to cook the same food in the same time. */
const val FAN_DIFFERENCE = 20

data class Kitchen(
    /** Meals point at these by their place in the list. Ovens come first, as each one's colour goes by its place. */
    val appliances: List<Appliance> = listOf(
        Appliance("Oven"),
        Appliance("Hob", setOf(ApplianceJob.HOB)),
        Appliance("Grill", setOf(ApplianceJob.GRILL)),
        Appliance("Microwave", setOf(ApplianceJob.MICROWAVE)),
    ),
    /** Minutes for slicing and plating. */
    val plate: Int = 5,
    /** Minutes to preheat an oven. */
    val preheat: Int = 20,
    /** Whether the temperatures saved with foods are for a fan oven. */
    val fan: Boolean = true,
    /** The household size, which meals use unless they say otherwise. Null until someone sets it. */
    val people: People? = null,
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
    /** Whether nothing at all is saved on this phone, not even settings. */
    val nothingSaved: Boolean = false,
)
