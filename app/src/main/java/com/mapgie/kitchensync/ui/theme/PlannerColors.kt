package com.mapgie.kitchensync.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import com.mapgie.kitchensync.engine.BarKind

/** Planner colours that are the same in light and dark. They always sit beside a name, never on their own. */
object PlannerColors {
    /** Text on any of the bar or category colours. */
    val onColour = Color(0xFF2B1429)

    /** Text on [colour], which may have been darkened to stand out in someone's theme. */
    fun on(colour: Color): Color =
        if (contrastRatio(onColour, colour) >= TEXT_RATIO) onColour
        else listOf(Color.Black, Color.White).maxBy { contrastRatio(it, colour) }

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
 * A bowl's colour, by its number from 1: the theme's own three as bright as the bowls in the app's icon, then
 * the same three paler. Its number is always on it, and its glaze changes too, so none is known by colour alone.
 */
fun ColorScheme.bowl(number: Int): Color {
    val n = number - 1
    val (hue, strength) = listOf(tertiary, secondary, primary)[n % 3].toHsl()
    // A theme without colour has bowls without colour
    return Color.hsl(hue, if (strength < .08f) 0f else .85f, if (n / 3 % 2 == 0) .76f else .86f)
}

/** What's behind a bowl and its words: a card, with a little of the bowl's colour in it. */
fun ColorScheme.bowlCard(number: Int): Color = lerp(listCard, bowl(number), if (surface.needsLightText()) .12f else .26f)

/** How much of the panel shows through plain preheating. */
private const val PALE = .45f

/** How much of the oven's colour is in the tint behind preheating's stripes. */
private const val STRIPED_TINT = .35f

/**
 * The colours of the cooking chart, and of the band across the top of every screen.
 *
 * The bars mean something in the plan, so each keeps its colour whatever the theme,
 * unless someone picks another in Settings (see [TimelineLook]). What they sit on follows the theme: see [inTheme].
 */
data class ChartColors(
    /** The band across the top of every screen, and behind the whole chart. */
    val deck: Color,
    val onDeck: Color,
    /** The starting time and other highlights on [deck]. */
    val accent: Color,
    /** Behind each group of bars. */
    val panel: Color,
    private val bars: Map<TimelineSlot, Color>,
) {
    fun oven(index: Int): Color = bars.getValue(TimelineSlot.oven(index))

    /** Preheating has the colour of its oven. */
    fun bar(kind: BarKind, oven: Int?): Color =
        if (kind == BarKind.HEAT) oven(oven ?: 0) else bars.getValue(TimelineSlot.of(kind, oven))

    /** The colour a bar is filled with. Preheating is paler than its oven, so the two can be told apart. */
    fun fill(kind: BarKind, oven: Int?, look: TimelineLook): Color {
        val colour = bar(kind, oven)
        return when {
            kind != BarKind.HEAT -> colour
            look.pattern(kind, oven) != null -> colour.copy(alpha = STRIPED_TINT).compositeOver(panel)
            look.fullStrength -> colour
            else -> lerp(colour, panel, PALE)
        }
    }

    /**
     * The colour of a bar's pattern. Most are cut out in the panel's colour, but preheating's is drawn
     * in its oven's colour on a tint of it, so it never looks like its oven whichever pattern each has.
     * It's made stronger where it has to reach 3:1 on that tint.
     */
    fun ink(kind: BarKind, oven: Int?, look: TimelineLook): Color {
        if (kind != BarKind.HEAT) return panel
        val stripes = bar(kind, oven)
        return if (look.fullStrength) stripes.adjustedForContrast(fill(kind, oven, look), BAR_RATIO, darken = !panel.needsLightText()) else stripes
    }

    /** [colour] as a bar shows it here: changed only if it would be hard to see, and then only in how light it is. */
    fun shown(colour: TimelineColour): Color {
        val dark = panel.needsLightText()
        return (if (dark) colour.dark else colour.light).adjustedForContrast(panel, BAR_RATIO, darken = !dark)
    }

    /** This chart with the bar colours someone has picked. */
    fun withLook(look: TimelineLook): ChartColors =
        copy(bars = bars.mapValues { (slot, colour) -> look.chosen[slot]?.let(::shown) ?: colour })

    /**
     * This chart on [scheme]'s own backgrounds. A bar only changes if it would be hard
     * to see there, and then only in how light it is, so an orange oven stays orange.
     */
    fun inTheme(scheme: ColorScheme, deck: Color): ChartColors {
        val panel = scheme.surface
        val dark = panel.needsLightText()
        val ground = worstGround(listOf(deck, panel), dark)
        fun Color.visible() = adjustedForContrast(panel, BAR_RATIO, darken = !dark)
        return copy(
            deck = deck,
            onDeck = scheme.onBackground.adjustedForContrast(ground, TEXT_RATIO, darken = !dark),
            accent = scheme.primary.adjustedForContrast(ground, TEXT_RATIO, darken = !dark),
            panel = panel,
            bars = bars.mapValues { it.value.visible() },
        )
    }

    /** This chart for "WCAG accessible colours": its text reads at 7:1 on both grounds. */
    fun withWcagContrast(): ChartColors {
        val dark = panel.needsLightText()
        // A band that no text can read well on moves towards the panel, which some can
        val clear = (0..10).map { lerp(deck, panel, it / 10f) }
            .first { it.needsLightText() == dark && it.bestTextRatio() >= WCAG_TEXT_RATIO || it == panel }
        val ground = worstGround(listOf(clear, panel), dark)
        return copy(
            deck = clear,
            onDeck = onDeck.adjustedForContrast(ground, WCAG_TEXT_RATIO, darken = !dark),
            accent = accent.adjustedForContrast(ground, WCAG_TEXT_RATIO, darken = !dark),
        )
    }
}

private fun usualBars(shade: (TimelineColour) -> Color): Map<TimelineSlot, Color> =
    TimelineSlot.entries.mapNotNull { slot -> slot.usualColour?.let { slot to shade(it) } }.toMap()

internal val LightChartColors = ChartColors(
    deck = Color(0xFFFFE9DC),
    onDeck = Color(0xFF43203F),
    accent = Color(0xFF7A3B78),
    panel = Color(0xFFFFFBF7),
    bars = usualBars { it.light },
)

internal val DarkChartColors = ChartColors(
    deck = Color(0xFF3D2140),
    onDeck = Color(0xFFFFFFFF),
    accent = Color(0xFFFFB78F),
    panel = Color(0xFF2B152D),
    bars = usualBars { it.dark },
)

/** The chart and top band for a theme. */
fun chartColorsFor(theme: AppTheme, scheme: ColorScheme): ChartColors {
    val dark = scheme.background.luminance() < 0.5f
    // Peach & Lilac has a colour for each half of its name, and the light one leads with peach
    val peach = theme == AppTheme.PEACH_LILAC || theme == AppTheme.PEACH_LILAC_SYSTEM
    val tint = if (peach && !dark) scheme.tertiaryContainer else scheme.primaryContainer
    return (if (dark) DarkChartColors else LightChartColors).inTheme(scheme, lerp(scheme.background, tint, .55f))
}

val LocalChartColors = staticCompositionLocalOf { LightChartColors }

/**
 * True with "WCAG accessible colours" on. Anything a screen says with colour then has to be
 * said another way too: a pattern, a shape or a word.
 */
val LocalBeyondColour = staticCompositionLocalOf { false }
