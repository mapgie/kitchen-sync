package com.mapgie.kitchensync.decisions

import com.mapgie.kitchensync.data.model.Appliance
import com.mapgie.kitchensync.data.model.ApplianceJob
import com.mapgie.kitchensync.data.model.CookMethod
import com.mapgie.kitchensync.data.model.CookStep
import com.mapgie.kitchensync.data.model.FinishStep
import com.mapgie.kitchensync.data.model.Food
import com.mapgie.kitchensync.data.model.Kitchen
import com.mapgie.kitchensync.data.model.Meal
import com.mapgie.kitchensync.data.model.MealItem
import com.mapgie.kitchensync.data.model.MethodKind
import com.mapgie.kitchensync.data.model.PlannerSettings
import com.mapgie.kitchensync.engine.BarKind
import com.mapgie.kitchensync.engine.MealPlan
import com.mapgie.kitchensync.engine.ovensOf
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
    private val grill = 4
    private val box = setOf(ApplianceJob.BAKE, ApplianceJob.GRILL, ApplianceJob.MICROWAVE)
    private val kitchen = Kitchen(
        listOf(
            Appliance("Oven 1"), Appliance("Oven 2"), Appliance("Combination oven", box, trays = 1, last = true),
            Appliance("Hob", setOf(ApplianceJob.HOB)),
        ),
    )
    private val twoGrills = kitchen.copy(appliances = kitchen.appliances + Appliance("Grill", setOf(ApplianceJob.GRILL)))

    private fun Kitchen.with(n: Int, how: (Appliance) -> Appliance) =
        copy(appliances = appliances.mapIndexed { i, it -> if (i == n) how(it) else it })

    private val roast = baked("roast", 60.0, "160").copy(finish = listOf(FinishStep("Rest", 20.0)))
    private val pie = baked("pie", 45.0, "200")
    private val tart = baked("tart", 25.0, "220")
    private val peas = Food("peas", "Peas", cook = listOf(CookStep("microwave", 8.0)))
    private val halloumi = Food("halloumi", "Halloumi", cook = listOf(CookStep("grill", 8.0)))

    private fun baked(id: String, minutes: Double, temp: String) =
        Food(id, id.replaceFirstChar { it.uppercase() }, cook = listOf(CookStep("oven", minutes, temp = temp)))

    private fun plan(
        vararg foods: Food, kitchen: Kitchen = this.kitchen, choose: Map<String, Int> = emptyMap(), change: (Meal) -> Meal = { it },
    ) = planMeal(
        change(Meal("m", "Dinner", serve = "18:00", items = foods.map { MealItem(it.id, oven = choose[it.id]) })),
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
        val first = Kitchen(kitchen.appliances.take(3).reversed())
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
        val separate = kitchen.with(combination) { it.copy(does = setOf(ApplianceJob.BAKE)) }
            .let { it.copy(appliances = it.appliances + Appliance("Microwave", setOf(ApplianceJob.MICROWAVE))) }
        val plan = plan(roast, pie, tart, peas, kitchen = separate)
        assertEquals(1, listOf(pie, tart).count { plan.ovenOf(it) == combination })
        assertEquals(emptyList<String>(), plan.warnings)
    }

    @Test
    @Decision("With two grills, the plan uses the separate one first, then one inside an oven that's free. If neither is, foods share the separate one.")
    fun `a second food goes under the oven's grill only when that's free`() {
        val sausages = halloumi.copy(id = "sausages", name = "Sausages")
        assertEquals(grill, plan(halloumi, kitchen = twoGrills).jobs.first { "halloumi-c0" in it.keys }.inside)

        val both = plan(halloumi, sausages, kitchen = twoGrills)
        assertEquals(setOf(grill, combination), both.jobs.mapNotNull { it.inside }.toSet())
        assertTrue(both.jobs.any { "under the grill in combination oven" in it.title })
        assertEquals(emptyList<String>(), both.warnings)

        val busy = plan(halloumi, sausages, tart, kitchen = twoGrills, choose = mapOf("tart" to combination + 1))
        assertEquals(setOf(grill), busy.jobs.mapNotNull { it.inside }.toSet())
        assertEquals(listOf("Halloumi and sausages share the grill. Check they fit."), busy.warnings)
    }

    @Test
    @Decision("Ticking a step sets it in stone. It never moves, whatever is logged or changed later.")
    fun `food that has gone under one grill stays there when the other is free again`() {
        val sausages = halloumi.copy(id = "sausages", name = "Sausages")
        val planned = plan(halloumi, sausages, kitchen = twoGrills)
        val inBox = planned.jobs.single { it.inside == combination }
        val alone = plan(if ("halloumi-c0" in inBox.keys) halloumi else sausages, kitchen = twoGrills) {
            it.copy(ovens = planned.ovensOf(inBox.keys), log = inBox.keys.associateWith { planned.serve - inBox.before })
        }
        assertEquals(combination, alone.jobs.first { inBox.keys.first() in it.keys }.inside)
    }

    @Test
    @Decision("An appliance that's out of use isn't used for anything, and its setup is kept.")
    fun `nothing is planned in a box that's out of use, and the plan says what can't be done`() {
        val broken = twoGrills.with(combination) { it.copy(off = true) }
        val plan = plan(roast, pie, tart, peas, halloumi, kitchen = broken, choose = mapOf("pie" to combination + 1))
        assertEquals(null, plan.ovens[combination].temp)
        assertTrue(plan.ovenOf(pie) != combination)
        assertTrue(plan.warnings.any { it.startsWith("Pie was set for combination oven, which isn’t in use for this meal. It’s in oven ") })
        assertTrue("Peas needs a microwave, but none is in use for this meal." in plan.warnings)
    }

    @Test
    fun `one job of a box can stop while the others carry on`() {
        val noBaking = kitchen.with(combination) { it.copy(does = it.does - ApplianceJob.BAKE) }
        val plan = plan(roast, pie, tart, peas, kitchen = noBaking)
        assertTrue(listOf(roast, pie, tart).none { plan.ovenOf(it) == combination })
        assertTrue(plan.warnings.none { "microwave" in it })
    }

    @Test
    @Decision("An appliance can be left out of one meal without changing any other.")
    fun `a meal can leave an appliance out`() {
        val plan = plan(roast, pie, tart) { it.copy(leaveOut = setOf(combination)) }
        assertTrue(listOf(roast, pie, tart).none { plan.ovenOf(it) == combination })
        assertEquals(listOf("This meal needs an oven, but none is in use for it."), plan(pie) { it.copy(leaveOut = setOf(0, 1, 2)) }.warnings)
    }

    @Test
    fun `it says when the kitchen doesn't have what a food needs, and still gives it a time`() {
        val plan = plan(peas, kitchen = Kitchen(listOf(Appliance("Oven"))))
        assertEquals(listOf("Peas needs a microwave, but your kitchen doesn’t have one."), plan.warnings)
        assertTrue(plan.jobs.any { "peas-c0" in it.keys })
    }

    @Test
    @Decision("Each oven says if it has a fan, and the plan sets it 20 degrees lower than one without for the same food.")
    fun `an oven of the other kind is set 20 degrees differently`() {
        fun setting(foodsAreForFan: Boolean, ovenHasFan: Boolean): String {
            val plan = plan(pie, kitchen = Kitchen(listOf(Appliance("Oven", fan = ovenHasFan)), fan = foodsAreForFan))
            return plan.jobs.first { "heat0" in it.keys }.title
        }
        assertEquals("Preheat the oven to 200°C fan", setting(foodsAreForFan = true, ovenHasFan = true))
        assertEquals("Preheat the oven to 220°C", setting(foodsAreForFan = true, ovenHasFan = false))
        assertEquals("Preheat the oven to 180°C fan", setting(foodsAreForFan = false, ovenHasFan = true))
        assertEquals("Preheat the oven to 200°C", setting(foodsAreForFan = false, ovenHasFan = false))
    }
}
