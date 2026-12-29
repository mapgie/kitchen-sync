package com.mapgie.kitchensync.engine

import com.mapgie.kitchensync.data.model.CookStep
import com.mapgie.kitchensync.data.model.Oven
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/** A food's time on a tray. [after] is how many minutes before serving it comes out. */
internal class TrayStage(val step: CookStep, val weight: Double, val after: Int)

/** Foods that go in the same oven together and come out together. */
internal class Tray(val key: String) {
    val stages = mutableListOf<TrayStage>()
    val foodIds = mutableListOf<String>()

    /** Holds something that rests afterwards, so its temperature matters more. */
    var joint = false
    var oven: Int? = null
}

/** A stretch in an oven, as minutes before serving: in at [from], out at [to]. */
internal data class Span(val from: Int, val to: Int)

/**
 * Grilling or microwaving inside [oven], which can't bake while that's going on. [span] is a first guess,
 * and it could be up to [slack] minutes earlier.
 */
internal class InsideUse(val oven: Int, val span: Span, val slack: Int)

internal fun Span.overlaps(other: Span) = from > other.to && other.from > to

/** How many minutes there are more than [room] trays in at once. */
internal fun overfullMinutes(spans: List<Span>, room: Int): Int {
    val high = max(0, spans.maxOfOrNull { it.from } ?: 0)
    val low = min(high, spans.minOfOrNull { it.to } ?: high)
    return (low until high).count { t -> spans.count { t < it.from && t >= it.to } > room }
}

/**
 * Picks an oven for every tray that doesn't have one, and a temperature for every oven.
 * Not baking in an oven while it's grilling or microwaving counts most, then the right temperature,
 * then room on the shelves. An oven to use last gets food only when one of those would suffer without it,
 * and never food that rests afterwards.
 *
 * Sets [Tray.oven], and returns each oven's temperature, or null for one that isn't used.
 */
internal fun chooseOvens(trays: List<Tray>, ovens: List<Oven>, inside: List<InsideUse> = emptyList(), preheat: Int = 0): List<Double?> {
    if (trays.isEmpty() || ovens.isEmpty()) return ovens.map { null }

    val pick = IntArray(trays.size) { trays[it].oven ?: 0 }
    val free = trays.indices.filter { trays[it].oven == null }
    var best: OvenChoice? = null

    val combinations = ovens.size.toDouble().pow(free.size)
    if (combinations <= MAX_COMBINATIONS) {
        for (k in 0 until combinations.toInt()) {
            var rest = k
            free.forEach { pick[it] = rest % ovens.size; rest /= ovens.size }
            val choice = scoreOvens(trays, ovens, pick, inside, preheat)
            if (best == null || choice.cost < best.cost - EPSILON) best = choice
        }
    } else {
        // Too many ways to try them all, so settle one tray at a time.
        free.forEach { i ->
            pick[i] = ovens.indices.minBy { n -> pick[i] = n; scoreOvens(trays, ovens, pick, inside, preheat).cost }
        }
        best = scoreOvens(trays, ovens, pick, inside, preheat)
    }

    val chosen = checkNotNull(best)
    trays.forEachIndexed { i, tray -> tray.oven = chosen.pick[i] }
    return chosen.temps
}

private const val MAX_COMBINATIONS = 5000
internal const val EPSILON = 1e-9

/** Less than any wrong temperature or over-full oven costs, and more than sharing at another temperature the food is known to work at. */
private const val LAST_COST = 1.0
private const val LAST_WITH_JOINT_COST = 1000.0

/** As much as a food being 50 degrees out. */
private const val INSIDE_COST = 6.0

private class OvenChoice(val cost: Double, val temps: List<Double?>, val pick: IntArray)

private fun scoreOvens(trays: List<Tray>, ovens: List<Oven>, pick: IntArray, inside: List<InsideUse>, preheat: Int): OvenChoice {
    var cost = 0.0
    val someLast = ovens.any { it.last } && !ovens.all { it.last }
    val temps = ovens.mapIndexed { n, oven ->
        val mine = trays.filterIndexed { i, _ -> pick[i] == n }
        if (mine.isEmpty()) return@mapIndexed null

        val candidates = mine.flatMap { it.stages }
            .flatMap { s -> listOf(s.step.ovenTemp) + s.step.also.map { it.temp } }
            .distinct()
        val costs = candidates.map { it to temperatureCost(mine, it) }
        val (temp, tempCost) = costs.minBy { it.second }
        cost += tempCost

        val spans = mine.map { tray ->
            Span(
                from = tray.stages.maxOf { it.after + stageMinutes(it.step, it.weight, temp) },
                to = tray.stages.minOf { it.after },
            )
        }
        val over = overfullMinutes(spans, oven.trays)
        cost += over * .12
        if (someLast) {
            if (over > 0) cost += LAST_COST
            if (oven.last) cost += mine.sumOf { if (it.joint) LAST_WITH_JOINT_COST else LAST_COST }
        }
        val hot = Span(spans.maxOf { it.from } + preheat, spans.minOf { it.to })
        cost += INSIDE_COST * inside.count { use ->
            use.oven == n && (0..use.slack).all { hot.overlaps(Span(use.span.from + it, use.span.to + it)) }
        }
        temp
    }
    return OvenChoice(cost, temps, pick.copyOf())
}

private fun temperatureCost(trays: List<Tray>, temp: Double): Double =
    trays.flatMap { tray -> tray.stages.map { it.step to if (tray.joint) 3 else 1 } }
        .fold(0.0) { total, (step, importance) ->
            total + when {
                step.ovenTemp == temp -> 0.0
                step.also.any { it.temp == temp } -> .4
                else -> importance * (1 + abs(temp - step.ovenTemp) / 10)
            }
        }
