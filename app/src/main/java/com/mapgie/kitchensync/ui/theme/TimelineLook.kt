package com.mapgie.kitchensync.ui.theme

import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import com.mapgie.kitchensync.data.preferences.AppPreferences
import com.mapgie.kitchensync.engine.BarKind

/** A colour a bar on the timeline can have. The names are saved, so don't change them. */
enum class TimelineColour(val title: String, internal val light: Color, internal val dark: Color) {
    ORANGE("Orange", Color(0xFFDB713A), Color(0xFFFFA877)),
    RED("Red", Color(0xFFC8453F), Color(0xFFFF8F87)),
    PINK("Pink", Color(0xFFD85F7D), Color(0xFFF291AB)),
    MAUVE("Mauve", Color(0xFFA682A6), Color(0xFFC3A0C3)),
    VIOLET("Violet", Color(0xFF9179DB), Color(0xFFB3A0F0)),
    BLUE("Blue", Color(0xFF5F8FD8), Color(0xFF93B8F0)),
    TEAL("Teal", Color(0xFF359BA3), Color(0xFF7CD0D4)),
    GREEN("Green", Color(0xFF3B9B6B), Color(0xFF5CBF85)),
    OLIVE("Olive", Color(0xFF7F9A35), Color(0xFFB9E37C)),
    GOLD("Gold", Color(0xFFAD8700), Color(0xFFF5D060)),
    TAUPE("Taupe", Color(0xFF9C8C88), Color(0xFFA3929F)),
    GREY("Grey", Color(0xFF8A828C), Color(0xFFF1E9F0)),
}

/**
 * What a bar is filled with when its pattern is on. None is an outline, because that means the bar is selected.
 * The names are saved, so don't change them.
 */
enum class BarPattern(val title: String) {
    DASHES("Dashes"),
    DOUBLE_DASHES("Two rows of dashes"),
    TRIPLE_DASHES("Three rows of dashes"),
    DIAGONAL("Slanted stripes"),
    DOTS("Dots"),
    UPRIGHT("Upright stripes"),
    ZIGZAG("Zigzags"),
    PLUSES("Pluses"),
    CHECKED("Checks"),
    ARROWS("Arrows"),
    LEVEL("Level stripes"),
    CROSSED("Crossed stripes"),
    RINGS("Rings"),
}

/**
 * Something on the timeline with a look of its own: the kinds of bar, with a slot for each oven.
 * The names are saved, so don't change them.
 */
enum class TimelineSlot(
    /** Null for preheating, which is a paler version of its oven. */
    val usualColour: TimelineColour?,
    val usualPattern: BarPattern,
) {
    OVEN_1(TimelineColour.ORANGE, BarPattern.DASHES),
    OVEN_2(TimelineColour.VIOLET, BarPattern.DOUBLE_DASHES),
    OVEN_3(TimelineColour.TEAL, BarPattern.TRIPLE_DASHES),
    OVEN_4(TimelineColour.GOLD, BarPattern.CROSSED),
    OVEN_5(TimelineColour.RED, BarPattern.RINGS),
    PREHEATING(null, BarPattern.DIAGONAL),
    HOB(TimelineColour.PINK, BarPattern.DOTS),
    GRILL(TimelineColour.OLIVE, BarPattern.UPRIGHT),
    MICROWAVE(TimelineColour.BLUE, BarPattern.ZIGZAG),
    OTHER(TimelineColour.GREY, BarPattern.PLUSES),
    PREP(TimelineColour.GREEN, BarPattern.CHECKED),
    WAITING(TimelineColour.MAUVE, BarPattern.ARROWS),
    RESTING(TimelineColour.TAUPE, BarPattern.LEVEL);

    companion object {
        val ovens = listOf(OVEN_1, OVEN_2, OVEN_3, OVEN_4, OVEN_5)

        /** A sixth oven looks like the first. */
        fun oven(index: Int): TimelineSlot = ovens[index % ovens.size]

        fun of(kind: BarKind, oven: Int?): TimelineSlot = when (kind) {
            BarKind.OVEN -> oven(oven ?: 0)
            BarKind.HEAT -> PREHEATING
            BarKind.HOB -> HOB
            BarKind.GRILL -> GRILL
            BarKind.MICROWAVE -> MICROWAVE
            BarKind.OTHER -> OTHER
            BarKind.PREP -> PREP
            BarKind.WAIT -> WAITING
            BarKind.REST -> RESTING
        }
    }
}

/** The look chosen for the timeline on this phone. */
data class TimelineLook(
    /** Only the colours that aren't the usual ones. */
    val chosen: Map<TimelineSlot, TimelineColour> = emptyMap(),
    /** The bars whose pattern is on. */
    val patterns: Set<TimelineSlot> = emptySet(),
    /** Only the patterns that aren't the usual ones, whether they're on or not. */
    val chosenPatterns: Map<TimelineSlot, BarPattern> = emptyMap(),
    /** Draws preheating as strong as its oven, because the paler shade is under 3:1. */
    val fullStrength: Boolean = false,
) {
    /** What a bar is filled with, or null for a plain one. */
    fun pattern(kind: BarKind, oven: Int?): BarPattern? = TimelineSlot.of(kind, oven).let { slot -> patternOf(slot).takeIf { slot in patterns } }

    /** The pattern this bar has whenever it's on. */
    fun patternOf(slot: TimelineSlot): BarPattern = chosenPatterns[slot] ?: slot.usualPattern

    fun colour(slot: TimelineSlot): TimelineColour? = slot.usualColour?.let { chosen[slot] ?: it }

    /**
     * Groups of [slots] that nothing but their names tells apart: the same colour, with the same pattern or none.
     * Preheating is left out, since it's always paler than its oven.
     */
    fun lookAlikes(slots: List<TimelineSlot>): List<List<TimelineSlot>> =
        slots.filter { colour(it) != null }.groupBy { slot -> colour(slot) to patternOf(slot).takeIf { slot in patterns } }.values.filter { it.size > 1 }

    /** Groups of [slots] that share a pattern but not a colour, which matters when colour can't be relied on. */
    fun samePatterns(slots: List<TimelineSlot>): List<List<TimelineSlot>> =
        slots.filter { it in patterns && colour(it) != null }.groupBy(::patternOf).values.filter { group -> group.distinctBy(::colour).size > 1 }
}

/**
 * Patterns start on for what comes before and after cooking, or for every bar with "WCAG accessible colours". Each of the two keeps its
 * own choices, so trying the accessible colours doesn't lose what was picked before.
 */
fun AppPreferences.timelineLook(): TimelineLook {
    fun Set<String>.slots() = mapNotNull { name -> TimelineSlot.entries.find { it.name == name } }.toSet()
    return TimelineLook(
        chosen = timelineColours.mapNotNull { (slot, colour) ->
            val known = TimelineSlot.entries.find { it.name == slot }?.takeIf { it.usualColour != null }
            val picked = TimelineColour.entries.find { it.name == colour }
            if (known != null && picked != null) known to picked else null
        }.toMap(),
        patterns = if (wcagMode) TimelineSlot.entries.toSet() - timelinePatternsOff.slots() else timelinePatternsOn.slots(),
        chosenPatterns = timelinePatterns.mapNotNull { (slot, pattern) ->
            val known = TimelineSlot.entries.find { it.name == slot }
            val picked = BarPattern.entries.find { it.name == pattern }
            if (known != null && picked != null) known to picked else null
        }.toMap(),
        fullStrength = wcagMode,
    )
}

val LocalTimelineLook = staticCompositionLocalOf { TimelineLook() }
