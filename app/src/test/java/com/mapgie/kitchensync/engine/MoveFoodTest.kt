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
import com.mapgie.kitchensync.data.model.PrepStep
import com.mapgie.kitchensync.data.model.PrepWhen
import com.mapgie.kitchensync.data.model.SpecialFrom
import com.mapgie.kitchensync.data.model.SpecialStep
import com.mapgie.kitchensync.decisions.Decision
import com.mapgie.kitchensync.decisions.ProtectsDecisions
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** Dinner is at 18:00. Potatoes and carrots are in ovens of their own, and parsnips share the carrots' tray. */
class MoveFoodTest {
    @get:Rule val decisions = ProtectsDecisions()

    private val kitchen = Kitchen(listOf(Appliance("Oven 1", trays = 1), Appliance("Oven 2", trays = 1), Appliance("Hob", setOf(ApplianceJob.HOB))))
    private val settings = PlannerSettings(kitchen = kitchen, methods = listOf(CookMethod("oven", "Oven", MethodKind.OVEN), CookMethod("hob", "Hob", MethodKind.HOB)))
    private val turn = listOf(SpecialStep("Turn", from = SpecialFrom.HALF))
    private val foods = listOf(
        Food("potatoes", "Potatoes", cook = listOf(CookStep("oven", 60.0, temp = "200")), special = turn, prep = listOf(PrepStep("Peel", 8.0))),
        Food("carrots", "Carrots", cook = listOf(CookStep("oven", 30.0, temp = "180")), special = turn, prep = listOf(PrepStep("Chop", 5.0))),
        Food("parsnips", "Parsnips", cook = listOf(CookStep("oven", 25.0, temp = "180")), sharesWith = "carrots"),
        Food("peas", "Peas", cook = listOf(CookStep("hob", 5.0))),
        Food("gravy", "Gravy", cook = listOf(CookStep("hob", 10.0)), hold = 20),
    ).associateBy { it.id }
    private val dinner = Meal(
        "m", "Dinner", serve = "18:00", prep = PrepWhen.ALONGSIDE,
        items = listOf(MealItem("potatoes", oven = 1), MealItem("carrots", oven = 2), MealItem("parsnips"), MealItem("peas"), MealItem("gravy")),
    )

    private fun plan(meal: Meal) = planMeal(meal, foods, settings)
    private fun MealPlan.job(key: String) = jobs.single { key in it.keys }
    private fun MealPlan.times() = jobs.flatMap { job -> job.keys.map { it to job.before } }.toMap()
    private fun Meal.move(key: String, by: Int): Meal = plan(this).let { copy(moves = moves + it.movesTo(it.job(key), it.job(key).before - by)) }
    private fun Meal.done(vararg keys: String): Meal = plan(this).let { p ->
        copy(ticks = ticks + keys.associateWith { true }, log = log + keys.associateWith { (p.serve - p.job(it).before).mod(DAY) })
    }

    @Test
    @Decision("Moving a food moves all its steps together. Other foods and serving time stay where they are.")
    fun `every step of a moved food goes by the same amount, and nothing else moves`() {
        // Some done on time, and some late enough to have moved the rest
        listOf(dinner, dinner.done("heat0", "potatoes-c0"), dinner.copy(log = mapOf("potatoes-c0" to 17 * 60 + 10), ticks = mapOf("potatoes-c0" to true))).forEach { meal ->
            val before = plan(meal)
            listOf("gravy" to "gravy-c0", "gravy" to "gravy-out", "carrots" to "carrots-c0", "carrots" to "carrots-s0").forEach { (food, key) ->
                listOf(-7, 4, 12, 40).forEach { by ->
                    val after = plan(meal.move(key, by))
                    val own = if (food == "carrots") setOf("carrots", "parsnips") else setOf(food)
                    val moving = before.times().filterKeys { k -> own.any { k.startsWith("$it-") } && !Regex(".+-p\\d+").matches(k) }
                    moving.forEach { (k, was) -> assertEquals("$k when $key moves by $by", was - by, after.times()[k]) }
                    val still = before.times().filterKeys { k -> own.none { k.startsWith("$it-") } && !(food == "carrots" && k == "heat1") }
                    assertEquals("when $key moves by $by", still, after.times().filterKeys { it in still })
                    assertEquals(before.end, after.end)
                    assertEquals(before.ovens, after.ovens)
                }
            }
        }
    }

    @Test
    fun `an oven heats later when the first food in it does, and prep still comes before the food`() {
        val before = plan(dinner)
        val after = plan(dinner.move("carrots-c0", 15))
        assertEquals(before.job("heat1").before - 15, after.job("heat1").before)
        assertTrue(after.job("carrots-p0").before - 5 >= after.job("carrots-c0").before)
        assertEquals(before.job("potatoes-p0"), after.job("potatoes-p0"))
    }

    @Test
    @Decision("Moving a food moves all its steps together. Other foods and serving time stay where they are.")
    fun `ticking a moved step at its new time still moves nothing, even when it's after serving`() {
        listOf(6, 30).forEach { by ->
            val moved = dinner.move("gravy-c0", by)
            val before = plan(moved)
            val after = plan(moved.done("gravy-c0"))
            assertEquals(before.times(), after.times())
            assertEquals(0, after.late)
            assertEquals(before.times(), plan(moved.done("gravy-c0").done("gravy-out")).times())
        }
        val carrots = dinner.move("carrots-c0", 9)
        assertEquals(plan(carrots).times(), plan(carrots.done("heat1").done("carrots-c0").done("parsnips-c0")).times())
    }

    @Test
    @Decision("Food moved past serving time leaves serving alone, says how late it is, and offers to move serving.")
    fun `a food moved too late says so, and serving can wait for it`() {
        val moved = dinner.move("gravy-c0", 30)
        val plan = plan(moved)
        val gravy = plan.times.getValue("gravy")
        val late = plan.lateBy(gravy)!!
        assertEquals("Ready at ${clockTime(plan.serve, -late)}, $late min after serving", plan.readyText(gravy))
        val waiting = plan(moved.copy(serve = plan.serveFor(gravy)))
        assertNull(waiting.lateBy(waiting.times.getValue("gravy")))
        assertEquals(clockTime(plan.serve, gravy.start), clockTime(waiting.serve, waiting.times.getValue("gravy").start))
        assertTrue(plan.bars.all { it.to >= plan.end && it.from > it.to })
    }

    @Test
    fun `the step where the food goes in says when it was planned, and only that one`() {
        val before = plan(dinner)
        val plan = plan(dinner.move("gravy-out", 5))
        val marked = plan.jobs.filter { plan.movedAt(it) != null }
        assertEquals(listOf("gravy-c0"), marked.flatMap { it.keys })
        assertEquals(before.job("gravy-c0").before, plan.movedAt(marked.single())?.was)
    }

    @Test
    @Decision("Once a food is cooking, its later steps can't be moved. They depend on when it went in.")
    fun `steps of food that's cooking can't be moved, and neither can heating or prep`() {
        val meal = dinner.done("carrots-c0")
        val plan = plan(meal)
        assertTrue("already cooking" in plan.whyFixed(plan.job("carrots-out"), meal).orEmpty())
        // On the same tray
        assertNotNull(plan.whyFixed(plan.job("parsnips-c0"), meal))
        assertTrue("already done" in plan.whyFixed(plan.job("carrots-c0"), meal).orEmpty())
        listOf("heat0", "potatoes-p0").forEach { assertNotNull(it, plan.whyFixed(plan.job(it), meal)) }
        listOf("potatoes-c0", "potatoes-s0", "potatoes-out", "gravy-c0", "peas-out").forEach { assertNull(it, plan.whyFixed(plan.job(it), meal)) }
    }

    @Test
    @Decision("Moving a food never changes its oven or how hot that is. A clash is a warning, and can still be done.")
    fun `moving food into a full oven warns`() {
        val both = dinner.copy(items = listOf(MealItem("potatoes", oven = 1), MealItem("carrots", oven = 1), MealItem("peas")))
        val apart = plan(both.move("carrots-c0", -70))
        assertTrue(apart.warnings.toString(), apart.warnings.none { "over-full" in it })
        val clash = plan(both.move("carrots-c0", -20))
        assertTrue(clash.warnings.toString(), clash.warnings.any { it.startsWith("Oven 1 is over-full") })
        assertEquals(plan(both).ovens, clash.ovens)
    }

    @Test
    fun `a one-off step can be moved like any other`() {
        val meal = dinner.copy(oneOffs = listOf(OneOff("f", "Fillet", 20)))
        val moved = meal.move("oneoff-f-in", 8)
        assertEquals(plan(meal).times().mapValues { (key, at) -> if (isOneOff(key)) at - 8 else at }, plan(moved).times())
        assertEquals(plan(meal).job("oneoff-f-in").before, plan(moved).let { it.movedAt(it.job("oneoff-f-in")) }?.was)
        assertNotNull(plan(moved).whyFixed(plan(moved).job("oneoff-f-out"), moved.done("oneoff-f-in")))
    }

    @Test
    fun `a new serving time takes moved food with it, unless it has gone in`() {
        val moved = dinner.move("gravy-c0", 5)
        assertEquals(mapOf("gravy" to moved.moves.getValue("gravy") + 30), moved.movesFor("18:30"))
        assertEquals(emptyMap<String, Int>(), moved.done("gravy-c0").movesFor("18:30"))
    }
}
