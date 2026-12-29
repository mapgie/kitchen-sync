package com.mapgie.kitchensync.engine

import com.mapgie.kitchensync.data.model.Appliance
import com.mapgie.kitchensync.data.model.CookMethod
import com.mapgie.kitchensync.data.model.CookStep
import com.mapgie.kitchensync.data.model.FinishStep
import com.mapgie.kitchensync.data.model.Food
import com.mapgie.kitchensync.data.model.Kitchen
import com.mapgie.kitchensync.data.model.Meal
import com.mapgie.kitchensync.data.model.MealItem
import com.mapgie.kitchensync.data.model.MethodKind
import com.mapgie.kitchensync.data.model.PlannerJson
import com.mapgie.kitchensync.data.model.PlannerSettings
import com.mapgie.kitchensync.data.model.PrepStep
import com.mapgie.kitchensync.decisions.Decision
import com.mapgie.kitchensync.decisions.ProtectsDecisions
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** The rules a cook would notice. MealPlannerParityTest covers the exact numbers. */
class MealPlannerTest {

    @get:Rule
    val decisions = ProtectsDecisions()

    private val settings = PlannerSettings(
        methods = listOf(CookMethod("oven", "Oven", MethodKind.OVEN), CookMethod("hob", "Hob", MethodKind.HOB)),
        kitchen = Kitchen(appliances = listOf(Appliance("Top oven"), Appliance("Main oven"))),
    )
    private val lamb = Food(
        "lamb", "Lamb",
        cook = listOf(CookStep("oven", 60.0, temp = "160")),
        finish = listOf(FinishStep("Rest", 20.0)),
    )
    private val chips = Food("chips", "Chips", cook = listOf(CookStep("oven", 25.0, temp = "220")))

    private fun plan(vararg foods: Food, log: Map<String, Int> = emptyMap()) = planMeal(
        Meal("m", "Dinner", serve = "18:00", items = foods.map { MealItem(it.id) }, log = log),
        foods.associateBy { it.id },
        settings,
    )

    private fun MealPlan.at(key: String) = clockTime(serve, jobs.first { key in it.keys }.before)

    @Test
    fun `meat that rests comes out early enough to rest and be carved`() {
        assertEquals("17:35", plan(lamb).at("lamb-out"))
    }

    @Test
    fun `foods that want different temperatures get different ovens`() {
        assertEquals(setOf(160.0, 220.0), plan(lamb, chips).ovens.map { it.temp }.toSet())
    }

    @Test
    fun `starting late moves serving and says by how much`() {
        val onTime = plan(lamb)
        val started = onTime.jobs.first { "lamb-c0" in it.keys }.before
        val late = plan(lamb, log = mapOf("lamb-c0" to onTime.serve - started + 15))
        assertEquals(15, late.late)
        assertEquals(-15, late.end)
    }

    /** Ticks [key] off at the time [this] plan shows for it. */
    private fun MealPlan.done(key: String) = key to (serve - jobs.first { key in it.keys }.before)

    @Test
    @Decision(TICKED)
    fun `a ticked step stays put when another one is logged late`() {
        val planned = plan(lamb, chips)
        val lambIn = planned.done("lamb-c0")
        val late = plan(lamb, chips, log = mapOf(lambIn, planned.done("chips-c0").let { it.first to it.second + 15 }))

        assertEquals(planned.at("lamb-c0"), late.at("lamb-c0"))
        assertEquals(planned.at("lamb-out"), late.at("lamb-out"))
        val bar = late.bars.single { it.kind == BarKind.OVEN && it.row == "Lamb" }
        assertEquals(planned.at("lamb-c0"), clockTime(late.serve, bar.from))
        assertEquals(planned.at("lamb-out"), clockTime(late.serve, bar.to))
        assertEquals(15, late.late)
    }

    @Test
    @Decision(TICKED)
    fun `ticked steps stay put when the meal or the kitchen changes`() {
        val roast = Food("roast", "Roast", cook = listOf(CookStep("oven", 20.0, temp = "160", per100 = true)), finish = listOf(FinishStep("Rest", 20.0)))
        val peas = Food("peas", "Peas", cook = listOf(CookStep("hob", 8.0)))
        val foods = listOf(roast, chips, peas).associateBy { it.id }
        val meal = Meal("m", "Dinner", serve = "18:00", items = listOf(MealItem("roast", weight = 500.0), MealItem("chips")))
        val planned = planMeal(meal, foods, settings)
        // Preheated, and the roast has been in and out
        val roastOven = planned.jobs.single { "roast-c0" in it.keys }.oven
        val ticked = listOf("heat$roastOven", "roast-c0", "roast-out")
        val cooking = meal.copy(log = ticked.associate { planned.done(it) }, ovens = planned.ovensOf(ticked))
        val kitchen = settings.kitchen

        val changes = mapOf(
            "a food added" to planMeal(cooking.copy(items = cooking.items + MealItem("peas")), foods, settings),
            "a food removed" to planMeal(cooking.copy(items = cooking.items.filter { it.food != "chips" }), foods, settings),
            "a weight changed" to planMeal(
                cooking.copy(items = cooking.items.map { if (it.food == "roast") it.copy(weight = 900.0) else it }), foods, settings,
            ),
            "preheating takes longer" to planMeal(cooking, foods, settings.copy(kitchen = kitchen.copy(preheat = 35))),
            "plating takes longer" to planMeal(cooking, foods, settings.copy(kitchen = kitchen.copy(plate = 15))),
            "dinner moved" to planMeal(cooking.copy(serve = "18:45"), foods, settings),
        )
        changes.forEach { (change, plan) ->
            ticked.forEach { assertEquals("$it, with $change", planned.at(it), plan.at(it)) }
            val bars = plan.bars.filter { it.group == BarGroup.OVEN && it.oven == roastOven }
            val cooked = bars.single { it.kind == BarKind.OVEN && it.row == "Roast" }
            assertEquals("roast's bar, with $change", planned.at("roast-c0"), clockTime(plan.serve, cooked.from))
            assertEquals("roast's bar, with $change", planned.at("roast-out"), clockTime(plan.serve, cooked.to))
            val heat = bars.single { it.kind == BarKind.HEAT }
            assertEquals("preheat bar, with $change", planned.at("heat$roastOven"), clockTime(plan.serve, heat.from))
        }
    }

    @Test
    fun `ticking every step on time changes nothing in any of the web planner's meals`() {
        val text = checkNotNull(javaClass.getResource("/engine/cases.json")).readText()
        Json.parseToJsonElement(text).jsonArray.map { it.jsonObject }.forEach { case ->
            val foods = case.getValue("foods").jsonArray.map { PlannerJson.food(it.jsonObject) }.associateBy { it.id }
            val settings = PlannerJson.settings(case.getValue("settings").jsonObject)
            val meal = PlannerJson.meal(case.getValue("meal").jsonObject).copy(log = emptyMap())
            val planned = planMeal(meal, foods, settings)
            // Times are kept as a time of day, which can't tell apart steps more than half a day from serving
            if (planned.jobs.any { it.before >= 12 * 60 }) return@forEach

            val log = mutableMapOf<String, Int>()
            planned.jobs.forEach { job ->
                job.keys.forEach { log[it] = (planned.serve - job.before).mod(24 * 60) }
                val now = planMeal(meal.copy(log = log), foods, settings)
                assertEquals(planned, now.copy(jobs = now.jobs.map { it.copy(logged = false) }))
            }
        }
    }

    @Test
    fun `a meal with only prep still has a plan`() {
        val salad = Food("salad", "Salad", prep = listOf(PrepStep("Wash", 5.0)))
        val plan = plan(salad)
        assertTrue(plan.jobs.isEmpty())
        assertEquals(5, plan.beforeTotal)
    }

    @Test
    fun `an empty meal gives an empty plan`() {
        assertTrue(plan().jobs.isEmpty())
    }

    private companion object {
        const val TICKED = "Ticking a step sets it in stone. It never moves, whatever is logged or changed later."
    }
}
