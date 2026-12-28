package com.mapgie.kitchensync.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import com.mapgie.kitchensync.engine.BarKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The colour checker. It reads the real colour schemes, so a palette tweak that
 * makes something hard to read fails here rather than on a phone.
 *
 * With "WCAG accessible colours" on, every colour the screens draw text with
 * reads at 7:1 (AAA) on every ground it can sit on, in every built-in palette.
 * With it off, the standard palette and the cooking chart still read at 4.5:1 (AA).
 */
class WcagContrastTest {

    private companion object {
        const val AAA_TEXT = 7f
        const val AA_TEXT = 4.5f
        const val GRAPHICS = 3f
    }

    /** Every problem at once, so one run shows the whole list. */
    private class Report {
        private val problems = mutableListOf<String>()

        fun reads(what: String, colour: Color, on: Color, floor: Float) {
            val ratio = contrastRatio(colour, on)
            if (ratio < floor) problems += "$what is ${"%.2f".format(ratio)}:1, below $floor:1"
        }

        fun assertClean() = assertTrue(problems.joinToString("\n", prefix = "\n"), problems.isEmpty())
    }

    private fun check(block: Report.() -> Unit) = Report().apply(block).assertClean()

    private data class Case(val theme: AppTheme, val systemDark: Boolean) {
        val label = "${theme.name}${if (systemDark) " (phone in dark mode)" else ""}"
        val accessible: ColorScheme get() = colorSchemeFor(theme, systemDark, wcag = true)
    }

    private val cases = AppTheme.entries
        .filter { it != AppTheme.CUSTOM }
        .flatMap { listOf(Case(it, systemDark = false), Case(it, systemDark = true)) }

    private val charts = listOf("light chart" to LightChartColors, "dark chart" to DarkChartColors)

    private fun ColorScheme.textRoles() = listOf(
        "onBackground" to onBackground,
        "onSurface" to onSurface,
        "onSurfaceVariant" to onSurfaceVariant,
        "primary" to primary,
        "secondary" to secondary,
        "tertiary" to tertiary,
        "error" to error,
    )

    @Test
    fun `accessible colours keep every text colour at 7 to 1 on every ground`() = check {
        cases.forEach { case ->
            val scheme = case.accessible
            scheme.textRoles().forEach { (role, colour) ->
                scheme.grounds().forEach { (name, ground) -> reads("${case.label} $role on $name", colour, ground, AAA_TEXT) }
            }
        }
    }

    @Test
    fun `accessible colours keep text on coloured containers at 7 to 1`() = check {
        cases.forEach { case ->
            val s = case.accessible
            reads("${case.label} onPrimaryContainer", s.onPrimaryContainer, s.primaryContainer, AAA_TEXT)
            reads("${case.label} onSecondaryContainer", s.onSecondaryContainer, s.secondaryContainer, AAA_TEXT)
            reads("${case.label} onTertiaryContainer", s.onTertiaryContainer, s.tertiaryContainer, AAA_TEXT)
            reads("${case.label} onErrorContainer", s.onErrorContainer, s.errorContainer, AAA_TEXT)
        }
    }

    @Test
    fun `accessible colours keep button labels at 4 and a half to 1`() = check {
        cases.forEach { case ->
            val s = case.accessible
            reads("${case.label} onPrimary", s.onPrimary, s.primary, AA_TEXT)
            reads("${case.label} onSecondary", s.onSecondary, s.secondary, AA_TEXT)
            reads("${case.label} onTertiary", s.onTertiary, s.tertiary, AA_TEXT)
            reads("${case.label} onError", s.onError, s.error, AA_TEXT)
        }
    }

    @Test
    fun `accessible colours keep outlines at 4 and a half to 1 on every ground`() = check {
        cases.forEach { case ->
            val s = case.accessible
            s.grounds().forEach { (name, ground) -> reads("${case.label} outline on $name", s.outline, ground, AA_TEXT) }
        }
    }

    @Test
    fun `accessible colours keep the chart's text at 7 to 1`() = check {
        charts.forEach { (label, chart) ->
            val c = chart.withWcagContrast()
            listOf("deck" to c.deck, "panel" to c.panel).forEach { (name, ground) ->
                reads("$label onDeck on $name", c.onDeck, ground, AAA_TEXT)
                reads("$label accent on $name", c.accent, ground, AAA_TEXT)
            }
        }
    }

    @Test
    fun `the standard palette's text reads on the page and on cards`() = check {
        listOf(AppTheme.PEACH_LILAC, AppTheme.PEACH_LILAC_DARK).forEach { theme ->
            val s = colorSchemeFor(theme)
            s.textRoles().forEach { (role, colour) ->
                s.grounds().filter { (name, _) -> name != "surfaceVariant" }
                    .forEach { (name, ground) -> reads("$theme $role on $name", colour, ground, AA_TEXT) }
            }
        }
    }

    @Test
    fun `chart text reads on the chart`() = check {
        charts.forEach { (label, c) ->
            listOf("deck" to c.deck, "panel" to c.panel).forEach { (name, ground) ->
                reads("$label onDeck on $name", c.onDeck, ground, AA_TEXT)
                reads("$label accent on $name", c.accent, ground, AA_TEXT)
            }
        }
    }

    @Test
    fun `every chart bar stands out from its panel and carries readable labels`() = check {
        charts.forEach { (label, c) ->
            val bars = BarKind.entries.map { it.name to c.bar(it, oven = 0) } + (0..2).map { "oven $it" to c.oven(it) }
            bars.forEach { (name, colour) ->
                reads("$label $name on the panel", colour, c.panel, GRAPHICS)
                reads("$label text on $name", PlannerColors.onColour, colour, AA_TEXT)
            }
        }
    }

    @Test
    fun `text reads on every food category colour`() = check {
        PlannerColors.categories.forEach { (name, colour) -> reads("text on $name", PlannerColors.onColour, colour, AAA_TEXT) }
    }

    @Test
    fun `a colour that already reads well is left alone`() {
        assertEquals(Color.Black, Color.Black.adjustedForContrast(Color.White, AAA_TEXT, darken = true))
        assertEquals(Color.White, Color.White.adjustedForContrast(Color.Black, AAA_TEXT, darken = false))
        charts.forEach { (label, chart) -> assertEquals(label, chart.onDeck, chart.withWcagContrast().onDeck) }
    }

    @Test
    fun `lifting a colour changes how light it is, never its hue`() {
        val plum = LightChartColors.accent
        val lifted = LightChartColors.withWcagContrast().accent
        assertEquals(plum.toHsl()[0], lifted.toHsl()[0], 1f)
        assertTrue(lifted.toHsl()[2] < plum.toHsl()[2])
    }
}
