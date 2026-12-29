package com.mapgie.kitchensync.engine

import com.mapgie.kitchensync.data.model.Food
import com.mapgie.kitchensync.data.model.Kitchen
import com.mapgie.kitchensync.data.model.Meal
import com.mapgie.kitchensync.data.model.People
import com.mapgie.kitchensync.decisions.Decision
import com.mapgie.kitchensync.decisions.ProtectsDecisions
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

/** How much of a pack to use for the people at a meal. */
class PortionTest {
    @get:Rule
    val decisions = ProtectsDecisions()

    private val forEight = Food("peas", "Peas", feeds = 8.0)

    private fun use(people: People?, household: People? = null, food: Food = forEight) =
        portion(food, Meal("m", "Dinner", people = people), Kitchen(people = household))?.text

    @Test
    @Decision("No maths for children: the app doesn't give them a smaller share.")
    fun `a child counts the same as an adult`() {
        assertEquals("all of the pack", use(People(5, 3)))
        assertEquals("half the pack", use(People(children = 4)))
        assertEquals(use(People(adults = 6)), use(People(2, 4)))
    }

    @Test
    fun `a meal uses the household size until it has its own number of people`() {
        assertEquals("three quarters of the pack", use(null, household = People(4, 2)))
        assertEquals("a quarter of the pack", use(People(adults = 2), household = People(4, 2)))
        assertEquals("all of the pack", use(null))
    }

    @Test
    fun `a pack that doesn't say how many it feeds is for the household`() {
        assertEquals("half the pack", use(null, People(4, 2), Food("pie", "Pie", lasts = 2.0)))
    }
}
