package com.mapgie.kitchensync.ui.screens

import com.mapgie.kitchensync.data.model.CookMethod
import com.mapgie.kitchensync.data.model.CookStep
import com.mapgie.kitchensync.data.model.Food
import com.mapgie.kitchensync.data.model.Meal
import com.mapgie.kitchensync.data.model.MealItem
import com.mapgie.kitchensync.data.model.MethodKind
import com.mapgie.kitchensync.data.model.PlannerSettings
import com.mapgie.kitchensync.data.model.PrepStep
import com.mapgie.kitchensync.engine.SERVE_KEY
import com.mapgie.kitchensync.engine.planMeal
import com.mapgie.kitchensync.ui.screens.meals.StepState
import com.mapgie.kitchensync.ui.screens.meals.viewedSteps
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MealStepsTest {
    private val settings = PlannerSettings(methods = listOf(CookMethod("hob", "Hob", MethodKind.HOB)))
    private val rice = Food("rice", "Rice", prep = listOf(PrepStep("Rinse", 2.0)), cook = listOf(CookStep("hob", 12.0)))
    private val meal = Meal("m", "Curry", "2026-01-03", "18:00", items = listOf(MealItem("rice")))

    private fun steps(meal: Meal) = viewedSteps(meal, planMeal(meal, mapOf("rice" to rice), settings))

    @Test
    fun `a viewed meal lists its prep, its steps in order and serving`() {
        val steps = steps(meal)
        assertEquals("Rice: rinse", steps.first().title)
        assertEquals(null, steps.first().time)
        assertEquals("Serve up" to "18:00", steps.last().run { title to time })
        val times = steps.mapNotNull { it.time }
        assertEquals(times.sorted(), times)
        assertTrue(steps.all { it.state == null })
    }

    @Test
    fun `a viewed meal says which steps were done and which were skipped`() {
        val prep = planMeal(meal, mapOf("rice" to rice), settings).before.single().key
        val steps = steps(meal.copy(skips = mapOf(prep to true), ticks = mapOf(SERVE_KEY to true)))
        assertEquals(StepState.SKIPPED, steps.first().state)
        assertEquals(StepState.DONE, steps.last().state)
    }
}
