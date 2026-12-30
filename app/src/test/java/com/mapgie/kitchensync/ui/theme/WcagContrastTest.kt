package com.mapgie.kitchensync.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import com.mapgie.kitchensync.data.model.MealLabel
import com.mapgie.kitchensync.data.preferences.AppPreferences
import com.mapgie.kitchensync.decisions.Decision
import com.mapgie.kitchensync.decisions.ProtectsDecisions
import com.mapgie.kitchensync.engine.BarKind
import com.mapgie.kitchensync.ui.planner.CookingTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/**
 * The colour checker. It reads the real colour schemes, so a palette tweak that
 * makes something hard to read fails here rather than on a phone.
 *
 * With "WCAG accessible colours" on, every colour the screens draw text with
 * reads at 7:1 (AAA) on every ground it can sit on, in every built-in palette.
 * With it off, the standard palette still reads at 4.5:1 (AA), and so do the cooking
 * chart and the band across the top of each screen in every palette.
 */
class WcagContrastTest {

    @get:Rule val decisions = ProtectsDecisions()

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

    private val baseCharts = listOf("light chart" to LightChartColors, "dark chart" to DarkChartColors)

    private fun charts(wcag: Boolean) = cases.map { case ->
        "${case.label} chart" to chartColorsFor(case.theme, colorSchemeFor(case.theme, case.systemDark, wcag))
    }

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
    @Decision("Everything meets WCAG with \"WCAG accessible colours\" on, custom themes included. Other themes needn't.")
    fun `accessible colours keep every text colour at 7 to 1 on every ground`() = check {
        cases.forEach { case ->
            val scheme = case.accessible
            scheme.textRoles().forEach { (role, colour) ->
                scheme.grounds().forEach { (name, ground) -> reads("${case.label} $role on $name", colour, ground, AAA_TEXT) }
            }
        }
    }

    @Test
    @Decision("Everything meets WCAG with \"WCAG accessible colours\" on, custom themes included. Other themes needn't.")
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
    @Decision("Everything meets WCAG with \"WCAG accessible colours\" on, custom themes included. Other themes needn't.")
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
    @Decision("Everything meets WCAG with \"WCAG accessible colours\" on, custom themes included. Other themes needn't.")
    fun `accessible colours keep outlines at 4 and a half to 1 on every ground`() = check {
        cases.forEach { case ->
            val s = case.accessible
            s.grounds().forEach { (name, ground) -> reads("${case.label} outline on $name", s.outline, ground, AA_TEXT) }
        }
    }

    @Test
    @Decision("Everything meets WCAG with \"WCAG accessible colours\" on, custom themes included. Other themes needn't.")
    fun `accessible colours keep the chart's text at 7 to 1`() = check {
        charts(wcag = true).forEach { (label, chart) ->
            val c = chart.withWcagContrast()
            listOf("deck" to c.deck, "panel" to c.panel).forEach { (name, ground) ->
                reads("$label onDeck on $name", c.onDeck, ground, AAA_TEXT)
                reads("$label accent on $name", c.accent, ground, AAA_TEXT)
            }
        }
    }

    @Test
    fun `the star panel can be read in every theme, and its stars stand out`() = check {
        for (wcag in listOf(false, true)) cases.forEach { case ->
            val s = colorSchemeFor(case.theme, case.systemDark, wcag)
            val label = "${case.label}${if (wcag) ", accessible" else ""}"
            reads("$label text on the star panel", s.onSecondaryContainer, s.secondaryContainer, if (wcag) AAA_TEXT else AA_TEXT)
            reads("$label stars on the star panel", s.primary, s.secondaryContainer, GRAPHICS)
            reads("$label problem with a photo", s.onErrorContainer, s.errorContainer, if (wcag) AAA_TEXT else AA_TEXT)
        }
        val picks = listOf(0xFF000000, 0xFFFFFFFF, 0xFF808080, 0xFFFF1493, 0xFF00FF22, 0xFF0018F0, 0xFFFFD580).map { it.toInt() }
        for (isDark in listOf(false, true)) for (pick in picks) {
            val s = accessibleCustomColorScheme({ buildCustomColorScheme(0f, 120f, 240f, pick, pick, pick, it, isDark) }, 0)
            reads("custom ${if (isDark) "dark" else "light"} %08X stars on the star panel".format(pick), s.primary, s.secondaryContainer, GRAPHICS)
        }
    }

    @Test
    @Decision("Everything meets WCAG with \"WCAG accessible colours\" on, custom themes included. Other themes needn't.")
    fun `accessible colours work on custom themes too, whatever colours were picked`() = check {
        val picks = listOf(0xFF000000, 0xFFFFFFFF, 0xFF808080, 0xFFFF1493, 0xFF00FF22, 0xFF0018F0, 0xFFFFD580).map { it.toInt() }
        val backgrounds = picks + listOf(0, 0xFFB06040.toInt(), 0xFF5A7A5A.toInt(), 0xFFA0A0A0.toInt())
        for (isDark in listOf(false, true)) for (background in backgrounds) for (pick in picks) {
            val label = "custom %s, background %08X, colour %08X".format(if (isDark) "dark" else "light", background, pick)
            val s = accessibleCustomColorScheme({ buildCustomColorScheme(0f, 120f, 240f, pick, pick, pick, it, isDark) }, background)
            s.textRoles().forEach { (role, colour) ->
                s.grounds().forEach { (name, ground) -> reads("$label $role on $name", colour, ground, AAA_TEXT) }
            }
            reads("$label onPrimary", s.onPrimary, s.primary, AA_TEXT)
            reads("$label onError", s.onError, s.error, AA_TEXT)
            reads("$label onPrimaryContainer", s.onPrimaryContainer, s.primaryContainer, AAA_TEXT)
            reads("$label onSecondaryContainer", s.onSecondaryContainer, s.secondaryContainer, AAA_TEXT)
            val c = chartColorsFor(AppTheme.CUSTOM, s).withWcagContrast()
            listOf("deck" to c.deck, "panel" to c.panel).forEach { (name, ground) ->
                reads("$label chart text on $name", c.onDeck, ground, AAA_TEXT)
                reads("$label accent on $name", c.accent, ground, AAA_TEXT)
            }
            TimelineColour.entries.forEach { reads("$label ${it.title} bar", c.shown(it), c.panel, GRAPHICS) }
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
        charts(wcag = false).forEach { (label, c) ->
            listOf("deck" to c.deck, "panel" to c.panel).forEach { (name, ground) ->
                reads("$label onDeck on $name", c.onDeck, ground, AA_TEXT)
                reads("$label accent on $name", c.accent, ground, AA_TEXT)
            }
        }
    }

    @Test
    fun `every chart bar stands out from its panel and carries readable labels`() = check {
        charts(wcag = false).forEach { (label, c) ->
            val bars = BarKind.entries.map { it.name to c.bar(it, oven = 0) } + (0..4).map { "oven $it" to c.oven(it) }
            bars.forEach { (name, colour) ->
                reads("$label $name on the panel", colour, c.panel, GRAPHICS)
                reads("$label text on $name", PlannerColors.on(colour), colour, AA_TEXT)
            }
        }
    }

    @Test
    @Decision("Everything meets WCAG with \"WCAG accessible colours\" on, custom themes included. Other themes needn't.")
    fun `accessible colours keep every bar at 3 to 1, even with its pattern off`() = check {
        val names = TimelineSlot.entries.map { it.name }.toSet()
        val plain = AppPreferences(wcagMode = true).withTimelinePatterns(names, false).timelineLook()
        charts(wcag = true).forEach { (label, chart) ->
            val c = chart.withWcagContrast()
            BarKind.entries.forEach { kind ->
                (0..4).forEach { oven -> reads("$label $kind $oven on the panel", c.fill(kind, oven, plain), c.panel, GRAPHICS) }
            }
            TimelineColour.entries.forEach { reads("$label ${it.title} on the panel", c.shown(it), c.panel, GRAPHICS) }
        }
    }

    @Test
    @Decision("Everything meets WCAG with \"WCAG accessible colours\" on, custom themes included. Other themes needn't.")
    fun `accessible colours keep preheating's stripes at 3 to 1 on their tint and on the panel, in any colour`() = check {
        val custom = listOf(0xFF000000, 0xFFFFFFFF, 0xFF808080, 0xFFB06040, 0xFFFFD580).map { it.toInt() }.flatMap { ground ->
            listOf(false, true).map { dark ->
                val scheme = accessibleCustomColorScheme({ buildCustomColorScheme(0f, 120f, 240f, 0, 0, 0, it, dark) }, ground)
                "custom %08X".format(ground) to chartColorsFor(AppTheme.CUSTOM, scheme)
            }
        }
        (charts(wcag = true) + custom).forEach { (label, chart) ->
            TimelineColour.entries.forEach { colour ->
                val look = AppPreferences(wcagMode = true, timelineColours = mapOf("OVEN_1" to colour.name)).timelineLook()
                val c = chart.withWcagContrast().withLook(look)
                val stripes = c.ink(BarKind.HEAT, 0, look)
                reads("$label ${colour.title} stripes on their tint", stripes, c.fill(BarKind.HEAT, 0, look), GRAPHICS)
                reads("$label ${colour.title} stripes on the panel", stripes, c.panel, GRAPHICS)
            }
        }
    }

    @Test
    fun `every colour a bar can be given stands out from its panel`() = check {
        charts(wcag = false).forEach { (label, c) ->
            TimelineColour.entries.forEach { reads("$label ${it.title} on the panel", c.shown(it), c.panel, GRAPHICS) }
        }
    }

    @Test
    fun `mealtime icons stand out on every ground in every theme, custom ones included`() = check {
        val custom = listOf(0xFF000000, 0xFFFFFFFF, 0xFF808080, 0xFFB06040).map { it.toInt() }.map { ground ->
            "custom %08X".format(ground) to accessibleCustomColorScheme({ buildCustomColorScheme(0f, 120f, 240f, 0, 0, 0, it, false) }, ground)
        }
        val built = listOf(false, true).flatMap { wcag -> cases.map { it.label to colorSchemeFor(it.theme, it.systemDark, wcag) } }
        (built + custom).forEach { (label, scheme) ->
            MealLabel.entries.forEach { meal ->
                scheme.grounds().forEach { (name, ground) -> reads("$label ${meal.title} on $name", scheme.mealtimeColour(meal), ground, GRAPHICS) }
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
        baseCharts.forEach { (label, chart) -> assertEquals(label, chart.onDeck, chart.withWcagContrast().onDeck) }
    }

    @Test
    fun `lifting a colour changes how light it is, never its hue`() {
        val plum = LightChartColors.accent
        val lifted = LightChartColors.withWcagContrast().accent
        assertEquals(plum.toHsl()[0], lifted.toHsl()[0], 1f)
        assertTrue(lifted.toHsl()[2] < plum.toHsl()[2])
    }

    @Test
    fun `an oven keeps its colour in every palette`() {
        charts(wcag = false).forEach { (label, chart) ->
            val base = if (chart.deck.toHsl()[2] < .5f) DarkChartColors else LightChartColors
            (0..4).forEach { oven -> assertEquals("$label oven $oven", base.oven(oven).toHsl()[0], chart.oven(oven).toHsl()[0], 2f) }
        }
    }

    @Test
    fun `cards and the tab bar take their colour from the palette, not from Material's own`() {
        cases.forEach { case ->
            val s = colorSchemeFor(case.theme, case.systemDark)
            assertTrue(case.label, s.surfaceContainer != lightColorScheme().surfaceContainer)
            assertTrue(case.label, s.surfaceContainer != darkColorScheme().surfaceContainer)
        }
    }

    /** Every built-in palette, and custom ones whose page is any lightness. */
    private fun schemes(wcag: Boolean) = cases.map { it.label to colorSchemeFor(it.theme, it.systemDark, wcag) } +
        listOf(0xFF000000, 0xFFFFFFFF, 0xFF808080, 0xFFB06040, 0xFFFFD580).map { it.toInt() }.flatMap { ground ->
            listOf(false, true).map { dark ->
                val build = { page: Int -> buildCustomColorScheme(0f, 120f, 240f, 0, 0, 0, page, dark) }
                "custom %08X".format(ground) to if (wcag) accessibleCustomColorScheme(build, ground) else build(ground)
            }
        }

    @Test
    @Decision("Everything meets WCAG with \"WCAG accessible colours\" on, custom themes included. Other themes needn't.")
    fun `accessible colours keep a meal's date at 7 to 1 on every tag colour, and its pattern at 3 to 1`() = check {
        schemes(wcag = true).forEach { (label, scheme) ->
            PlannerColors.categories.keys.forEach { colour ->
                val strip = scheme.tagStrip(colour, wcag = true)
                assertEquals(TagPattern.of(colour), strip.pattern)
                reads("$label date on $colour", strip.text, strip.fill, AAA_TEXT)
                reads("$label pattern on $colour", strip.ink, strip.fill, GRAPHICS)
            }
        }
    }

    @Test
    fun `a meal's date reads on every tag colour in every palette`() = check {
        cases.forEach { case ->
            val scheme = colorSchemeFor(case.theme, case.systemDark)
            PlannerColors.categories.keys.forEach { colour ->
                val strip = scheme.tagStrip(colour, wcag = false)
                assertEquals(null, strip.pattern)
                reads("${case.label} date on $colour", strip.text, strip.fill, AA_TEXT)
            }
        }
    }

    @Test
    @Decision("The cooking time dots run from green to red, and still work in black and white.")
    fun `each longer cooking time is darker than the last by about the same amount`() {
        fun lightness(colour: Color) = 116 * Math.cbrt(colour.luminance().toDouble()) - 16
        val steps = CookingTime.entries.map { lightness(it.dot) }.zipWithNext { a, b -> a - b }
        steps.forEach { assertEquals(19.0, it, 1.5) }
        assertTrue(CookingTime.UNDER_15.dot.toHsl()[0] in 90f..150f)
        assertTrue(CookingTime.LONGER.dot.toHsl()[0].let { it < 20f || it > 340f })
    }
}
