package com.mapgie.kitchensync.engine

import com.mapgie.kitchensync.data.model.FinishStep
import com.mapgie.kitchensync.data.model.Food
import com.mapgie.kitchensync.data.model.Meal
import com.mapgie.kitchensync.data.model.MethodKind
import com.mapgie.kitchensync.data.model.OneOff
import com.mapgie.kitchensync.data.model.OtherPart
import com.mapgie.kitchensync.data.model.PlannerSettings
import com.mapgie.kitchensync.data.model.SpecialFrom
import java.time.LocalDate
import kotlin.math.max

/*
 * Finishing a meal on another day. It becomes two meals: the one it was keeps what was done, and a new one has the
 * steps that are left. Each knows the other's steps, so neither plans them, and nothing is due twice.
 */

private val HEAT = Regex("heat\\d+|.+-heat\\d*")

/** What postponing makes of a meal. [rest] is null when nothing had been done, so the meal only moves. */
data class Postponed(val meal: Meal, val rest: Meal?) {
    /** The one that's still to be cooked. */
    val next get() = rest ?: meal
}

/**
 * Puts everything that isn't done off to [day], to be served at [serve], in a new meal called [newId] if any of it is.
 * [plan] is how it stands now.
 *
 * An oven that was hot will be cold by then, so heating it is still to do. Foods that had been given a time of their
 * own go back to the plan's, and a one-off step stays as far from serving as it was.
 */
fun Meal.postponed(plan: MealPlan, day: LocalDate, serve: String, today: LocalDate, newId: String): Postponed {
    val later = nearest(minuteOfDay(serve) - minuteOfDay(this.serve))
    fun shift(time: Int?) = time?.let { (it + later).mod(DAY) }
    // What's in a bowl that isn't full yet is still in it
    val halfFilled = plan.bowls.filterNot { isDone(it.key) || isSkipped(it.key) }.flatMap { it.itemKeys }.filter(::isDone).associateWith { true }
    fun put(steps: List<OneOff>) = copy(
        date = day.toString(), serve = serve, ticks = halfFilled, log = emptyMap(), ovens = emptyMap(), moves = emptyMap(),
        oneOffs = steps.map { it.copy(start = shift(it.start), ready = shift(it.ready)) },
    )

    val keys = plan.before.map { it.key } + plan.jobs.flatMap { it.keys }
    val done = keys.filter { isDone(it) && !HEAT.matches(it) }
    if (done.isEmpty()) return Postponed(put(oneOffs), rest = null)
    // Nobody was going to do a skipped step, so it isn't left over either
    val dealtWith = (done + keys.filter(::isSkipped)).toSet()
    val rest = put(oneOffs.filter { step -> step.keys().none(dealtWith::contains) }).copy(
        id = newId, skips = emptyMap(), timers = emptyMap(), extra = 0,
        startedIn = OtherPart(id, date.ifEmpty { today.toString() }, startedIn?.steps.orEmpty() + dealtWith),
    )
    val left = keys.filterNot { isDone(it) || isSkipped(it) }.toSet()
    return Postponed(copy(date = date.ifEmpty { today.toString() }, finishedIn = OtherPart(newId, day.toString(), left)), rest)
}

/** Every part of the meal that the one called [id] belongs to, itself included, first to last. */
fun List<Meal>.partsOf(id: String): List<Meal> {
    val byId = associateBy { it.id }
    val meal = byId[id] ?: return emptyList()
    fun follow(next: (Meal) -> OtherPart?) = generateSequence(meal) { part -> next(part)?.let { byId[it.meal] } }.drop(1).take(size).toList()
    return follow { it.startedIn }.reversed() + meal + follow { it.finishedIn }
}

/** The favourites, with a meal cooked over two days there once, as its last part. */
fun List<Meal>.favourites(): List<Meal> {
    val hearts = filter { it.favourite }
    val ids = hearts.map { it.id }.toSet()
    return hearts.filterNot { it.finishedIn?.meal in ids }
}

/** This plan once [steps] are for another day. It ends with the last thing that was done. */
internal fun MealPlan.without(steps: Set<String>): MealPlan {
    val kept = jobs.mapNotNull { job -> job.copy(keys = job.keys - steps).takeIf { it.keys.isNotEmpty() } }
    val shown = bars.filter { bar -> kept.any { it.before == bar.from && if (bar.food == null) it.kind == JobKind.HEAT && it.oven == bar.oven else bar.food in it.foods || bar.food in it.keys } }
    val end = (kept.map { it.before } + shown.map { it.to }).minOrNull() ?: end
    val prep = before.filterNot { it.key in steps }
    return copy(
        jobs = kept, bars = shown, before = prep, beforeTotal = prep.sumOf { it.minutes }, countdowns = emptyList(), warnings = emptyList(),
        bowls = bowls.filterNot { it.key in steps },
        ovens = ovens.mapIndexed { n, oven -> if (shown.any { it.oven == n }) oven.copy(shared = null) else oven.copy(temp = null, shared = null) },
        start = max(kept.maxOfOrNull { it.before } ?: end, end + 1), end = end, late = 0,
    )
}

/** What wasn't ticked but can't be done later either, such as stirring something that has finished cooking. [left] is the plan for the rest. */
fun MealPlan.leftBehind(after: Postponed, left: MealPlan): List<String> {
    val kept = left.jobs.flatMap { it.keys } + left.before.map { it.key }
    val lost = after.meal.finishedIn?.steps.orEmpty().filterNot { it in kept || HEAT.matches(it) }.toSet()
    return before.filter { it.key in lost }.map { "${it.name}: ${it.what.lowerFirst()}" } + jobs.filter { it.keys.any(lost::contains) }.map { it.title }
}

/** Foods that were last put on or in something hot, and haven't been taken off it or moved on. */
fun MealPlan.stillCooking(meal: Meal): List<String> = times.filterKeys { food ->
    val own = jobs.filter { food in it.foods && it.kind != JobKind.PREP && it.kind != JobKind.TURN }
    val last = own.lastOrNull { it.keys.any(meal::isDone) }
    last?.kind == JobKind.IN && last != own.last() && bars.any { it.food == food && it.from == last.before && it.kind in HOT } ||
        // A one-off step's bar goes by its own key
        last?.kind == JobKind.IN && isOneOff(food)
}.values.map { it.name }

private val HOT = setOf(BarKind.OVEN, BarKind.GRILL, BarKind.HOB, BarKind.MICROWAVE)

/** The part of a food that's left, and what its steps are called in the whole food. */
private class Left(val food: Food, val names: Map<String, String>, val whole: Set<String>)

/** Plans [meal] without the steps that were [done] before it. Steps keep the keys they have in the whole food. */
internal fun planLeft(meal: Meal, done: Set<String>, foods: Map<String, Food>, settings: PlannerSettings, plan: (Meal, Map<String, Food>) -> MealPlan): MealPlan {
    val left = meal.items.mapNotNull { item ->
        foods[item.food]?.takeIf { food -> done.any { it.startsWith("${food.id}-") } }
            ?.let { leftOf(it, item.weight ?: it.weight ?: 0.0, done, settings) }
    }
    val names = left.flatMap { it.names.entries }.associate { it.key to it.value }
    val short = names.entries.associate { it.value to it.key }
    val whole = left.flatMap { it.whole }.toSet()
    fun <T> Map<String, T>.shortened() = mapNotNull { (key, value) ->
        when (key) {
            in short -> short.getValue(key) to value
            in whole -> null
            else -> key to value
        }
    }.toMap()
    val rest = meal.copy(
        startedIn = null,
        ticks = meal.ticks.shortened(), skips = meal.skips.shortened(), log = meal.log.shortened(), ovens = meal.ovens.shortened(),
    )
    val found = plan(rest, foods + left.associate { it.food.id to it.food })
    fun named(keys: List<String>) = keys.map { names[it] ?: it }
    val keys = named(found.jobs.flatMap { it.keys } + found.before.map { it.key }).toSet()
    // Numbered as they were, as some may be standing filled from the day before
    val hasBowls = meal.items.any { item -> foods[item.food]?.prep.orEmpty().any { it.bowl != null } }
    val bowls = if (!hasBowls) emptyList() else plan(meal.copy(startedIn = null), foods).bowls.filter { it.key in keys || it.usedKey in keys }.map { it.copy(waiting = it.key !in keys) }
    return found.copy(
        bowls = bowls,
        jobs = found.jobs.map { it.copy(keys = named(it.keys)) },
        before = found.before.map { it.copy(key = names[it.key] ?: it.key) },
        countdowns = found.countdowns.map { it.copy(from = names[it.from] ?: it.from, to = named(it.to), overWhen = named(it.overWhen)) },
    )
}

private fun leftOf(food: Food, weight: Double, done: Set<String>, settings: PlannerSettings): Left {
    val id = food.id
    val names = mutableMapOf<String, String>()
    fun kind(method: String) = settings.methods.find { it.id == method }?.kind ?: MethodKind.OTHER

    // The same ones the planner counts
    val stages = food.cook.withIndex().filter { (_, step) -> step.method.isNotEmpty() && kind(step.method) != MethodKind.NONE }
    val isOut = "$id-out" in done
    // Whatever came before a step that's done has happened too, ticked or not
    val cooked = if (isOut) stages.size else stages.indices.lastOrNull { "$id-c$it" in done }?.plus(1) ?: 0
    val cook = stages.drop(cooked)
    cook.indices.forEach { names["$id-c$it"] = "$id-c${it + cooked}" }

    var (preps, waits) = 0 to 0
    var (prepsLeft, waitsLeft) = 0 to 0
    val prep = food.prep.filter { step ->
        val isWait = step.wait && step.minutes > 0
        if (step.wait && !isWait) return@filter false
        val key = if (isWait) "$id-w${waits++}" else "$id-p${preps++}"
        // Waiting comes before cooking, but there can still be something to get ready for a later step
        (key !in done && !(isWait && cooked > 0)).also { if (it) names[if (isWait) "$id-w${waitsLeft++}" else "$id-p${prepsLeft++}"] = key }
    }

    val longest = stages.indices.maxByOrNull { stageMinutes(stages[it].value, weight) } ?: 0
    var specialsLeft = 0
    val special = food.special.mapIndexedNotNull { n, one ->
        val own = stages.indexOfFirst { it.index == one.step }.takeIf { it >= 0 }
        val during = own ?: when (one.from) {
            SpecialFrom.END -> stages.lastIndex
            SpecialFrom.START -> 0
            else -> longest
        }
        if (during < cooked || done.any { it == "$id-s$n" || it.startsWith("$id-s$n-") }) return@mapIndexedNotNull null
        val now = "$id-s${specialsLeft++}"
        names[now] = "$id-s$n"
        (1..MAX_TURNS).forEach { names["$now-$it"] = "$id-s$n-$it" }
        one.copy(step = own?.let { it - cooked })
    }

    val rest = food.finish.indexOfFirst { it.minutes > 0 }
    val isCooked = stages.isNotEmpty() && cooked == stages.size
    val finish = if (!isCooked) food.finish else {
        // It has had all night to rest, so only the quick jobs are left
        val last = stages.last().value
        val saidAlready = kind(last.method) == MethodKind.HOB && last.stay && rest < 0
        val onOut = food.finish.filterIndexed { i, step -> step.minutes <= 0 && (rest < 0 || i < rest) }
        val quick = buildList {
            if (!isOut && !saidAlready && onOut.isNotEmpty()) add("$id-out" to FinishStep(onOut.joinToString(". ") { it.what }))
            food.finish.filterIndexed { i, step -> step.minutes <= 0 && rest in 0..<i }.forEachIndexed { n, step -> if ("$id-f$n" !in done) add("$id-f$n" to step) }
        }
        quick.forEachIndexed { n, (key, _) -> names["$id-f$n"] = key }
        // The planner says what to do to food without cooking only after a rest, so this one takes no time
        if (quick.isEmpty()) emptyList() else listOf(FinishStep("Rest", NO_TIME)) + quick.map { it.second }
    }
    // "Ready to serve", which takes the key after the last of its cooking
    if (isCooked || stages.isEmpty()) names["$id-c0"] = "$id-c${stages.size}"

    val whole = stages.indices.map { "$id-c$it" } + (0..<preps).map { "$id-p$it" } + (0..<waits).map { "$id-w$it" } +
        food.special.indices.flatMap { n -> listOf("$id-s$n") + (1..MAX_TURNS).map { "$id-s$n-$it" } } + food.finish.indices.map { "$id-f$it" }
    return Left(food.copy(prep = prep.map { it.copy(usedIn = cook.indexOfFirst { step -> step.index == it.usedIn }.takeIf { i -> i >= 0 }) }, cook = cook.map { it.value }, special = special, finish = finish), names, whole.toSet())
}

/** The most times the planner repeats one instruction. */
private const val MAX_TURNS = 12

/** More than nothing, and rounds to no minutes. */
private const val NO_TIME = 1e-12
