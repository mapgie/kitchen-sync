package com.mapgie.kitchensync.decisions

import com.mapgie.kitchensync.engine.BarKind
import com.mapgie.kitchensync.ui.theme.AppTheme
import com.mapgie.kitchensync.ui.theme.chartColorsFor
import com.mapgie.kitchensync.ui.theme.colorSchemeFor
import com.mapgie.kitchensync.ui.theme.toHsl
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import kotlin.math.abs

class OvenColoursTest {

    @get:Rule val decisions = ProtectsDecisions()

    @Test
    @Decision("Each oven has its own colour.")
    fun `the first three ovens look different from each other in every theme`() {
        AppTheme.entries.filter { it != AppTheme.CUSTOM }.forEach { theme ->
            val chart = chartColorsFor(theme, colorSchemeFor(theme))
            val hues = (0..2).map { chart.bar(BarKind.OVEN, it).toHsl()[0] }
            for (a in 0..2) for (b in 0 until a) {
                val apart = abs(hues[a] - hues[b]).let { minOf(it, 360 - it) }
                assertTrue("$theme: ovens ${b + 1} and ${a + 1} are only $apart degrees of hue apart", apart >= 40)
            }
        }
    }
}
