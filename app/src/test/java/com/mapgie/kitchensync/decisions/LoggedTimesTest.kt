package com.mapgie.kitchensync.decisions

import com.mapgie.kitchensync.data.model.Appliance
import com.mapgie.kitchensync.data.model.CookMethod
import com.mapgie.kitchensync.data.model.CookStep
import com.mapgie.kitchensync.data.model.Food
import com.mapgie.kitchensync.data.model.Kitchen
import com.mapgie.kitchensync.data.model.Meal
import com.mapgie.kitchensync.data.model.MealItem
import com.mapgie.kitchensync.data.model.MethodKind
import com.mapgie.kitchensync.data.model.PlannerSettings
import com.mapgie.kitchensync.data.model.SpecialFrom
import com.mapgie.kitchensync.data.model.SpecialStep
import com.mapgie.kitchensync.engine.BarKind
import com.mapgie.kitchensync.engine.MealPlan
import com.mapgie.kitchensync.engine.planMeal
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

/** Potatoes take 60 minutes and get turned halfway. The pie takes 30, in the other oven. */
class LoggedTimesTest {

    @get:Rule val decisions = ProtectsDecisions()

    private val settings = PlannerSettings(
        methods = listOf(CookMethod("oven", "Oven", MethodKind.OVEN)),
        kitchen = Kitchen(appliances = listOf(Appliance("Top oven"), Appliance("Main oven"))),
    )
    private val foods = listOf(
        Food(
            "potatoes", "Potatoes",
            cook = listOf(CookStep("oven", 60.0, temp = "220")),
            special = listOf(SpecialStep("Turn", from = SpecialFrom.HALF)),
        ),
        Food("pie", "Pie", cook = listOf(CookStep("oven", 30.0, temp = "160"))),
    )
    private val meal = Meal("m", "Dinner", serve = "18:00", items = foods.map { MealItem(it.id) })

    private fun plan(log: Map<String, Int> = emptyMap()) =
        planMeal(meal.copy(log = log, ticks = log.mapValues { true }), foods.associateBy { it.id }, settings)

    private val planned = plan()

    /** The minute of the day the plan has for a step. */
    private fun MealPlan.time(key: String) = serve - jobs.single { key in it.keys }.before

    /** When a food's bar starts and ends, as minutes of the day. */
    private fun MealPlan.bar(food: String) = bars.single { it.kind == BarKind.OVEN && it.row == food }.let { serve - it.from to serve - it.to }

    private infix fun Pair<Int, Int>.movedBy(minutes: Int) = first + minutes to second + minutes

    @Test
    @Decision("Logging a different time moves that step's bar, and the steps not yet done follow.")
    fun `logging a step late moves its bar and everything still to do`() {
        val late = plan(log = mapOf("potatoes-c0" to planned.time("potatoes-c0") + 15))

        assertEquals("the potatoes' bar", planned.bar("Potatoes") movedBy 15, late.bar("Potatoes"))
        listOf("potatoes-s0", "potatoes-out", "pie-c0", "pie-out").forEach { step ->
            assertEquals(step, planned.time(step) + 15, late.time(step))
        }
        assertEquals("the pie's bar", planned.bar("Pie") movedBy 15, late.bar("Pie"))
    }

    @Test
    @Decision("Logging a different time moves that step's bar, and the steps not yet done follow.")
    fun `logging a step early moves its bar and the rest of its own steps`() {
        val early = plan(log = mapOf("potatoes-c0" to planned.time("potatoes-c0") - 12))

        assertEquals("the potatoes' bar", planned.bar("Potatoes") movedBy -12, early.bar("Potatoes"))
        listOf("potatoes-s0", "potatoes-out").forEach { step ->
            assertEquals(step, planned.time(step) - 12, early.time(step))
        }
    }

    @Test
    fun `ticking another food's step leaves the turns of food that's already cooking where they are`() {
        val hob = settings.copy(methods = settings.methods + CookMethod("hob", "Hob", MethodKind.HOB))
        val turned = foods[0].copy(special = listOf(SpecialStep("Turn", 4, SpecialFrom.TIMES)))
        val pasta = Food("pasta", "Pasta", cook = listOf(CookStep("hob", 9.0, stay = true)))
        fun plan(log: Map<String, Int>) =
            planMeal(meal.copy(items = listOf(MealItem("potatoes"), MealItem("pasta")), log = log), listOf(turned, pasta).associateBy { it.id }, hob)
        fun MealPlan.turns() = (1..4).map { time("potatoes-s0-$it") }

        val cooking = mapOf("potatoes-c0" to plan(emptyMap()).time("potatoes-c0") - 5)
        val before = plan(cooking).turns()
        // Two minutes before each turn, so standing over the pasta gets in its way
        before.forEach { turn -> assertEquals(before, plan(cooking + ("pasta-c0" to turn - 2)).turns()) }
    }
}
