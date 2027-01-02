package com.mapgie.kitchensync.decisions

import com.mapgie.kitchensync.alarm.CookTimer
import com.mapgie.kitchensync.alarm.following
import com.mapgie.kitchensync.alarm.isOver
import com.mapgie.kitchensync.data.model.CookMethod
import com.mapgie.kitchensync.data.model.CookStep
import com.mapgie.kitchensync.data.model.FinishStep
import com.mapgie.kitchensync.data.model.Food
import com.mapgie.kitchensync.data.model.Meal
import com.mapgie.kitchensync.data.model.MealItem
import com.mapgie.kitchensync.data.model.MethodKind
import com.mapgie.kitchensync.data.model.OneOff
import com.mapgie.kitchensync.data.model.PlannerJson
import com.mapgie.kitchensync.data.model.PlannerSettings
import com.mapgie.kitchensync.data.model.PrepStep
import com.mapgie.kitchensync.data.model.PrepWhen
import com.mapgie.kitchensync.data.model.SpecialFrom
import com.mapgie.kitchensync.data.model.SpecialStep
import com.mapgie.kitchensync.data.planner.FakeDao
import com.mapgie.kitchensync.data.planner.PlannerRepository
import com.mapgie.kitchensync.engine.MealPlan
import com.mapgie.kitchensync.engine.clockTime
import com.mapgie.kitchensync.engine.favourites
import com.mapgie.kitchensync.engine.leftBehind
import com.mapgie.kitchensync.engine.partsOf
import com.mapgie.kitchensync.engine.planMeal
import com.mapgie.kitchensync.engine.postponed
import com.mapgie.kitchensync.engine.startNow
import com.mapgie.kitchensync.engine.stillCooking
import com.mapgie.kitchensync.engine.whyFixed
import com.mapgie.kitchensync.ui.planner.nextMeal
import com.mapgie.kitchensync.ui.planner.otherPartText
import com.mapgie.kitchensync.ui.planner.timesText
import com.mapgie.kitchensync.ui.screens.cook.postponeTo
import com.mapgie.kitchensync.ui.screens.cook.progress
import com.mapgie.kitchensync.ui.screens.meals.viewedSteps
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

/** Biscuits whose dough is made and left to cool on Friday 2 January, then shaped and baked the next day. */
class PostponeTest {

    @get:Rule val decisions = ProtectsDecisions()

    private val settings = PlannerSettings(
        methods = listOf(CookMethod("oven", "Oven", MethodKind.OVEN), CookMethod("hob", "Hob", MethodKind.HOB), CookMethod("hand", "By hand"), CookMethod("none", "None", MethodKind.NONE)),
    )
    private val biscuits = Food(
        "biscuits", "Biscuits", hold = 30,
        prep = listOf(PrepStep("Weigh sugar", 2.0), PrepStep("Beat yolks", 2.0)),
        cook = listOf(
            CookStep("hob", 10.0, "Cook", stay = true), CookStep("hand", 90.0, "Cool"),
            CookStep("hand", 30.0, "Shape", stay = true), CookStep("oven", 8.0, temp = "200"),
        ),
        special = listOf(SpecialStep("Stir", 2, SpecialFrom.END, step = 0), SpecialStep("Turn", 0, SpecialFrom.HALF, step = 3)),
        finish = listOf(FinishStep("Trim")),
    )
    private val friday = LocalDate.of(2026, 1, 2)
    private val saturday = friday.plusDays(1)
    private val done = mapOf("biscuits-p0" to 1000, "biscuits-c0" to 1020, "biscuits-c1" to 1057)
    private val meal = Meal(
        "m", "Biscuits", "$friday", "18:15", prep = PrepWhen.ALONGSIDE, items = listOf(MealItem("biscuits")),
        ticks = done.mapValues { true }, log = done, postpone = true,
    )

    private fun plan(meal: Meal, vararg foods: Food = arrayOf(biscuits)) = planMeal(meal, foods.associateBy { it.id }, settings)
    private fun Meal.toSaturday(serve: String = "12:00", vararg foods: Food = arrayOf(biscuits)) = postponed(plan(this, *foods), saturday, serve, friday, "rest").next
    private fun MealPlan.times() = jobs.associate { it.title to clockTime(serve, it.before) }
    private fun MealPlan.keys() = jobs.flatMap { it.keys } + before.map { it.key }

    private fun saved(meal: Meal, food: Food = biscuits) = PlannerRepository(FakeDao()).also { runBlocking { it.saveSettings(settings); it.saveFood(food); it.addMeal(meal) } }
    private fun PlannerRepository.meal(id: String = "m") = runBlocking { data.first().meals.single { it.id == id } }
    private fun PlannerRepository.putOff(id: String = "m", day: LocalDate = saturday, today: LocalDate = friday, newId: String = "rest") = runBlocking { postpone(id, day, "12:00", today, newId) }

    @Test
    @Decision("Postponing a meal copies only the steps that aren't done to the new day, timed for the new serving time.")
    fun `only what's left is planned, at the times it would have if it were the whole meal`() {
        val later = meal.toSaturday()
        val left = plan(later)
        assertEquals(setOf("biscuits-p1", "biscuits-c2", "biscuits-c3", "biscuits-s1", "biscuits-out", "heat0"), left.keys().toSet())
        val rest = biscuits.copy(prep = biscuits.prep.drop(1), cook = biscuits.cook.drop(2), special = listOf(biscuits.special[1].copy(step = 1)))
        assertEquals(plan(Meal("x", "X", serve = "12:00", prep = PrepWhen.ALONGSIDE, items = meal.items), rest).times(), left.times())
        assertEquals(0, left.late)
        assertTrue(later.ticks.isEmpty() && later.log.isEmpty())
    }

    @Test
    @Decision("Postponing splits a meal in two. Today's keeps what was done and nothing else, so no step is due on both days.")
    fun `today's meal keeps its ticks and times, and every other step is only in the new one`() {
        val repository = saved(meal)
        assertEquals("rest", repository.putOff())
        val (first, rest) = repository.meal() to repository.meal("rest")
        assertEquals("$friday" to "$saturday", first.date to rest.date)
        assertEquals(meal, first.copy(finishedIn = null))
        assertEquals(done.keys, plan(first).keys().toSet())
        // Stirring the dough went with cooking it, which is done
        assertEquals(plan(meal).keys().toSet() - "biscuits-s0", (plan(first).keys() + plan(rest).keys()).toSet())
        assertEquals(listOf("Biscuits: stir"), plan(meal).leftBehind(meal.postponed(plan(meal), saturday, "12:00", friday, "rest"), plan(rest)))
        assertTrue(plan(first).keys().none { it in plan(rest).keys() })
        assertTrue(plan(first).run { countdowns.isEmpty() && warnings.isEmpty() && late == 0 && ovens.all { it.temp == null } })
        assertEquals("You’ve done today’s part.", progress(plan(first), first, friday.atTime(18, 30)).note)
        assertEquals("Today, 16:40 → 19:07", timesText(first, plan(first), friday).text)
        assertEquals("The rest is on Sat 3 Jan", otherPartText(first, listOf(first, rest), friday))
        assertEquals("The rest of Fri 2 Jan", otherPartText(rest, listOf(first, rest), saturday))
        assertEquals(rest, nextMeal(listOf(rest, first), friday))
    }

    @Test
    fun `a meal with nothing done yet only moves`() = runBlocking {
        val repository = saved(meal.copy(ticks = mapOf("heat0" to true), log = mapOf("heat0" to 1000)))
        assertEquals("m", repository.putOff())
        assertEquals(meal.copy(date = "$saturday", serve = "12:00", ticks = emptyMap(), log = emptyMap()), repository.data.first().meals.single().run { copy(ticks = ticks.filterValues { it }) })
    }

    @Test
    fun `the two parts share one heart, and are in Favourites once`() = runBlocking {
        val repository = saved(meal)
        repository.putOff()
        repository.setFavouriteMeal("m", true)
        assertTrue(repository.meal("rest").favourite)
        assertEquals(listOf("rest"), repository.data.first().meals.favourites().map { it.id })
        repository.setFavouriteMeal("rest", false)
        assertFalse(repository.meal().favourite)
    }

    @Test
    fun `a favourite that's postponed is still one`() {
        val repository = saved(meal.copy(favourite = true))
        repository.putOff()
        assertTrue(repository.meal("rest").favourite)
    }

    @Test
    fun `deleting the second meal puts its steps back in the first`() = runBlocking {
        val repository = saved(meal)
        repository.putOff()
        repository.deleteMeal("rest")
        assertEquals(meal, repository.meal())
    }

    @Test
    fun `starting the second meal again clears its own ticks, and not what was done before it`() = runBlocking {
        val repository = saved(meal)
        repository.putOff()
        val fresh = repository.meal("rest")
        repository.tick("rest", listOf("biscuits-c2"), true)
        repository.restart(repository.meal("rest"))
        assertEquals(fresh, repository.meal("rest"))
    }

    @Test
    @Decision("Postpone is off for a meal until someone turns it on, which they can do while cooking without losing any ticks.")
    fun `turning it on part-way through keeps every tick and time, and it can be turned off again`() = runBlocking {
        assertFalse(Meal("new", "New").postpone)
        val repository = saved(meal.copy(postpone = false))
        repository.updateMealPlan(repository.meal().copy(postpone = true))
        assertEquals(meal, repository.meal())
        repository.updateMealPlan(repository.meal().copy(postpone = false))
        assertFalse(repository.meal().postpone)
    }

    @Test
    fun `ticking what's left on the new day keeps its time, and moves only what follows it`() = runBlocking {
        val repository = saved(meal)
        repository.putOff()
        val planned = plan(repository.meal("rest"))
        repository.logTime("rest", listOf("biscuits-c2"), 11 * 60 + 40)
        val now = plan(repository.meal("rest"))
        assertEquals("11:40", now.times().getValue("Shape the biscuits"))
        assertEquals("12:11", now.times().getValue("Biscuits into the oven"))
        assertEquals(planned.keys().toSet(), now.keys().toSet())
        repository.tick("rest", listOf("biscuits-c2"), false)
        assertEquals(planned, plan(repository.meal("rest")))
    }

    @Test
    fun `it can be postponed again, and deleting the middle part joins the others`() = runBlocking {
        val repository = saved(meal)
        val sunday = saturday.plusDays(1)
        repository.putOff()
        repository.tick("rest", listOf("biscuits-c2"), true)
        repository.putOff("rest", sunday, saturday, "end")
        assertEquals(listOf("biscuits-c2"), plan(repository.meal("rest")).keys())
        assertTrue("biscuits-c2" !in plan(repository.meal("end")).keys() && "biscuits-c3" in plan(repository.meal("end")).keys())
        assertEquals(listOf("m", "rest", "end"), repository.data.first().meals.partsOf("rest").map { it.id })
        repository.deleteMeal("rest")
        assertEquals(listOf("m", "end"), repository.data.first().meals.partsOf("end").map { it.id })
    }

    @Test
    fun `an oven that was heated is cold by then, so it's heated again`() {
        val hot = meal.copy(ticks = meal.ticks + ("heat0" to true), log = meal.log + ("heat0" to 1060), ovens = mapOf("biscuits-heat0" to 0))
        val later = hot.toSaturday()
        assertTrue("heat0" in plan(later).keys() && !later.isDone("heat0") && later.ovens.isEmpty())
    }

    @Test
    fun `batter that has rested only needs frying, and prep done first stays done`() {
        val crepes = Food("crepes", "Crêpes", prep = listOf(PrepStep("Whisk", 3.0), PrepStep("Rest the batter", 30.0, wait = true)), cook = listOf(CookStep("hob", 17.0, "Fry", stay = true)))
        val made = Meal("c", "Crêpes", "$friday", "16:00", items = listOf(MealItem("crepes")), ticks = mapOf("crepes-p0" to true, "crepes-w0" to true), log = mapOf("crepes-w0" to 950))
        val left = plan(made.toSaturday(foods = arrayOf(crepes)), crepes)
        assertEquals(listOf("crepes-c0"), left.keys())
    }

    @Test
    fun `a food cooked the day before keeps its quick last jobs, or is only ready to serve`() {
        val beef = Food("beef", "Beef", cook = listOf(CookStep("none", 0.0), CookStep("oven", 60.0, temp = "180")), finish = listOf(FinishStep("Rest", 20.0), FinishStep("Slice")))
        val cooked = Meal("b", "Beef", "$friday", "18:00", items = listOf(MealItem("beef")), ticks = mapOf("beef-c0" to true, "beef-out" to true), log = mapOf("beef-c0" to 950, "beef-out" to 1010))
        val left = plan(cooked.toSaturday(foods = arrayOf(beef)), beef)
        assertEquals(listOf("beef-f0", "beef-c1"), left.keys().sortedByDescending { it })
        assertNull(left.ovens.first().temp)
        val sliced = cooked.copy(ticks = cooked.ticks + ("beef-f0" to true), log = cooked.log + ("beef-f0" to 1040)).toSaturday(foods = arrayOf(beef))
        assertEquals(listOf("Beef ready to serve"), plan(sliced, beef).jobs.map { it.title })
    }

    @Test
    fun `food that's still in the oven is pointed out before it's left`() {
        assertEquals(emptyList<String>(), plan(meal).stillCooking(meal))
        val baking = meal.copy(ticks = meal.ticks + mapOf("biscuits-c2" to true, "biscuits-c3" to true), log = meal.log + mapOf("biscuits-c2" to 1150, "biscuits-c3" to 1181))
        assertEquals(listOf("Biscuits"), plan(baking).stillCooking(baking))
    }

    @Test
    fun `a timer that's running still rings when it would have`() {
        val timer = CookTimer("m", "Biscuits", listOf("biscuits-c1"), "Shape the biscuits", "", Instant.parse("2026-01-02T19:07:00Z"), listOf("biscuits-c2", "serve"), due = Instant.parse("2026-01-02T19:07:00Z"), to = listOf("biscuits-c2"))
        val data = runBlocking { saved(meal).apply { putOff() }.data.first() }
        assertFalse(timer.isOver(data))
        assertEquals(timer, timer.following(data, Instant.parse("2026-01-02T18:00:00Z"), ZoneOffset.UTC))
    }

    @Test
    fun `steps added for this meal stay as far from serving, and ones that are done are left out`() {
        val eggs = OneOff("eggs", "Eggs", 10, ready = 1095 - 15)
        val rice = OneOff("rice", "Rice", 10, start = 1000)
        val with = meal.copy(oneOffs = listOf(eggs, rice), ticks = meal.ticks + mapOf("oneoff-rice-in" to true, "oneoff-rice-out" to true), log = meal.log + mapOf("oneoff-rice-in" to 1000, "oneoff-rice-out" to 1010))
        val later = plan(with.toSaturday())
        assertEquals("11:45", later.times().getValue("Eggs done"))
        assertTrue(later.jobs.none { "Rice" in it.title })
    }

    @Test
    fun `what's left can be started now or moved, though cooking has begun`() {
        val later = meal.toSaturday()
        val start = startNow(later, mapOf("biscuits" to biscuits), settings, saturday.atTime(9, 0))!!
        assertFalse(start.again)
        assertEquals(saturday.atTime(9, 0), start.firstStep)
        val shape = plan(later).jobs.first { "biscuits-c2" in it.keys }
        assertNull(plan(later).whyFixed(shape, later))
    }

    @Test
    fun `it's put off to tomorrow unless another day is chosen, and after midnight that's today`() {
        assertEquals(saturday, postponeTo(meal, friday))
        assertEquals(saturday, postponeTo(meal, saturday))
        assertEquals(saturday.plusDays(2), postponeTo(meal, saturday.plusDays(2)))
        assertEquals(saturday, postponeTo(meal.copy(date = ""), friday))
    }

    @Test
    fun `the rest can be started late, and today's part can't be started at all`() {
        val later = meal.toSaturday()
        assertFalse(startNow(later, mapOf("biscuits" to biscuits), settings, saturday.plusDays(1).atTime(9, 0))!!.again)
        val first = meal.postponed(plan(meal), saturday, "12:00", friday, "rest").meal
        assertNull(startNow(first, mapOf("biscuits" to biscuits), settings, friday.atTime(19, 0)))
    }

    @Test
    fun `both parts are saved and shared, and making either again is the whole meal with Postpone still on`() {
        val (first, rest) = meal.postponed(plan(meal), saturday, "12:00", friday, "rest")
        listOf(first, rest!!).forEach { part ->
            assertEquals(part, PlannerJson.meal(PlannerJson.toJson(part)))
            assertEquals(plan(meal.uncooked()).keys(), plan(part.uncooked().copy(serve = meal.serve)).keys())
            assertTrue(part.uncooked().postpone)
            assertTrue(PlannerJson.planPatch(part).keys.none { it == "startedIn" || it == "finishedIn" })
        }
    }

    @Test
    fun `looking back at each part shows only its own steps, and only the last is served`() {
        val (first, rest) = meal.postponed(plan(meal), saturday, "12:00", friday, "rest")
        assertEquals(listOf("16:40", "17:00", "17:37"), viewedSteps(first, plan(first)).map { it.time })
        assertEquals("Serve up", viewedSteps(rest!!, plan(rest)).last().title)
    }
}
