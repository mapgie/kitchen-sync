package com.mapgie.kitchensync.ui.screens.cook

import com.mapgie.kitchensync.decisions.Decision
import com.mapgie.kitchensync.decisions.ProtectsDecisions
import com.mapgie.kitchensync.engine.BarKind
import com.mapgie.kitchensync.engine.BarSpan
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** The names above the timeline's bars, with "WCAG accessible colours" on. */
class BarLabelsTest {

    @get:Rule val decisions = ProtectsDecisions()

    @Test
    @Decision("With \"WCAG accessible colours\" on, nothing is told apart by colour alone.")
    fun `every kind of section has a name and a short name no other kind has`() {
        assertEquals(BarKind.entries.size, BarKind.entries.map { it.title }.toSet().size)
        assertEquals(BarKind.entries.size, BarKind.entries.map { it.shortTitle }.toSet().size)
        BarKind.entries.forEach { assertTrue(it.name, it.title.startsWith(it.shortTitle)) }
    }

    @Test
    fun `a name sits in the middle of its section`() {
        assertEquals(LabelRow(listOf(40f), fits = true), placeLabels(listOf(BarSpan(20f, 100f)), listOf(40f), 200f, 5f))
    }

    @Test
    fun `names of short sections side by side move apart instead of overlapping`() {
        val row = placeLabels(listOf(BarSpan(100f, 104f), BarSpan(104f, 144f)), listOf(24f, 38f), 200f, 5f)
        assertTrue(row.fits)
        assertTrue(row.lefts[0] + 24f + 5f <= row.lefts[1])
    }

    @Test
    fun `a name never runs off either end of the chart`() {
        val row = placeLabels(listOf(BarSpan(0f, 6f), BarSpan(194f, 200f)), listOf(40f, 40f), 200f, 5f)
        assertEquals(LabelRow(listOf(0f, 160f), fits = true), row)
    }

    @Test
    fun `names that would be pushed away from their sections don't fit`() {
        val crowded = listOf(BarSpan(180f, 184f), BarSpan(184f, 188f), BarSpan(188f, 200f))
        assertFalse(placeLabels(crowded, listOf(40f, 40f, 40f), 200f, 5f).fits)
        assertFalse(placeLabels(crowded, listOf(90f, 90f, 90f), 200f, 5f).fits)
    }

    @Test
    fun `only the names without room are shortened`() {
        val sections = listOf(BarSpan(0f, 100f), BarSpan(158f, 185f), BarSpan(190f, 200f))
        assertEquals(emptySet<Int>(), labelsToShorten(sections.take(1), listOf(40f), listOf(10f), 200f, 5f))
        val shortened = labelsToShorten(sections, listOf(40f, 30f, 40f), listOf(10f, 10f, 10f), 200f, 5f)
        assertEquals(setOf(2), shortened)
    }
}
