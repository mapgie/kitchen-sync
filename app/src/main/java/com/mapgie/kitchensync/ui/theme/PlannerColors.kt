package com.mapgie.kitchensync.ui.theme

import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import com.mapgie.kitchensync.engine.BarKind

/** Planner colours that are the same in light and dark. They always sit beside a name, never on their own. */
object PlannerColors {
    /** Text on any of the bar or category colours. */
    val onColour = Color(0xFF2B1429)

    /** The colours a food category can have, by the name saved with it. */
    val categories: Map<String, Color> = linkedMapOf(
        "rose" to Color(0xFFF0A3A3),
        "amber" to Color(0xFFF3C567),
        "blue" to Color(0xFF9CC3F0),
        "sand" to Color(0xFFDCC7A6),
        "lime" to Color(0xFFCFE083),
        "green" to Color(0xFF8FD0A0),
        "pink" to Color(0xFFF2B0D4),
        "violet" to Color(0xFFC4B0F0),
        "copper" to Color(0xFFE3AE86),
        "teal" to Color(0xFF86D3D0),
    )
}

/**
 * The colours of the cooking chart and the panel it sits on. They mean something
 * in the plan, so they don't change with the palette, only between light and dark.
 *
 * Every bar colour has at least 3:1 contrast with [panel], and at least 4.5:1 with
 * the [PlannerColors.onColour] text used on labels.
 */
data class ChartColors(
    /** Behind the whole chart, and behind the date on the Meals screen. */
    val deck: Color,
    val onDeck: Color,
    /** The starting time and other highlights on [deck]. */
    val accent: Color,
    /** Behind each group of bars. */
    val panel: Color,
    private val ovens: List<Color>,
    private val hob: Color,
    private val grill: Color,
    private val microwave: Color,
    private val other: Color,
    private val wait: Color,
    private val rest: Color,
    private val prep: Color,
) {
    fun oven(index: Int): Color = ovens[index % ovens.size]

    fun bar(kind: BarKind, oven: Int?): Color = when (kind) {
        BarKind.OVEN, BarKind.HEAT -> oven(oven ?: 0)
        BarKind.HOB -> hob
        BarKind.GRILL -> grill
        BarKind.MICROWAVE -> microwave
        BarKind.OTHER -> other
        BarKind.WAIT -> wait
        BarKind.REST -> rest
        BarKind.PREP -> prep
    }

    /** The same chart for "WCAG accessible colours": its text reads at 7:1 on both grounds. */
    fun withWcagContrast(): ChartColors {
        val dark = deck.luminance() < 0.5f
        val ground = worstGround(listOf(deck, panel), dark)
        return copy(
            onDeck = onDeck.adjustedForContrast(ground, WCAG_TEXT_RATIO, darken = !dark),
            accent = accent.adjustedForContrast(ground, WCAG_TEXT_RATIO, darken = !dark),
        )
    }
}

internal val LightChartColors = ChartColors(
    deck = Color(0xFFFFE9DC),
    onDeck = Color(0xFF43203F),
    accent = Color(0xFF7A3B78),
    panel = Color(0xFFFFFBF7),
    ovens = listOf(Color(0xFFDB713A), Color(0xFF9179DB), Color(0xFF359BA3)),
    hob = Color(0xFFD85F7D),
    grill = Color(0xFF7F9A35),
    microwave = Color(0xFF5F8FD8),
    other = Color(0xFF8A828C),
    wait = Color(0xFFA682A6),
    rest = Color(0xFF9C8C88),
    prep = Color(0xFFB0854A),
)

internal val DarkChartColors = ChartColors(
    deck = Color(0xFF3D2140),
    onDeck = Color(0xFFFFFFFF),
    accent = Color(0xFFFFB78F),
    panel = Color(0xFF2B152D),
    ovens = listOf(Color(0xFFFFA877), Color(0xFFB3A0F0), Color(0xFF7CD0D4)),
    hob = Color(0xFFF291AB),
    grill = Color(0xFFB9E37C),
    microwave = Color(0xFF93B8F0),
    other = Color(0xFFF1E9F0),
    wait = Color(0xFFC3A0C3),
    rest = Color(0xFFA3929F),
    prep = Color(0xFFE8C9A0),
)

val LocalChartColors = staticCompositionLocalOf { LightChartColors }

/**
 * True with "WCAG accessible colours" on. Anything a screen says with colour then has to be
 * said another way too: a pattern, a shape or a word.
 */
val LocalBeyondColour = staticCompositionLocalOf { false }
