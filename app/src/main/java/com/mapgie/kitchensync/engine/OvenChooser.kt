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

/** How many minutes there are more than [room] trays in at once. */
internal fun overfullMinutes(spans: List<Span>, room: Int): Int {
    val high = max(0, spans.maxOfOrNull { it.from } ?: 0)
    val low = min(high, spans.minOfOrNull { it.to } ?: high)
    return (low until high).count { t -> spans.count { t < it.from && t >= it.to } > room }
}

/**
 * Picks an oven for every tray that doesn't have one, and a temperature for every oven.
 * The right temperature counts most, then room on the shelves.
 *
 * Sets [Tray.oven], and returns each oven's temperature, or null for one that isn't used.
 */
internal fun chooseOvens(trays: List<Tray>, ovens: List<Oven>): List<Double?> {
    if (trays.isEmpty() || ovens.isEmpty()) return ovens.map { null }

    val pick = IntArray(trays.size) { trays[it].oven ?: 0 }
    val free = trays.indices.filter { trays[it].oven == null }
    var best: OvenChoice? = null

    val combinations = ovens.size.toDouble().pow(free.size)
    if (combinations <= MAX_COMBINATIONS) {
        for (k in 0 until combinations.toInt()) {
            var rest = k
            free.forEach { pick[it] = rest % ovens.size; rest /= ovens.size }
            val choice = scoreOvens(trays, ovens, pick)
            if (best == null || choice.cost < best.cost - EPSILON) best = choice
        }
    } else {
        // Too many ways to try them all, so settle one tray at a time.
        free.forEach { i ->
            pick[i] = ovens.indices.minBy { n -> pick[i] = n; scoreOvens(trays, ovens, pick).cost }
        }
        best = scoreOvens(trays, ovens, pick)
    }

    val chosen = checkNotNull(best)
    trays.forEachIndexed { i, tray -> tray.oven = chosen.pick[i] }
    return chosen.temps
}

private const val MAX_COMBINATIONS = 5000
internal const val EPSILON = 1e-9

private class OvenChoice(val cost: Double, val temps: List<Double?>, val pick: IntArray)

private fun scoreOvens(trays: List<Tray>, ovens: List<Oven>, pick: IntArray): OvenChoice {
    var cost = 0.0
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
        cost += overfullMinutes(spans, oven.trays) * .12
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
