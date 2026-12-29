package com.mapgie.kitchensync.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import com.mapgie.kitchensync.ui.planner.CookingTime

/** A very fine pattern for each tag colour, so that meals can be told apart without colour. */
enum class TagPattern(val title: String) {
    DIAGONAL("Diagonal lines"),
    DOTS("Dots"),
    WAVES("Waves"),
    UPRIGHT("Upright lines"),
    ZIGZAG("Zigzags"),
    LEVEL("Level lines"),
    PLUSES("Small pluses"),
    SQUARES("Squares"),
    BRICKS("Bricks"),
    DIAMONDS("Diamonds");

    companion object {
        /** The pattern that goes with a colour in [PlannerColors.categories]. */
        fun of(colour: String): TagPattern = entries[PlannerColors.categories.keys.indexOf(colour).coerceAtLeast(0) % entries.size]
    }
}

/** What a meal's date is drawn with when it has a tag's colour. [pattern] is null unless colour can't be relied on. */
data class TagStrip(val fill: Color, val ink: Color, val text: Color, val pattern: TagPattern?)

/** The most of a tag's colour there is in the strip on a light card, on a dark one, and behind a pattern. */
private const val ON_LIGHT = .6f
private const val ON_DARK = .4f
private const val PATTERNED = .45f

/**
 * The strip for a tag's [colour], as a tint of the card in this theme. It gets paler if it has to for the date to read
 * on it: at 7:1 with [wcag] on, and 4.5:1 otherwise.
 */
fun ColorScheme.tagStrip(colour: String, wcag: Boolean): TagStrip {
    val hue = PlannerColors.categories[colour] ?: PlannerColors.categories.values.first()
    val dark = listCard.needsLightText()
    val target = if (wcag) WCAG_TEXT_RATIO else TEXT_RATIO
    val most = minOf(if (dark) ON_DARK else ON_LIGHT, if (wcag) PATTERNED else 1f)
    val fill = (10 downTo 0).map { lerp(listCard, hue, most * it / 10) }
        .firstOrNull { it.needsLightText() == dark && contrastRatio(onSurface, it) >= target } ?: listCard
    return TagStrip(
        fill,
        ink = hue.adjustedForContrast(fill, BAR_RATIO, darken = !dark),
        text = onSurface.adjustedForContrast(fill, target, darken = !dark),
        pattern = if (wcag) TagPattern.of(colour) else null,
    )
}

/**
 * The dot for a meal's length. From green to red in even steps of lightness, so they're still in order in black and
 * white. The same in every theme, with an outline in the colour of the words beside it.
 */
val CookingTime.dot: Color
    get() = when (this) {
        CookingTime.UNDER_15 -> Color(0xFFB6F9AF)
        CookingTime.UNDER_30 -> Color(0xFFD9AE02)
        CookingTime.UNDER_HOUR -> Color(0xFFCF6200)
        CookingTime.UNDER_2_HOURS -> Color(0xFFA90010)
        CookingTime.LONGER -> Color(0xFF58000C)
    }
