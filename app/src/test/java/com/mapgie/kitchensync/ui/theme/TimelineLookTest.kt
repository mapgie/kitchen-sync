package com.mapgie.kitchensync.ui.theme

import com.mapgie.kitchensync.data.preferences.AppPreferences
import com.mapgie.kitchensync.decisions.Decision
import com.mapgie.kitchensync.decisions.ProtectsDecisions
import com.mapgie.kitchensync.engine.BarKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** The colours and patterns someone picks for the timeline. */
class TimelineLookTest {

    @get:Rule val decisions = ProtectsDecisions()

    private val every = TimelineSlot.entries.toSet()

    @Test
    @Decision("Preheating, waiting and resting have patterns from the start. Other Timeline bars are plain until theirs is switched on.")
    fun `every bar starts in its usual colour, with patterns only before and after cooking`() {
        val look = AppPreferences().timelineLook()
        val patterned = BarKind.entries.filter { look.pattern(it, 0) != null }.toSet()
        assertEquals(setOf(BarKind.HEAT, BarKind.WAIT, BarKind.REST), patterned)
        TimelineSlot.entries.forEach { assertEquals(it.usualColour, look.colour(it)) }
    }

    @Test
    @Decision("Timeline patterns can be switched on together or one by one.")
    fun `patterns are switched on and off together or one by one`() {
        val names = every.map { it.name }.toSet()
        listOf(false, true).forEach { wcag ->
            val none = AppPreferences(wcagMode = wcag).withTimelinePatterns(names, false)
            assertEquals(emptySet<TimelineSlot>(), none.timelineLook().patterns)
            assertEquals(setOf(TimelineSlot.PREP), none.withTimelinePatterns(setOf("PREP"), true).timelineLook().patterns)
            val all = none.withTimelinePatterns(names, true)
            assertEquals(every, all.timelineLook().patterns)
            assertEquals(every - TimelineSlot.PREP, all.withTimelinePatterns(setOf("PREP"), false).timelineLook().patterns)
        }
    }

    @Test
    @Decision("With \"WCAG accessible colours\" on, nothing is told apart by colour alone.")
    fun `accessible colours start with every pattern on`() {
        assertEquals(every, AppPreferences(wcagMode = true).timelineLook().patterns)
    }

    @Test
    fun `one pattern can be turned off while accessible colours are on`() {
        val prefs = AppPreferences(wcagMode = true, timelinePatternsOff = setOf("HOB"))
        assertEquals(every - TimelineSlot.HOB, prefs.timelineLook().patterns)
    }

    @Test
    fun `turning accessible colours off goes back to the patterns picked before`() {
        val prefs = AppPreferences(wcagMode = true, timelinePatternsOn = setOf("PREP"), timelinePatternsOff = setOf("HOB"))
        assertEquals(setOf(TimelineSlot.PREP), prefs.copy(wcagMode = false).timelineLook().patterns)
    }

    @Test
    fun `saved names this version doesn't know are ignored`() {
        val prefs = AppPreferences(timelineColours = mapOf("HOB" to "TARTAN", "SMOKER" to "RED", "GRILL" to "RED"), timelinePatterns = mapOf("HOB" to "PAISLEY", "SMOKER" to "DOTS"), timelinePatternsOn = setOf("SMOKER"))
        assertEquals(TimelineLook(mapOf(TimelineSlot.GRILL to TimelineColour.RED)), prefs.timelineLook())
    }

    @Test
    @Decision("With \"WCAG accessible colours\" on, nothing is told apart by colour alone.")
    fun `every bar starts with a pattern no other bar has, and that includes each oven`() {
        assertEquals(TimelineSlot.entries.size, TimelineSlot.entries.map { it.usualPattern }.toSet().size)
    }

    @Test
    @Decision("Users pick the pattern of every Timeline bar, as well as its colour.")
    fun `any bar can have any pattern, and it's kept while its pattern is off`() {
        BarKind.entries.forEach { kind ->
            val slot = TimelineSlot.of(kind, 0)
            BarPattern.entries.forEach { pattern ->
                val prefs = AppPreferences(timelinePatterns = mapOf(slot.name to pattern.name))
                assertEquals(pattern, prefs.withTimelinePatterns(setOf(slot.name), true).timelineLook().pattern(kind, 0))
                val off = prefs.withTimelinePatterns(setOf(slot.name), false).timelineLook()
                assertEquals(null, off.pattern(kind, 0))
                assertEquals(pattern, off.patternOf(slot))
            }
        }
    }

    @Test
    fun `preheating never looks like its oven, whichever patterns they have`() {
        listOf(LightChartColors, DarkChartColors).forEach { chart ->
            BarPattern.entries.forEach { pattern ->
                val both = listOf(TimelineSlot.OVEN_1, TimelineSlot.PREHEATING)
                val look = TimelineLook(patterns = both.toSet(), chosenPatterns = both.associateWith { pattern })
                assertNotEquals(chart.fill(BarKind.OVEN, 0, look), chart.fill(BarKind.HEAT, 0, look))
                assertNotEquals(chart.ink(BarKind.OVEN, 0, look), chart.ink(BarKind.HEAT, 0, look))
            }
        }
    }

    @Test
    fun `no two bars start in the same colour`() {
        val usual = TimelineSlot.entries.mapNotNull { it.usualColour }
        assertEquals(usual.size, usual.toSet().size)
        assertTrue(TimelineLook().lookAlikes(TimelineSlot.entries).isEmpty())
    }

    @Test
    @Decision("Each oven has its own colour.")
    fun `five ovens each have their own colour, and none is another bar's`() {
        listOf(LightChartColors, DarkChartColors).forEach { chart ->
            val others = BarKind.entries.filter { it != BarKind.OVEN && it != BarKind.HEAT }.map { chart.bar(it, null) }
            val all = (0..4).map(chart::oven) + others
            assertEquals(all.size, all.toSet().size)
        }
    }

    @Test
    fun `plain preheating is a paler shade of its oven`() {
        val look = TimelineLook()
        (0..4).forEach { oven ->
            val heat = LightChartColors.fill(BarKind.HEAT, oven, look)
            assertNotEquals(LightChartColors.oven(oven), heat)
            assertTrue(contrastRatio(heat, LightChartColors.panel) < contrastRatio(LightChartColors.oven(oven), LightChartColors.panel))
        }
    }

    @Test
    fun `picking a colour changes that bar and nothing else`() {
        listOf(LightChartColors, DarkChartColors).forEach { chart ->
            val picked = chart.withLook(TimelineLook(mapOf(TimelineSlot.HOB to TimelineColour.RED)))
            assertEquals(chart.shown(TimelineColour.RED), picked.bar(BarKind.HOB, null))
            BarKind.entries.filter { it != BarKind.HOB }.forEach { assertEquals(it.name, chart.bar(it, 0), picked.bar(it, 0)) }
        }
    }

    @Test
    fun `preheating takes the colour picked for its oven`() {
        val picked = LightChartColors.withLook(TimelineLook(mapOf(TimelineSlot.OVEN_2 to TimelineColour.GOLD)))
        assertEquals(picked.bar(BarKind.OVEN, 1), picked.bar(BarKind.HEAT, 1))
        assertNotEquals(picked.bar(BarKind.OVEN, 0), picked.bar(BarKind.HEAT, 1))
    }

    @Test
    fun `bars in one colour look alike until one has a pattern`() {
        val look = TimelineLook(mapOf(TimelineSlot.HOB to TimelineColour.OLIVE))
        assertEquals(listOf(listOf(TimelineSlot.HOB, TimelineSlot.GRILL)), look.lookAlikes(TimelineSlot.entries))
        assertTrue(look.copy(patterns = setOf(TimelineSlot.HOB)).lookAlikes(TimelineSlot.entries).isEmpty())
    }

    @Test
    fun `bars look alike with the same colour and pattern, and share a pattern in different colours`() {
        val slots = listOf(TimelineSlot.HOB, TimelineSlot.GRILL, TimelineSlot.PREP)
        val dotted = TimelineLook(patterns = slots.toSet(), chosenPatterns = slots.associateWith { BarPattern.DOTS })
        assertTrue(dotted.lookAlikes(slots).isEmpty())
        assertEquals(listOf(slots), dotted.samePatterns(slots))
        val olive = dotted.copy(chosen = slots.associateWith { TimelineColour.OLIVE })
        assertEquals(listOf(slots), olive.lookAlikes(slots))
        assertTrue(olive.samePatterns(slots).isEmpty())
    }
}
