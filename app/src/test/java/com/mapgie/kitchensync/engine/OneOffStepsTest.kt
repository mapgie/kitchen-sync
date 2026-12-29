package com.mapgie.kitchensync.engine

import com.mapgie.kitchensync.data.model.Appliance
import com.mapgie.kitchensync.data.model.ApplianceJob
import com.mapgie.kitchensync.data.model.CookMethod
import com.mapgie.kitchensync.data.model.CookStep
import com.mapgie.kitchensync.data.model.Food
import com.mapgie.kitchensync.data.model.Kitchen
import com.mapgie.kitchensync.data.model.Meal
import com.mapgie.kitchensync.data.model.MealItem
import com.mapgie.kitchensync.data.model.MethodKind
import com.mapgie.kitchensync.data.model.OneOff
import com.mapgie.kitchensync.data.model.PlannerSettings
import com.mapgie.kitchensync.data.model.SpecialFrom
import com.mapgie.kitchensync.data.model.SpecialStep
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Potatoes fill one of oven 1's two trays, carrots fill oven 2, and oven 3 is off. Dinner is at 18:00. */
class OneOffStepsTest {
    private val inside = setOf(ApplianceJob.BAKE, ApplianceJob.GRILL, ApplianceJob.MICROWAVE)
    private val kitchen = Kitchen(
        listOf(Appliance("Oven 1"), Appliance("Oven 2", trays = 1), Appliance("Oven 3", inside, last = true), Appliance("Hob", setOf(ApplianceJob.HOB), rings = 1)),
    )
    private val settings = PlannerSettings(
        kitchen = kitchen,
        methods = listOf(CookMethod("oven", "Oven", MethodKind.OVEN), CookMethod("hob", "Hob", MethodKind.HOB), CookMethod("microwave", "Microwave", MethodKind.MICROWAVE)),
    )
    private val foods = listOf(
        Food("potatoes", "Potatoes", cook = listOf(CookStep("oven", 60.0, temp = "200")), special = listOf(SpecialStep("Turn", from = SpecialFrom.HALF))),
        Food("carrots", "Carrots", cook = listOf(CookStep("oven", 30.0, temp = "180"))),
        Food("peas", "Peas", cook = listOf(CookStep("hob", 5.0))),
        Food("sprouts", "Sprouts", cook = listOf(CookStep("microwave", 8.0))),
    ).associateBy { it.id }
    private val dinner = Meal(
        "m", "Dinner", serve = "18:00",
        items = listOf(MealItem("potatoes", oven = 1), MealItem("carrots", oven = 2), MealItem("peas"), MealItem("sprouts")),
    )
    private val fillet = OneOff("f", "Leftover fillet", 20, ApplianceJob.BAKE, 0, 200.0)

    private fun plan(meal: Meal) = planMeal(meal, foods, settings)
    private fun MealPlan.times() = jobs.flatMap { job -> job.keys.map { it to clockTime(serve, job.before) } }.toMap()
    private fun MealPlan.at(title: String) = clockTime(serve, jobs.single { it.title == title }.before)
    private fun note(job: ApplianceJob, n: Int, from: Int = 25, to: Int = 5) = noteAbout(plan(dinner), StepPlace(job, n, ""), from, to, kitchen)

    @Test
    fun `a step to serve is out with the rest of the food, and is on the timeline in its oven`() {
        val plan = plan(dinner.copy(oneOffs = listOf(fillet)))
        assertEquals("17:35", plan.at("Leftover fillet into oven 1"))
        assertEquals("17:55", plan.at("Leftover fillet out"))
        val box = plan.chartBoxes().single { it.group == BarGroup.OVEN && it.oven == 0 }
        assertTrue("Leftover fillet" in box.rows.map { it.name })
    }

    @Test
    fun `adding a step moves nothing and changes no oven, even when some steps are done early or late`() {
        listOf(emptyMap(), mapOf("potatoes-c0" to 17 * 60 + 10), mapOf("heat0" to 16 * 60 + 20, "potatoes-c0" to 16 * 60 + 50, "carrots-c0" to 17 * 60 + 40)).forEach { log ->
            val meal = dinner.copy(log = log, ticks = log.mapValues { true })
            val before = plan(meal)
            listOf(fillet, fillet.copy(appliance = 1), fillet.copy(appliance = 2, temp = 160.0), fillet.copy(start = 17 * 60), fillet.copy(ready = 17 * 60 + 30)).forEach { step ->
                // Ticked at some odd time too, which is where another step's time could be disturbed
                listOf(emptyMap(), mapOf("oneoff-f-in" to 17 * 60 + 1)).forEach { more ->
                    val after = plan(meal.copy(oneOffs = listOf(step), log = log + more))
                    assertEquals(before.times(), after.times().filterKeys { !isOneOff(it) })
                    assertEquals(before.ovens.take(2), after.ovens.take(2))
                    assertEquals(before.end, after.end)
                    assertEquals(before.jobs, after.jobs.filterNot { it.keys.any(::isOneOff) })
                }
            }
        }
    }

    @Test
    fun `an oven that's off is heated first, to the temperature chosen`() {
        val plan = plan(dinner.copy(oneOffs = listOf(fillet.copy(appliance = 2, temp = 160.0))))
        assertEquals("17:15", plan.at("Preheat oven 3 to 160°C fan"))
        assertEquals("17:35", plan.at("Leftover fillet into oven 3"))
        assertEquals(160.0, plan.ovens[2].temp)
        assertTrue(plan.jobs.none { it.title.startsWith("Preheat oven 3") && it.canSkip })
    }

    @Test
    fun `a step can start or be ready at a time of its own`() {
        assertEquals("17:10", plan(dinner.copy(oneOffs = listOf(fillet.copy(start = 17 * 60 + 10)))).at("Leftover fillet into oven 1"))
        assertEquals("17:30", plan(dinner.copy(oneOffs = listOf(fillet.copy(ready = 17 * 60 + 30)))).at("Leftover fillet out"))
    }

    @Test
    fun `when it goes in late, it comes out as much later`() {
        val plan = plan(dinner.copy(oneOffs = listOf(fillet), log = mapOf("oneoff-f-in" to 17 * 60 + 38)))
        assertEquals("17:58", plan.at("Leftover fillet out"))
        assertTrue(plan.jobs.single { it.title == "Leftover fillet into oven 1" }.logged)
    }

    @Test
    fun `putting it in offers a timer until it comes out`() {
        val wait = plan(dinner.copy(oneOffs = listOf(fillet))).countdowns.single { it.from == "oneoff-f-in" }
        assertEquals(listOf("oneoff-f-out"), wait.to)
        assertEquals(20, wait.starts - wait.ends)
    }

    @Test
    fun `each oven says how hot it is and whether there's room`() {
        assertEquals(PlaceNote("200°C, room for 1 more tray"), note(ApplianceJob.BAKE, 0))
        note(ApplianceJob.BAKE, 1).let { assertTrue(it.worry && it.text.startsWith("180°C, but full until 17:5")) }
        assertTrue(note(ApplianceJob.BAKE, 0, from = 120, to = 100).text.startsWith("200°C, but not hot until"))
        assertTrue(note(ApplianceJob.BAKE, 0, from = 10, to = -10).text.startsWith("200°C. Leave it on after"))
        assertTrue(note(ApplianceJob.BAKE, 2, from = 200, to = 180).cold)
    }

    @Test
    fun `an oven's microwave being in use is said, for the oven and for the microwave`() {
        val sprouts = plan(dinner).bars.single { it.kind == BarKind.MICROWAVE }
        assertTrue(note(ApplianceJob.BAKE, 2, sprouts.from, sprouts.to).worry)
        assertTrue(note(ApplianceJob.MICROWAVE, 2, sprouts.from, sprouts.to).worry)
        assertFalse(note(ApplianceJob.MICROWAVE, 2, 200, 190).worry)
    }

    @Test
    fun `the plan warns when the step's oven is full, or at another temperature than when it was added`() {
        assertTrue(plan(dinner.copy(oneOffs = listOf(fillet))).warnings.none { "fillet" in it })
        assertTrue(plan(dinner.copy(oneOffs = listOf(fillet.copy(appliance = 1, temp = 180.0)))).warnings.any { "full until" in it })
        assertTrue(plan(dinner.copy(oneOffs = listOf(fillet.copy(temp = 160.0)))).warnings.any { it == "Leftover fillet was going in at 160°C, but oven 1 is at 200°C now." })
    }

    @Test
    fun `two added steps know about each other`() {
        val plan = plan(dinner.copy(oneOffs = listOf(fillet, fillet.copy(id = "g", name = "Pie"))))
        assertTrue(plan.warnings.any { it.startsWith("Pie: check oven 1. 200°C, but full until") })
    }

    @Test
    fun `a step that isn't ready by serving says so, and serving stays where it is`() {
        val plan = plan(dinner.copy(oneOffs = listOf(fillet.copy(start = 17 * 60 + 50))))
        assertEquals(0, plan.end)
        assertTrue(plan.warnings.any { it == "Leftover fillet won’t be ready until 18:10, after you serve." })
        assertTrue(plan.bars.all { it.to >= plan.end })
    }

    @Test
    fun `appliances that are off or left out can't be chosen, and no appliance always can`() {
        val places = placesFor(dinner.copy(leaveOut = setOf(1)), kitchen.copy(appliances = kitchen.appliances.map { if (it.name == "Hob") it.copy(off = true) else it }))
        assertEquals(listOf("Oven 1", "Oven 3", "Oven 3: grill", "Oven 3: microwave", "No appliance"), places.map { it.name })
        assertNull(places.last().job)
    }

    @Test
    fun `a step whose oven can't bake any more is still planned, with a warning`() {
        val without = settings.copy(kitchen = kitchen.copy(appliances = kitchen.appliances.map { it.copy(does = setOf(ApplianceJob.HOB)) }))
        val plan = planMeal(Meal("m", "Dinner", serve = "18:00", oneOffs = listOf(fillet)), foods, without)
        assertEquals(listOf(null, null), plan.jobs.map { it.oven })
        assertTrue(plan.warnings.any { "can’t use now" in it })
    }

    @Test
    fun `it can be changed at its next job, until it's out`() {
        fun offered(meal: Meal) = plan(meal).jobs.filter { meal.changeableAt(it) != null }.map { it.title }
        val meal = dinner.copy(oneOffs = listOf(fillet))
        assertEquals(listOf("Leftover fillet into oven 1"), offered(meal))
        assertEquals(listOf("Leftover fillet out"), offered(meal.copy(ticks = mapOf("oneoff-f-in" to true))))
        assertEquals(emptyList<String>(), offered(meal.copy(ticks = mapOf("oneoff-f-in" to true, "oneoff-f-out" to true))))
    }

    @Test
    fun `it follows its oven when the kitchen's list changes`() {
        val moved = dinner.copy(oneOffs = listOf(fillet)).withAppliancesMoved { if (it == 0) 1 else null }
        assertEquals(1, moved.oneOffs.single().appliance)
        assertNull(dinner.copy(oneOffs = listOf(fillet)).withAppliancesMoved { null }.oneOffs.single().appliance)
    }
}
