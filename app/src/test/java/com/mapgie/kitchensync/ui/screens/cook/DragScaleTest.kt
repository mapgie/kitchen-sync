package com.mapgie.kitchensync.ui.screens.cook

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Steps due 40, 30, 30 and 10 minutes before serving, then serving itself. The one dragged is due at 35, second in the list. */
class DragScaleTest {
    private val still = listOf(100f to 40, 80f to 30, 120f to 30, 60f to 10, 60f to 0).map { (height, before) -> Still(height, before) }
    private val scale = DragScale(still, 1, 35, 10f)

    @Test
    fun `lifting a step doesn't change its time, even among steps at the same time`() {
        assertEquals(35, scale.timeAt(0f))
        assertEquals(30, DragScale(still, 2, 30, 10f).timeAt(0f))
        assertEquals(36, DragScale(still, 1, 36, 10f).timeAt(0f))
        assertEquals(50, DragScale(still, 0, 50, 10f).timeAt(0f))
        assertEquals(-3, DragScale(still, 5, -3, 10f).timeAt(0f))
        assertEquals(7, DragScale(emptyList(), 0, 7, 10f).timeAt(0f))
    }

    @Test
    fun `halfway down another step is that step's time, and the time slides between two`() {
        // The middles of the rows are at 50, 140, 240, 330 and 390, and the dragged step starts between the first two, at 95
        assertEquals(30, scale.timeAt(140f - 95))
        assertEquals(30, scale.timeAt(200f - 95))
        assertEquals(20, scale.timeAt(285f - 95))
        assertEquals(10, scale.timeAt(330f - 95))
        assertEquals(40, scale.timeAt(50f - 95))
    }

    @Test
    fun `it can go past serving and before the first step`() {
        assertEquals(-3, scale.timeAt(390f + 30 - 95))
        assertEquals(44, scale.timeAt(50f - 40 - 95))
    }

    @Test
    fun `dragging down is never sooner`() {
        val times = (-300..600).map { scale.timeAt(it.toFloat()) }
        assertTrue(times.zipWithNext().all { (a, b) -> a >= b })
    }
}
