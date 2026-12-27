package com.mapgie.kitchensync.ui.theme

import androidx.compose.ui.graphics.Color
import com.mapgie.kitchensync.engine.BarKind

/**
 * Colours that mean something in the plan, taken from the web planner. They stay
 * the same in every theme, and always sit beside a name, never on their own.
 */
object PlannerColors {
    /** The chart's own dark background, which every bar colour is readable on. */
    val deck = Color(0xFF4A0B22)
    val onDeck = Color.White
    val onDeckSoft = Color(0xFFFFDBE5)
    val accent = Color(0xFFF6BD3B)

    /** Text on any of the bar or category colours. */
    val onColour = Color(0xFF2A0C19)

    private val ovens = listOf(Color(0xFFF6BD3B), Color(0xFF7CC9E8), Color(0xFF8FDCC0))

    fun oven(index: Int): Color = ovens[index % ovens.size]

    fun bar(kind: BarKind, oven: Int?): Color = when (kind) {
        BarKind.OVEN, BarKind.HEAT -> oven(oven ?: 0)
        BarKind.HOB -> Color(0xFFFF7D55)
        BarKind.GRILL -> Color(0xFFB9E37C)
        BarKind.MICROWAVE -> Color(0xFFF3A6CF)
        BarKind.OTHER -> Color.White
        BarKind.WAIT -> Color(0xFFB9A0EA)
        BarKind.REST -> Color(0xFF9C7F8A)
        BarKind.PREP -> Color(0xFFE8C9A0)
    }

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
