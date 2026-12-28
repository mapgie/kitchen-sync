package com.mapgie.kitchensync.decisions

import com.mapgie.kitchensync.data.model.CookMethod
import com.mapgie.kitchensync.data.model.CookStep
import com.mapgie.kitchensync.data.model.Food
import com.mapgie.kitchensync.data.model.Meal
import com.mapgie.kitchensync.data.model.MealItem
import com.mapgie.kitchensync.data.model.MethodKind
import com.mapgie.kitchensync.data.model.PlannerSettings
import com.mapgie.kitchensync.data.model.PrepStep
import com.mapgie.kitchensync.data.planner.FakeDao
import com.mapgie.kitchensync.data.planner.PlannerRepository
import com.mapgie.kitchensync.engine.MealPlan
import com.mapgie.kitchensync.engine.SERVE_KEY
import com.mapgie.kitchensync.engine.planMeal
import com.mapgie.kitchensync.engine.startNow
import com.mapgie.kitchensync.ui.planner.mealSections
import com.mapgie.kitchensync.ui.planner.startNowText
import com.mapgie.kitchensync.ui.screens.cook.progress
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime

/** Potatoes and a pie, planned for 18:00 on Saturday 3 January. */
class StartNowTest {

    @get:Rule val decisions = ProtectsDecisions()

    private val settings = PlannerSettings(methods = listOf(CookMethod("oven", "Oven", MethodKind.OVEN)))
    private val potatoes = Food("potatoes", "Potatoes", cook = listOf(CookStep("oven", 60.0, temp = "200")))
    private val pie = Food("pie", "Pie", cook = listOf(CookStep("oven", 30.0, temp = "200")))
    private val peeled = potatoes.copy(prep = listOf(PrepStep("Peel", 15.0)))
    private val meal = Meal("m", "Dinner", "2026-01-03", "18:00", items = listOf(MealItem("potatoes"), MealItem("pie")))
    private val saturday = LocalDate.of(2026, 1, 3)
    private val noon = saturday.atTime(12, 7, 40)

    private fun foods(first: Food = potatoes) = listOf(first, pie).associateBy { it.id }
    private fun plan(meal: Meal, first: Food = potatoes) = planMeal(meal, foods(first), settings)
    private fun start(meal: Meal = this.meal, now: LocalDateTime = noon, first: Food = potatoes) = startNow(meal, foods(first), settings, now)

    /** When each step is, as a real date and time. */
    private fun times(meal: Meal, plan: MealPlan = plan(meal)) = plan.jobs.associate {
        it.keys to LocalDate.parse(meal.date).atStartOfDay().plusMinutes((plan.serve - it.before).toLong())
    }

    private fun cooking(vararg meals: Meal) = PlannerRepository(FakeDao()).also { repository ->
        runBlocking {
            repository.saveSettings(settings)
            foods().values.forEach { repository.saveFood(it) }
            meals.forEach { repository.addMeal(it) }
        }
    }

    @Test
    @Decision("Start now makes the first step this minute, and all the other times shift with it.")
    fun `starting now moves every step and serving by the same amount`() {
        val before = times(meal)
        val started = start()!!.meal
        val after = times(started)
        val shift = Duration.between(before.values.min(), after.values.min())

        assertEquals(saturday.atTime(12, 7), after.values.min())
        assertEquals(before.mapValues { it.value.plus(shift) }, after)
        assertEquals(saturday.atTime(18, 0).plus(shift), start()!!.serve)
        assertEquals("Now", progress(plan(started), started, noon).main?.label)
    }

    @Test
    fun `a meal planned for another day, or none, is moved to today`() {
        listOf("2026-01-10", "").forEach { date ->
            val start = start(meal.copy(date = date))!!
            assertEquals("2026-01-03", start.meal.date)
            assertEquals(false, start.again)
        }
    }

    @Test
    fun `prep to do first comes before the first timed step, unless it's ticked`() {
        assertEquals(saturday.atTime(12, 22), start(first = peeled)!!.firstStep)
        assertEquals(saturday.atTime(12, 22), times(start(first = peeled)!!.meal, plan(start(first = peeled)!!.meal, peeled)).values.min())
        val done = meal.copy(ticks = mapOf("potatoes-p0" to true))
        assertEquals(saturday.atTime(12, 7), start(done, first = peeled)!!.firstStep)
    }

    @Test
    fun `a skipped step takes no time, so the first one still to do is now`() {
        val heat = plan(meal).jobs.first()
        val skipped = start(meal.copy(skips = heat.keys.associateWith { true }))!!
        val next = plan(meal).jobs.filter { it.before < heat.before }.maxOf { it.before }
        assertEquals(noon.withSecond(0).plusMinutes(next.toLong()), skipped.serve)
        assertEquals("Now", progress(plan(skipped.meal), skipped.meal, noon).main?.label)

        val unpeeled = meal.copy(skips = mapOf("potatoes-p0" to true))
        assertEquals(0, start(unpeeled, first = peeled)!!.prep)
        // Cooking it another day starts with nothing skipped
        assertEquals(emptyMap<String, Boolean>(), start(unpeeled.copy(date = "2025-12-27"))!!.meal.skips)
    }

    @Test
    fun `starting late in the evening serves tomorrow, and says what to do now`() {
        val late = saturday.atTime(23, 30)
        val start = start(now = late)!!
        assertEquals("2026-01-04", start.meal.date)
        assertEquals("Now", progress(plan(start.meal), start.meal, late).main?.label)
        // The clock passes midnight and it carries on
        val pastMidnight = progress(plan(start.meal), start.meal, saturday.plusDays(1).atTime(0, 5))
        assertEquals(plan(start.meal).start - 35, pastMidnight.left)
    }

    @Test
    fun `a meal being cooked can't be started again`() {
        val first = plan(meal).jobs.first().keys
        assertNull(start(meal.copy(ticks = first.associateWith { true })))
        assertNull(start(meal.copy(log = first.associateWith { 16 * 60 })))
        assertNull(start(meal.copy(items = emptyList())))
    }

    @Test
    fun `starting a cooked meal makes a new one and leaves the old one as it was`() = runBlocking {
        val lastWeek = meal.copy(date = "2025-12-27", ticks = mapOf("potatoes-c0" to true), log = mapOf("potatoes-c0" to 1000), extra = 2)
        val servedToday = meal.copy(id = "lunch", ticks = mapOf(SERVE_KEY to true))
        listOf(lastWeek, servedToday).forEach { old ->
            val repository = cooking(old)
            val id = repository.startNow(old.id, noon)!!
            val meals = repository.data.first().meals.associateBy { it.id }

            assertNotEquals(old.id, id)
            assertEquals(old, meals[old.id])
            assertEquals(start()!!.meal.copy(id = id), meals[id])
        }
    }

    @Test
    fun `a started meal is listed under today, and a past one stays with the past meals too`() = runBlocking {
        val planned = meal.copy(id = "planned", date = "2026-01-10")
        val old = meal.copy(id = "old", date = "2025-12-27")
        val repository = cooking(planned, old)
        val ids = listOf("planned", "old").map { repository.startNow(it, noon)!! }
        val sections = mealSections(repository.data.first().meals, saturday)

        assertEquals(ids.toSet(), sections.today.map { it.id }.toSet())
        assertEquals(emptyList<Meal>(), sections.upcoming)
        assertEquals(listOf(old), sections.past)
    }

    @Test
    fun `starting a planned meal keeps it as the same meal`() = runBlocking {
        val repository = cooking(meal)
        assertEquals("m", repository.startNow("m", noon))
        assertEquals(listOf(start()!!.meal), repository.data.first().meals)
    }

    @Test
    fun `it says when dinner will be before anything changes`() {
        val planned = start()!!
        val serve = planned.meal.serve
        assertEquals("The first step will be now, at 12:07. Ready to serve at $serve.", startNowText(planned, saturday))
        assertEquals(
            "About 15 minutes of prep first, then the first step at 12:22. Ready to serve at ${start(first = peeled)!!.meal.serve}.",
            startNowText(start(first = peeled)!!, saturday),
        )
        val late = start(meal.copy(date = "2025-12-27"), saturday.atTime(23, 30))!!
        assertEquals(
            "The first step will be now, at 23:30. Ready to serve at ${late.meal.serve} tomorrow. The last time you cooked this stays in your meals.",
            startNowText(late, saturday),
        )
    }
}
