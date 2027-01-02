package com.mapgie.kitchensync.ui.planner

import com.mapgie.kitchensync.data.model.Meal
import com.mapgie.kitchensync.data.model.MealItem
import com.mapgie.kitchensync.data.model.OtherPart
import com.mapgie.kitchensync.data.model.PlannerJson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class LastCookedTest {
    private val today = LocalDate.of(2026, 6, 20)
    private val ticked = mapOf("pie-c0" to true)

    private fun meal(id: String, daysAgo: Long, ticks: Map<String, Boolean> = ticked, name: String = "Pie night") =
        Meal(id, name, today.minusDays(daysAgo).toString(), items = listOf(MealItem("pie"), MealItem("peas")), ticks = ticks)

    private fun last(vararg meals: Meal) = LastCooked(meals.toList(), today)

    @Test
    fun `a food was last cooked on the day of the newest meal it was cooked in`() {
        val last = last(meal("a", 30), meal("b", 4), meal("c", 9))
        assertEquals(today.minusDays(4), last.food("pie"))
        assertEquals("Ticking one food is enough for the whole meal", today.minusDays(4), last.food("peas"))
        assertNull(last.food("chips"))
    }

    @Test
    fun `a meal that was planned and never ticked doesn't count, and nor does a tick that was taken away`() {
        val last = last(meal("a", 30), meal("b", 4, emptyMap()), meal("c", 3, mapOf("pie-c0" to false)))
        assertEquals(today.minusDays(30), last.food("pie"))
        assertEquals(today.minusDays(30), last.meal(meal("new", -2)))
    }

    @Test
    fun `a meal nobody ticked counts once someone says they cooked it`() {
        assertEquals(today.minusDays(4), last(meal("b", 4, emptyMap()).copy(cooked = true)).food("peas"))
    }

    @Test
    fun `prep ticked for a meal that's still to come doesn't count yet`() {
        assertNull(last(meal("a", -1, mapOf("pie-p0" to true))).food("pie"))
    }

    @Test
    fun `a food whose steps were skipped wasn't cooked, unless some of it was`() {
        val skipped = meal("a", 2).copy(skips = mapOf("peas-c0" to true, "pie-f0" to true))
        assertNull(last(skipped).food("peas"))
        assertEquals(today.minusDays(2), last(skipped).food("pie"))
    }

    @Test
    fun `a food isn't confused with one whose id starts the same`() {
        val chips = Meal("a", "Chips", today.minusDays(1).toString(), items = listOf(MealItem("chips"), MealItem("chips-oven")), skips = mapOf("chips-oven-c0" to true), ticks = mapOf("chips-c0" to true))
        assertEquals(today.minusDays(1), last(chips).food("chips"))
        assertNull(last(chips).food("chips-oven"))
    }

    @Test
    fun `a meal goes by its name, and may be the last one itself`() {
        val first = meal("a", 20)
        val second = meal("b", 6, name = " pie Night")
        assertEquals(today.minusDays(6), last(first, second).meal(meal("c", -1)))
        assertEquals(today.minusDays(6), last(first, second).meal(first))
        assertEquals(today.minusDays(20), last(first).meal(first))
        assertNull(last(first).meal(meal("c", -1, name = "Curry")))
    }

    @Test
    fun `a postponed meal is cooked once, on the day it's finished`() {
        val first = meal("a", 3).copy(finishedIn = OtherPart("b", "", setOf("peas-c0")))
        val rest = meal("b", 2, emptyMap()).copy(startedIn = OtherPart("a", "", setOf("pie-c0")))
        assertEquals(today.minusDays(3), last(first, rest).food("pie"))
        assertNull("Left for the second day, which hasn't been cooked", last(first, rest).food("peas"))
        assertNull("Its first half isn't another time", last(first, rest).meal(rest))

        val finished = rest.copy(ticks = mapOf("peas-c0" to true))
        assertEquals(today.minusDays(2), last(first, finished).food("pie"))
        assertEquals(today.minusDays(2), last(first, finished).food("peas"))
        assertEquals(today.minusDays(2), last(first, finished).meal(meal("new", -1)))
        val without = first.copy(skips = mapOf("peas-c0" to true))
        assertNull("Skipped on the first day", last(without, finished.copy(ticks = mapOf("serve" to true))).food("peas"))
    }

    @Test
    fun `saying a meal was cooked is saved, and making it again starts afresh`() {
        val cooked = meal("a", 3, emptyMap()).copy(cooked = true)
        assertTrue(PlannerJson.meal(PlannerJson.toJson(cooked)).cooked)
        assertFalse("The form can't undo it", "cooked" in PlannerJson.planPatch(cooked))
        assertFalse(cooked.uncooked().wasCooked)
    }

    @Test
    fun `it says the date and how long ago that was`() {
        fun text(daysAgo: Long) = lastCookedText(today.minusDays(daysAgo), today)
        assertEquals("Last cooked today", text(0))
        assertEquals("Last cooked yesterday", text(1))
        assertEquals("Last cooked Mon 15 Jun, 5 days ago", text(5))
        assertEquals("Last cooked Sun 31 May, 3 weeks ago", text(20))
        assertEquals("Last cooked Fri 20 Mar, 3 months ago", text(92))
        assertEquals("Last cooked 20 Jun 2025", text(365))
    }
}
