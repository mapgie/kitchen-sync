package com.mapgie.kitchensync.ui.screens.cook

import com.mapgie.kitchensync.engine.BarKind
import com.mapgie.kitchensync.engine.BarSpan

/** What a kind of section is called, in the key and above the section itself. */
internal val BarKind.title: String
    get() = when (this) {
        BarKind.HEAT -> "Preheating"
        BarKind.OVEN -> "Oven"
        BarKind.HOB -> "Hob"
        BarKind.GRILL -> "Grill"
        BarKind.MICROWAVE -> "Microwave"
        BarKind.OTHER -> "Other"
        BarKind.WAIT -> "Waiting"
        BarKind.REST -> "Resting"
        BarKind.PREP -> "Prep"
    }

/** The start of [title], for a line too crowded for whole words. No two kinds share one. */
internal val BarKind.shortTitle: String
    get() = when (this) {
        BarKind.HEAT -> "Pre"
        BarKind.PREP -> "Pr"
        BarKind.OVEN -> "Ov"
        BarKind.OTHER -> "Ot"
        else -> title.take(1)
    }

/** Where each label starts, and whether every one of them still touches its own section. */
internal data class LabelRow(val lefts: List<Float>, val fits: Boolean)

/**
 * Centres a label of each width over its section, then moves labels just far enough
 * apart not to overlap and to stay between 0 and [across]. Sections go from left to right.
 */
internal fun placeLabels(sections: List<BarSpan>, widths: List<Float>, across: Float, gap: Float): LabelRow {
    val lefts = sections.indices.map { (sections[it].left + sections[it].right - widths[it]) / 2 }.toMutableList()
    var clear = 0f
    for (i in lefts.indices) {
        lefts[i] = maxOf(lefts[i], clear)
        clear = lefts[i] + widths[i] + gap
    }
    var limit = across
    for (i in lefts.indices.reversed()) {
        lefts[i] = minOf(lefts[i], limit - widths[i])
        limit = lefts[i] - gap
    }
    val fits = lefts.indices.all { i ->
        lefts[i] >= 0f && lefts[i] < sections[i].right && lefts[i] + widths[i] > sections[i].left
    }
    return LabelRow(lefts, fits)
}

/**
 * Which labels on a line have to be shortened for all of them to fit, starting with
 * the ones that stick out furthest past their own section.
 */
internal fun labelsToShorten(sections: List<BarSpan>, widths: List<Float>, shortWidths: List<Float>, across: Float, gap: Float): Set<Int> {
    val shortened = mutableSetOf<Int>()
    val longestFirst = sections.indices.sortedByDescending { widths[it] - (sections[it].right - sections[it].left) }
    for (next in longestFirst) {
        if (placeLabels(sections, widths.indices.map { if (it in shortened) shortWidths[it] else widths[it] }, across, gap).fits) break
        shortened += next
    }
    return shortened
}
