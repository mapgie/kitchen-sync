package com.mapgie.kitchensync.engine

/** One box of the cooking chart: an oven, the hob, or somewhere food waits. */
data class ChartBox(
    val group: BarGroup,
    /** Oven index when [group] is [BarGroup.OVEN]. */
    val oven: Int?,
    val rows: List<ChartLine>,
)

/** One named line of a box, with its bars from earliest to latest. */
data class ChartLine(val name: String, val bars: List<PlanBar>)

/** Where a bar is drawn, as distances across the chart. */
data class BarSpan(val left: Float, val right: Float)

/**
 * Where each of [bars] is drawn, in the same order, given each one's true span.
 *
 * Prep is often only a minute, so it is widened to [shortest]. It grows earlier, so it
 * still ends on time and doesn't cover what it leads into. Jobs in a row are pushed
 * along rather than drawn on top of each other, and none starts before the chart does.
 */
fun drawnSpans(bars: List<PlanBar>, shortest: Float, trueSpan: (PlanBar) -> BarSpan): List<BarSpan> {
    val spans = bars.map(trueSpan).toMutableList()
    val prep = bars.indices.filter { bars[it].kind == BarKind.PREP }.sortedByDescending { bars[it].from }
    var limit = Float.POSITIVE_INFINITY
    prep.reversed().forEach { i ->
        val right = minOf(spans[i].right, limit)
        spans[i] = BarSpan(minOf(spans[i].left, right - shortest), right)
        limit = spans[i].left
    }
    var edge = 0f
    prep.forEach { i ->
        val left = maxOf(spans[i].left, edge)
        spans[i] = BarSpan(left, maxOf(spans[i].right, left + shortest))
        edge = spans[i].right
    }
    return spans
}

/** The line a bar is drawn on. */
private data class Place(val group: BarGroup, val oven: Int?, val row: String)

/**
 * The chart's boxes, from top to bottom.
 *
 * Prep done alongside goes on that food's first line in an oven or hob box, so it
 * leads into what happens next. Food that isn't cooked keeps its prep in a box of its own.
 */
fun MealPlan.chartBoxes(): List<ChartBox> {
    val firstLine = bars.filter { it.food != null && (it.group == BarGroup.OVEN || it.group == BarGroup.TOP) }
        .groupBy { it.food }
        .mapValues { (_, inBoxes) -> inBoxes.maxBy { it.from }.place() }
    return bars.groupBy { bar -> firstLine[bar.food].takeIf { bar.kind == BarKind.PREP } ?: bar.place() }
        .map { (place, onLine) -> place to ChartLine(place.row, onLine.sortedByDescending { it.from }) }
        .groupBy({ (place, _) -> place.group to place.oven }, { (_, line) -> line })
        .map { (box, lines) -> ChartBox(box.first, box.second, lines.sortedWith(preheatThenEarliest)) }
        .sortedWith(compareBy({ it.group.ordinal }, { it.oven ?: 0 }))
}

private fun PlanBar.place() = Place(group, oven, row)

private val preheatThenEarliest =
    compareByDescending<ChartLine> { line -> line.bars.any { it.kind == BarKind.HEAT } }
        .thenByDescending { it.bars.first().from }
