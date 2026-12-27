package com.mapgie.kitchensync.ui

import com.mapgie.kitchensync.data.model.AltTemp
import com.mapgie.kitchensync.data.model.Category
import com.mapgie.kitchensync.data.model.CookMethod
import com.mapgie.kitchensync.data.model.CookStep
import com.mapgie.kitchensync.data.model.Food
import com.mapgie.kitchensync.data.model.Kitchen
import com.mapgie.kitchensync.data.model.Meal
import com.mapgie.kitchensync.data.model.MealItem
import com.mapgie.kitchensync.data.model.MethodKind
import com.mapgie.kitchensync.data.model.Oven
import com.mapgie.kitchensync.data.model.PlannerSettings
import com.mapgie.kitchensync.data.model.PrepStep
import com.mapgie.kitchensync.engine.planMeal
import com.mapgie.kitchensync.ui.planner.Course
import com.mapgie.kitchensync.ui.planner.courseOf
import com.mapgie.kitchensync.ui.planner.foodProblem
import com.mapgie.kitchensync.ui.planner.minutesText
import com.mapgie.kitchensync.ui.planner.nextMeal
import com.mapgie.kitchensync.ui.planner.sizeText
import com.mapgie.kitchensync.ui.planner.stageLines
import com.mapgie.kitchensync.ui.planner.tagFrom
import com.mapgie.kitchensync.ui.planner.tidied
import com.mapgie.kitchensync.ui.screens.cook.progress
import com.mapgie.kitchensync.ui.screens.settings.withoutOven
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate

class PlannerTextTest {
    private val today = LocalDate.of(2026, 1, 3)
    private val settings = PlannerSettings(
        methods = listOf(CookMethod("oven", "Oven", MethodKind.OVEN), CookMethod("hob", "Hob", MethodKind.HOB)),
    )
    private val pie = Food("pie", "Pie", cook = listOf(CookStep("oven", 30.0, temp = "180")))
    private val dinner = Meal("dinner", "Dinner", "2026-01-03", "18:00", items = listOf(MealItem("pie")))

    private fun meal(id: String, date: String) = Meal(id, id, date, "18:00")

    @Test
    fun `minutes and sizes read naturally`() {
        assertEquals("7 min 30", minutesText(7.5))
        assertEquals("20 min", minutesText(20.0))
        assertEquals("For 4 people over 2 days, to Sun 4 Jan", sizeText(dinner.copy(people = 4, days = 2), Kitchen(), today))
        assertEquals("Oven 180°C fan 30 min", stageLines(pie, settings).single().text)
    }

    @Test
    fun `cook opens on the next meal, or the latest one`() {
        val newestFirst = listOf(meal("later", "2026-01-09"), meal("soon", "2026-01-04"), meal("past", "2026-01-01"))
        assertEquals("soon", nextMeal(newestFirst, today)?.id)
        assertEquals("past", nextMeal(newestFirst.takeLast(1), today)?.id)
        assertNull(nextMeal(emptyList(), today))
    }

    @Test
    fun `progress follows the clock and skips what is ticked`() {
        val plan = planMeal(dinner, mapOf("pie" to pie), settings)
        val first = plan.jobs[0]
        val second = plan.jobs[1]
        val start = today.atTime(18, 0).minusMinutes(first.before.toLong())

        assertEquals("First job: ${first.title}", progress(plan, dinner, start.minusHours(2)).text)
        assertEquals("Now: ${first.title}", progress(plan, dinner, start).text)
        val ticked = dinner.copy(ticks = first.keys.associateWith { true })
        assertEquals("Next, in ${first.before - second.before} min: ${second.title}", progress(plan, ticked, start).text)
        assertEquals("Serving time was 18:00.", progress(plan, dinner, today.atTime(21, 0)).text)
    }

    @Test
    fun `a food needs a name, minutes and an oven temperature`() {
        assertNull(foodProblem(pie, settings))
        assertEquals("Give it a name first.", foodProblem(pie.copy(name = " "), settings))
        assertEquals("Add the minutes for the oven step.", foodProblem(pie.copy(cook = listOf(CookStep("oven", 0.0, temp = "180"))), settings))
        assertEquals("Add a temperature for the oven step.", foodProblem(pie.copy(cook = listOf(CookStep("oven", 30.0))), settings))
    }

    @Test
    fun `rows left empty are dropped when a food is saved`() {
        val messy = pie.copy(
            name = " Pie ",
            prep = listOf(PrepStep("", 5.0)),
            cook = pie.cook.map { it.copy(also = listOf(AltTemp(0.0, 0.0), AltTemp(200.0, 25.0))) } + CookStep("", 0.0),
        )
        assertEquals(pie.copy(cook = pie.cook.map { it.copy(also = listOf(AltTemp(200.0, 25.0))) }), tidied(messy))
    }

    @Test
    fun `removing an oven keeps the grill in the right one`() {
        val kitchen = Kitchen(ovens = listOf(Oven("Top"), Oven("Main")), grillInOven = 1)
        assertEquals(0, kitchen.withoutOven(0).grillInOven)
        assertNull(kitchen.withoutOven(1).grillInOven)
    }

    @Test
    fun `tags and older categories are tidied`() {
        assertEquals("quick tea", tagFrom("#Quick   Tea"))
        assertEquals(Course.MAIN, courseOf(Category("m", "Meat", raw = true)))
        assertEquals(Course.EXTRA, courseOf(Category("s", "Sauces and gravy")))
        assertEquals(Course.SIDE, courseOf(null))
    }
}
