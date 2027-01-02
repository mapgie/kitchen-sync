package com.mapgie.kitchensync.engine

import com.mapgie.kitchensync.data.model.Category
import com.mapgie.kitchensync.data.model.CookMethod
import com.mapgie.kitchensync.data.model.CookStep
import com.mapgie.kitchensync.data.model.Food
import com.mapgie.kitchensync.data.model.Meal
import com.mapgie.kitchensync.data.model.MealItem
import com.mapgie.kitchensync.data.model.MethodKind
import com.mapgie.kitchensync.data.model.PlannerJson
import com.mapgie.kitchensync.data.model.PlannerSettings
import com.mapgie.kitchensync.data.model.PrepStep
import com.mapgie.kitchensync.data.model.PrepWhen
import com.mapgie.kitchensync.data.planner.FakeDao
import com.mapgie.kitchensync.data.planner.PlannerRepository
import com.mapgie.kitchensync.ui.planner.tidied
import com.mapgie.kitchensync.ui.screens.cook.bowlTimes
import com.mapgie.kitchensync.ui.screens.cook.bowlsTitle
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/** Custard is heated at 17:04, thickened at 17:25 and grilled at 17:46. */
class BowlsTest {
    private val settings = PlannerSettings(
        categories = listOf(Category("meat", "Meat", raw = true)),
        methods = listOf(CookMethod("hob", "Hob", MethodKind.HOB), CookMethod("grill", "Grill", MethodKind.GRILL)),
    )
    private val milk = PrepStep("", 2.0, bowl = listOf("500ml milk", "Vanilla"), usedIn = 0)
    private val eggs = PrepStep("", 3.0, bowl = listOf("4 egg yolks", "50g sugar", "20g cornflour"), usedIn = 1)
    private val topping = PrepStep("", 2.0, bowl = listOf("30g brown sugar"), usedIn = 2, later = true)
    private val custard = tidied(
        Food(
            "custard", "Custard", prep = listOf(topping, milk, PrepStep("Butter the dish", 1.0), eggs),
            cook = listOf(CookStep("hob", 20.0), CookStep("hob", 20.0, label = "Thicken"), CookStep("grill", 4.0)),
        ),
    )

    private fun plan(meal: Meal = meal(), vararg foods: Food = arrayOf(custard)) = planMeal(meal, foods.associateBy { it.id }, settings)
    private fun meal(vararg foods: String = arrayOf("custard"), prep: PrepWhen = PrepWhen.BEFORE) =
        Meal("m", "Pudding", serve = "18:00", prep = prep, items = foods.map { MealItem(it) })

    private fun Meal.with(changes: List<TickChange>) =
        copy(ticks = changes.fold(ticks) { ticks, change -> ticks + change.keys.associateWith { change.done } })

    @Test
    fun `bowls are numbered in the order to fill them, with later ones last`() {
        val bowls = plan().bowls
        assertEquals(listOf(1, 2, 3), bowls.map { it.number })
        assertEquals(listOf("500ml milk, vanilla", "4 egg yolks, 50g sugar, 20g cornflour", "30g brown sugar"), bowls.map { it.contentsText })
        assertEquals(listOf(false, false, true), bowls.map { it.later })
    }

    @Test
    fun `a bowl with raw meat in is filled after the others`() {
        val meatballs = tidied(Food("meatballs", "Meatballs", "meat", prep = listOf(PrepStep("", 5.0, bowl = listOf("500g mince"))), cook = listOf(CookStep("hob", 20.0))))
        assertEquals(listOf("Custard", "Custard", "Meatballs", "Custard"), plan(meal("meatballs", "custard"), custard, meatballs).bowls.map { it.name })
    }

    @Test
    fun `a bowl for later gets a time just before its step, even when prep is done first`() {
        val plan = plan()
        assertEquals(listOf("custard-p1", "custard-p2", "custard-p3"), plan.before.map { it.key })
        val grill = plan.jobs.first { "custard-c2" in it.keys }.before
        assertEquals(grill + 2, plan.filledAt(plan.bowls[2]))
        assertNull(plan.filledAt(plan.bowls[0]))
    }

    @Test
    fun `a bowl says when it's used, and a later one which bowl can be washed for it`() {
        val plan = plan()
        fun clock(bowl: Int) = clockTime(plan.serve, plan.usedAt(plan.bowls[bowl])!!)
        assertEquals("Into the pan at ${clock(0)}.", bowlTimes(plan, plan.bowls[0]))
        val fill = clockTime(plan.serve, plan.filledAt(plan.bowls[2])!!)
        assertEquals("Fill it at $fill. Used at ${clock(2)}. You can wash bowl 2 and use it again.", bowlTimes(plan, plan.bowls[2]))
    }

    @Test
    fun `a bowl that had raw meat in is never offered again`() {
        val raw = custard.copy(category = "meat")
        val plan = plan(foods = arrayOf(raw))
        assertNull(plan.freeFor(plan.bowls[2]))
    }

    @Test
    fun `the title counts the bowls, and says first only when they come before all the cooking`() {
        assertEquals("Fill 2 bowls first", bowlsTitle(plan()))
        assertEquals("Fill 2 bowls", bowlsTitle(plan(meal(prep = PrepWhen.ALONGSIDE))))
    }

    @Test
    fun `the last thing in ticks the whole bowl, and taking one out leaves the rest in`() {
        val bowl = plan().bowls[1]
        val two = meal().let { it.with(it.fill(bowl, 0, true)) }.let { it.with(it.fill(bowl, 2, true)) }
        assertFalse(two.isDone(bowl.key))
        val full = two.with(two.fill(bowl, 1, true))
        assertTrue(full.isDone(bowl.key) && full.isFilled(bowl))
        val less = full.with(full.fill(bowl, 0, false))
        assertFalse(less.isDone(bowl.key))
        assertEquals(listOf(false, true, true), bowl.contents.indices.map { less.isIn(bowl, it) })
    }

    @Test
    fun `ticking the bowl in the list of steps puts everything in it`() {
        val bowl = plan().bowls[0]
        assertTrue(meal().copy(ticks = mapOf(bowl.key to true)).isFilled(bowl))
    }

    @Test
    fun `a bowl is saved with its food, in words an older version can show`() {
        val saved = PlannerJson.food(PlannerJson.toJson(custard))
        assertEquals(custard, saved)
        assertEquals("Put 500ml milk and vanilla in a bowl", saved.prep[1].what)
    }

    @Test
    fun `a bowl follows its step when another is removed, and isn't for later once its step has gone`() {
        val fewer = tidied(custard.withCookSteps { it != 2 })
        assertEquals(listOf(null, 0, null, 1), fewer.prep.map { it.usedIn })
        assertFalse(fewer.prep[0].later)
        assertEquals(listOf(null, null, null, 0), custard.withCookSteps { it == 1 }.prep.map { it.usedIn })
    }

    @Test
    fun `blank lines and empty bowls aren't saved`() {
        val messy = Food("f", "Cake", prep = listOf(PrepStep("", 2.0, bowl = listOf(" 2 eggs ", "", " ")), PrepStep("", 2.0, bowl = listOf(""))))
        assertEquals(listOf(listOf("2 eggs")), tidied(messy).prep.map { it.bowl })
    }

    private fun Meal.toSaturday() = postponed(plan(this), LocalDate.of(2026, 1, 3), "12:00", LocalDate.of(2026, 1, 2), "rest")
    private fun MealPlan.bowl(number: Int) = bowls.single { it.number == number }

    @Test
    fun `a postponed meal keeps its bowls' numbers, with one that's filled and not used yet only at its step`() {
        val start = meal(prep = PrepWhen.ALONGSIDE)
        val one = plan(start).bowl(1)
        val both = start.with(start.fill(one, 0, true)).let { it.with(it.fill(one, 1, true)) }
        val (first, rest) = both.toSaturday().let { it.meal to it.rest!! }
        assertEquals(listOf(1), plan(first).bowls.map { it.number })
        val left = plan(rest)
        assertEquals(plan(start).bowls, left.bowls.map { it.copy(waiting = false) })
        assertEquals(listOf(1), left.bowls.filter { it.waiting }.map { it.number })
        assertEquals("Fill 1 bowl", bowlsTitle(left))
        left.bowls.forEach { assertTrue("nothing uses bowl ${it.number}", left.usedAt(it) != null) }
    }

    @Test
    fun `a bowl that's been used doesn't come back when the meal is postponed, and the others still go in the right steps`() {
        val start = meal(prep = PrepWhen.ALONGSIDE)
        val one = plan(start).bowl(1)
        val left = plan(start.copy(ticks = mapOf(one.key to true, one.usedKey!! to true)).toSaturday().rest!!)
        assertEquals(listOf(2, 3), left.bowls.map { it.number })
        assertEquals(plan(start).bowls.drop(1), left.bowls)
        // Still filled just before its own step
        assertEquals(2, left.filledAt(left.bowl(3))!! - left.usedAt(left.bowl(3))!!)
    }

    @Test
    fun `what's already in a half-filled bowl is still in it on the new day`() {
        val start = meal()
        val (one, two) = plan(start).bowls
        val half = start.with(start.fill(two, 0, true))
        assertNull(half.toSaturday().rest)
        listOf(half, half.copy(ticks = half.ticks + (one.key to true))).map { it.toSaturday().next }.forEach { next ->
            val bowl = plan(next).bowl(2)
            assertEquals(listOf(true, false, false), bowl.contents.indices.map { next.isIn(bowl, it) })
        }
        // And once it's saved
        val repository = PlannerRepository(FakeDao())
        val saved = runBlocking {
            repository.saveSettings(settings); repository.saveFood(custard); repository.addMeal(half.copy(date = "2026-01-02"))
            repository.postpone("m", LocalDate.of(2026, 1, 3), "12:00", LocalDate.of(2026, 1, 2), "rest")
            repository.data.first().meals.single()
        }
        assertEquals(half.ticks, saved.ticks.filterValues { it })
    }
}
