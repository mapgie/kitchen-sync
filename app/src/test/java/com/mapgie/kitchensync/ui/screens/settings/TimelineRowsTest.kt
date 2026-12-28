package com.mapgie.kitchensync.ui.screens.settings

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
        assertEquals("Oven, Hob and Grill look the same.", lookAlikeText(look, timelineRows(listOf("Oven"))))
        assertEquals("", lookAlikeText(TimelineLook(), timelineRows(listOf("Oven"))))
    }
}
