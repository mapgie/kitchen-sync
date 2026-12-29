package com.mapgie.kitchensync.decisions

import com.mapgie.kitchensync.data.model.CookMethod
import com.mapgie.kitchensync.data.model.CookStep
import com.mapgie.kitchensync.data.model.FinishStep
import com.mapgie.kitchensync.data.model.Food
import com.mapgie.kitchensync.data.model.Kitchen
import com.mapgie.kitchensync.data.model.Meal
import com.mapgie.kitchensync.data.model.MealItem
import com.mapgie.kitchensync.data.model.MethodKind
import com.mapgie.kitchensync.data.model.Oven
import com.mapgie.kitchensync.data.model.PlannerSettings
import com.mapgie.kitchensync.engine.BarKind
import com.mapgie.kitchensync.engine.MealPlan
import com.mapgie.kitchensync.engine.planMeal
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** One appliance that is an oven, a grill and a microwave, beside two better ovens. */
class CombinationOvenTest {
    @get:Rule
    val decisions = ProtectsDecisions()

    private val combination = 2
    private val kitchen = Kitchen(
        ovens = listOf(Oven("Oven 1"), Oven("Oven 2"), Oven("Combination oven", trays = 1, last = true)),
        grillInOven = combination,
        microwaveInOven = combination,
    )
    private val roast = baked("roast", 60.0, "160").copy(finish = listOf(FinishStep("Rest", 20.0)))
    private val pie = baked("pie", 45.0, "200")
    private val tart = baked("tart", 25.0, "220")
    private val peas = Food("peas", "Peas", cook = listOf(CookStep("microwave", 8.0)))
    private val halloumi = Food("halloumi", "Halloumi", cook = listOf(CookStep("grill", 8.0)))

    private fun baked(id: String, minutes: Double, temp: String) =
        Food(id, id.replaceFirstChar { it.uppercase() }, cook = listOf(CookStep("oven", minutes, temp = temp)))

    private fun plan(vararg foods: Food, kitchen: Kitchen = this.kitchen, choose: Map<String, Int> = emptyMap()) = planMeal(
        Meal("m", "Dinner", serve = "18:00", items = foods.map { MealItem(it.id, oven = choose[it.id]) }),
        foods.associateBy { it.id },
        PlannerSettings(
            methods = listOf(
                CookMethod("oven", "Oven", MethodKind.OVEN),
                CookMethod("grill", "Grill", MethodKind.GRILL),
                CookMethod("microwave", "Microwave", MethodKind.MICROWAVE),
            ),
            kitchen = kitchen,
        ),
    )

    private fun MealPlan.ovenOf(food: Food) = jobs.first { "${food.id}-c0" in it.keys }.oven

    /** The things the combination oven does that happen at once. */
    private fun MealPlan.atOnce(): List<Pair<BarKind, BarKind>> {
        val uses = bars.filter {
            it.kind == BarKind.GRILL || it.kind == BarKind.MICROWAVE || it.oven == combination && it.kind in setOf(BarKind.OVEN, BarKind.HEAT)
        }
        return uses.flatMapIndexed { i, a -> uses.drop(i + 1).filter { a.from > it.to && it.from > a.to }.map { a.kind to it.kind } }
    }

    @Test
    @Decision("An oven marked \"Use this oven last\" is only used when the others are full or at the wrong temperature.")
    fun `the last oven stays empty while the others can do the job`() {
        assertEquals(null, plan(roast, pie).ovens[combination].temp)
        // Listed first, it's still the last to be used
        val first = kitchen.copy(ovens = kitchen.ovens.reversed(), grillInOven = null, microwaveInOven = null)
        assertEquals(null, plan(roast, pie, kitchen = first).ovens[0].temp)
    }

    @Test
    @Decision("An oven marked \"Use this oven last\" is only used when the others are full or at the wrong temperature.")
    fun `the last oven is used for a third temperature, or when the others are full`() {
        val three = plan(pie, tart, roast)
        assertEquals(1, listOf(pie, tart).count { three.ovenOf(it) == combination })
        val pies = (1..5).map { pie.copy(id = "pie$it", name = "Pie $it") }.toTypedArray()
        val full = plan(*pies)
        assertEquals(1, pies.count { full.ovenOf(it) == combination })
        assertEquals(emptyList<String>(), full.warnings)
    }

    @Test
    @Decision("Food that rests, such as a roast, stays out of an oven marked \"Use this oven last\".")
    fun `a roast never goes in the last oven, wherever it is in the meal`() {
        listOf(listOf(roast, pie, tart), listOf(pie, roast, tart), listOf(tart, pie, roast)).forEach { foods ->
            assertTrue(plan(*foods.toTypedArray()).ovenOf(roast) != combination)
        }
    }

    @Test
    fun `an oven chosen for a food is used, even the last one`() {
        assertEquals(combination, plan(roast, pie, choose = mapOf("roast" to combination + 1)).ovenOf(roast))
    }

    @Test
    @Decision("A combination oven does one job at a time: oven, grill or microwave.")
    fun `food is baked elsewhere when the combination oven is needed as a microwave or grill`() {
        listOf(peas, halloumi).forEach { quick ->
            val plan = plan(roast, pie, tart, quick)
            assertEquals(quick.name, emptyList<Pair<BarKind, BarKind>>(), plan.atOnce())
            assertEquals(null, plan.ovens[combination].temp)
        }
    }

    @Test
    @Decision("A combination oven does one job at a time: oven, grill or microwave.")
    fun `grilling and microwaving in the same box take turns when the food can wait`() {
        val plan = plan(peas.copy(hold = 20), halloumi)
        assertEquals(emptyList<Pair<BarKind, BarKind>>(), plan.atOnce())
        assertEquals(emptyList<String>(), plan.warnings)
    }

    @Test
    fun `it says so when the box is needed for two things and nothing can move`() {
        val baking = plan(tart, peas, choose = mapOf("tart" to combination + 1))
        assertEquals(listOf("The microwave is inside combination oven, which is busy when you need to microwave."), baking.warnings)
        val both = plan(peas.copy(hold = 0), halloumi.copy(hold = 0))
        assertEquals(listOf("The grill and the microwave are both inside combination oven, and you need them at the same time."), both.warnings)
    }

    @Test
    fun `preheating counts as using the box`() {
        val early = peas.copy(finish = listOf(FinishStep("Stand", 26.0)))
        assertTrue(plan(tart, early, choose = mapOf("tart" to combination + 1)).warnings.any { "microwave is inside" in it })
    }

    @Test
    fun `a separate microwave can be used while every oven is on`() {
        val plan = plan(roast, pie, tart, peas, kitchen = kitchen.copy(microwaveInOven = null))
        assertEquals(1, listOf(pie, tart).count { plan.ovenOf(it) == combination })
        assertEquals(emptyList<String>(), plan.warnings)
    }
}
