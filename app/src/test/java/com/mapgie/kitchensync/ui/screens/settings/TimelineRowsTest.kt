package com.mapgie.kitchensync.ui.screens.settings

import com.mapgie.kitchensync.ui.theme.BarPattern
import com.mapgie.kitchensync.ui.theme.TimelineColour
import com.mapgie.kitchensync.ui.theme.TimelineLook
import com.mapgie.kitchensync.ui.theme.TimelineSlot
import org.junit.Assert.assertEquals
import org.junit.Test

/** What the Timeline page in Settings lists. */
class TimelineRowsTest {

    @Test
    fun `each oven is listed by its own name, before everything else`() {
        assertEquals(listOf("Top oven", "Main oven", "Preheating", "Hob"), timelineRows(listOf("Top oven", "Main oven")).map { it.name }.take(4))
    }

    @Test
    fun `a sixth oven shares the first one's row`() {
        assertEquals(listOf("A and F", "B", "C", "D", "E"), timelineRows(listOf("A", "B", "C", "D", "E", "F")).map { it.name }.take(5))
    }

    @Test
    fun `bars that look the same are named`() {
        val look = TimelineLook(mapOf(TimelineSlot.HOB to TimelineColour.ORANGE, TimelineSlot.GRILL to TimelineColour.ORANGE))
        assertEquals("Oven, Hob and Grill look the same.", lookAlikeText(look, timelineRows(listOf("Oven")), beyondColour = false))
        assertEquals("", lookAlikeText(TimelineLook(), timelineRows(listOf("Oven")), beyondColour = false))
    }

    @Test
    fun `each of the bars that look the same says so on its own row`() {
        val rows = timelineRows(listOf("Oven"))
        val look = TimelineLook(mapOf(TimelineSlot.HOB to TimelineColour.OLIVE))
        val notes = rows.associate { it.name to lookAlikeNote(look, rows, it, beyondColour = false) }.filterValues { it != null }
        assertEquals(mapOf("Hob" to "Looks the same as Grill", "Grill" to "Looks the same as Hob"), notes)
    }

    @Test
    fun `sharing a pattern is only mentioned with accessible colours on`() {
        val rows = timelineRows(listOf("Oven"))
        val look = TimelineLook(patterns = TimelineSlot.entries.toSet(), chosenPatterns = mapOf(TimelineSlot.PREP to BarPattern.DOTS))
        val prep = rows.first { it.slot == TimelineSlot.PREP }
        assertEquals("Hob and Prep have the same pattern.", lookAlikeText(look, rows, beyondColour = true))
        assertEquals("Same pattern as Hob", lookAlikeNote(look, rows, prep, beyondColour = true))
        assertEquals("", lookAlikeText(look, rows, beyondColour = false))
        assertEquals(null, lookAlikeNote(look, rows, prep, beyondColour = false))
    }
}
