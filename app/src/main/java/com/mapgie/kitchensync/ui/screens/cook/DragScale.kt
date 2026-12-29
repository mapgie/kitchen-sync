package com.mapgie.kitchensync.ui.screens.cook

import kotlin.math.roundToInt

/** A step that stays where it is while another is dragged: how tall its row is, and when it's due, in minutes before serving. */
internal data class Still(val height: Float, val before: Int)

/**
 * Turns how far a step has been dragged into its new time. The list is sorted by time, so halfway down another step's row
 * is that step's own time, and between two rows the time slides from one to the other. Only the steps that stay put
 * count, so the rows moving out of the way can't change the answer.
 *
 * [index] is how many of the [still] steps come before it, and [start] is its time now. Past either end of the list, each
 * [perMinute] pixels is a minute.
 */
internal class DragScale(still: List<Still>, index: Int, private val start: Int, private val perMinute: Float) {
    private val marks: List<Pair<Float, Int>> = buildList {
        var top = 0f
        still.forEach { add(top + it.height / 2 to it.before); top += it.height }
    }

    private val from: Float = when {
        marks.isEmpty() -> 0f
        index <= 0 -> marks.first().let { (at, before) -> at - (start - before) * perMinute }
        index >= marks.size -> marks.last().let { (at, before) -> at + (before - start) * perMinute }
        else -> {
            val (above, earlier) = marks[index - 1]
            val (below, later) = marks[index]
            above + (below - above) * if (earlier == later) .5f else (earlier - start).toFloat() / (earlier - later)
        }
    }

    /** The time, in minutes before serving, after dragging down by [distance] pixels, or up when that's negative. */
    fun timeAt(distance: Float): Int {
        // Lifting it mustn't move it, even where several steps share a time
        if (distance == 0f || marks.isEmpty()) return start - (distance / perMinute).roundToInt()
        val at = from + distance
        val next = marks.indexOfFirst { it.first > at }
        return when (next) {
            0 -> marks.first().let { (mark, before) -> before + ((mark - at) / perMinute).roundToInt() }
            -1 -> marks.last().let { (mark, before) -> before - ((at - mark) / perMinute).roundToInt() }
            else -> {
                val (above, earlier) = marks[next - 1]
                val (below, later) = marks[next]
                (earlier + (later - earlier) * (at - above) / (below - above)).roundToInt()
            }
        }
    }
}
