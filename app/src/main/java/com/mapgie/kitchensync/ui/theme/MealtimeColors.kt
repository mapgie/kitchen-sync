package com.mapgie.kitchensync.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import com.mapgie.kitchensync.data.model.MealLabel

/** The colour of a mealtime's icon, changed only where it would be hard to see in this theme. The icon's shape says the same thing. */
fun ColorScheme.mealtimeColour(label: MealLabel): Color {
    val dark = surface.needsLightText()
    val usual = when (label) {
        MealLabel.BREAKFAST -> Color(0xFFC2553A)
        MealLabel.LUNCH -> Color(0xFF9A6A00)
        MealLabel.DINNER -> Color(0xFF5560B5)
        MealLabel.SNACK -> Color(0xFF3F7F4A)
    }
    return usual.adjustedForContrast(worstGround(grounds().map { it.second }, dark), BAR_RATIO, darken = !dark)
}
