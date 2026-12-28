package com.mapgie.kitchensync.alarm

import com.mapgie.kitchensync.data.model.CookMethod
import com.mapgie.kitchensync.data.model.CookStep
import com.mapgie.kitchensync.data.model.FinishStep
import com.mapgie.kitchensync.data.model.Food
import com.mapgie.kitchensync.data.model.Kitchen
import com.mapgie.kitchensync.data.model.Meal
import com.mapgie.kitchensync.data.model.MealItem
import com.mapgie.kitchensync.data.model.MethodKind
import com.mapgie.kitchensync.data.model.PlannerSettings
import com.mapgie.kitchensync.data.model.PrepStep
import com.mapgie.kitchensync.data.model.SpecialFrom
import com.mapgie.kitchensync.data.model.SpecialStep
import com.mapgie.kitchensync.decisions.Decision
import com.mapgie.kitchensync.decisions.ProtectsDecisions
import com.mapgie.kitchensync.engine.MealPlan
import com.mapgie.kitchensync.engine.planMeal
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

/** Which timers a cook is offered. Potatoes go in at 17:15, get turned at 17:35 and come out at 17:55. */
class CookTimersTest {

    @get:Rule
    val decisions = ProtectsDecisions()

    private val zone = ZoneId.of("Europe/London")
    private val today = LocalDate.of(2026, 6, 10)
    private val settings = PlannerSettings(
        methods = listOf(CookMethod("oven", "Oven", MethodKind.OVEN), CookMethod("hob", "Hob", MethodKind.HOB)),
        kitchen = Kitchen(preheat = 20, plate = 5),
    )
    private val potatoes = Food(
        "potatoes", "Potatoes",
        cook = listOf(CookStep("oven", 40.0, temp = "200")),
        special = listOf(SpecialStep("Turn", from = SpecialFrom.HALF)),
    )

    private fun at(time: String): Instant = today.atTime(LocalTime.parse(time)).atZone(zone).toInstant()

    private fun offers(food: Food, vararg ticked: String): List<TimerOffer> {
        val meal = Meal("m", "Dinner", date = "$today", serve = "18:00", items = listOf(MealItem(food.id)), ticks = ticked.associateWith { true })
        return timerOffers(planMeal(meal, mapOf(food.id to food), settings), meal, today, zone)
    }

    @Test
    fun `nothing is offered before a step is ticked`() {
        assertTrue(offers(potatoes).isEmpty())
    }

    @Test
    @Decision("Set timer stays until the step it's for is ticked off.")
    fun `each step offers a timer for the next one, until that one is ticked`() {
        fun next(vararg ticked: String) = offers(potatoes, *ticked).filter { it.from == listOf(ticked.last()) }.map { it.title }
        // The second is for the whole time in the oven
        assertEquals(listOf("Potatoes: turn", "Potatoes out"), next("potatoes-c0"))
        assertEquals(listOf("Potatoes out"), next("potatoes-c0", "potatoes-s0"))
        assertTrue(offers(potatoes, "potatoes-c0", "potatoes-s0", "potatoes-out").isEmpty())
        // The turn was skipped, but the potatoes are out
        assertTrue(offers(potatoes, "potatoes-c0", "potatoes-out").isEmpty())
    }

    @Test
    @Decision("Food with steps part-way through its cooking also offers a timer for the whole cooking time.")
    fun `carrots that need a sachet after 8 minutes offer both 8 and 30 minutes`() {
        val carrots = Food(
            "carrots", "Carrots", cook = listOf(CookStep("oven", 30.0, temp = "200")),
            special = listOf(SpecialStep("Pour sachet", 8, SpecialFrom.START)),
        )
        fun fromStart(vararg ticked: String) =
            offers(carrots, *ticked).filter { it.from == listOf("carrots-c0") }.map { it.title to it.minutes }
        val whole = "Carrots out" to 30
        assertEquals(listOf("Carrots: pour sachet", "Carrots out"), fromStart("carrots-c0").map { it.first })
        assertEquals(whole, fromStart("carrots-c0").last())
        assertEquals(listOf(whole), fromStart("carrots-c0", "carrots-s0"))
        assertTrue(fromStart("carrots-c0", "carrots-s0", "carrots-out").isEmpty())
        // Without a step part-way there's only the one
        assertEquals(1, offers(carrots.copy(special = emptyList()), "carrots-c0").size)
    }

    @Test
    @Decision("A timer can be the whole wait, or the time remaining as if it had been set straight away.")
    fun `a timer set late can run the whole wait or only what remains`() {
        val turn = offers(potatoes, "potatoes-c0").first()
        val late = at("17:19")
        assertEquals(20, turn.minutes)
        assertEquals(at("17:39"), turn.full(late).ends)
        assertEquals(16, turn.remaining(late))
        assertEquals(at("17:35"), turn.rest().ends)
    }

    @Test
    fun `time remaining isn't offered when it's the same as the whole wait, or gone`() {
        val turn = offers(potatoes, "potatoes-c0").first()
        assertNull(turn.remaining(at("17:15")))
        assertNull(turn.remaining(at("17:40")))
    }

    @Test
    @Decision("Only long waits offer a timer, not steps that lead straight on to the next.")
    fun `searing a steak before the oven offers no timer, but its time in the oven does`() {
        val steak = Food(
            "steak", "Steak",
            cook = listOf(CookStep("hob", 6.0, label = "Sear"), CookStep("oven", 12.0, temp = "200")),
            finish = listOf(FinishStep("Rest", 8.0)),
        )
        assertTrue(offers(steak, "steak-c0").isEmpty())
        assertEquals(listOf(12), offers(steak, "steak-c0", "steak-c1").map { it.minutes })
        assertEquals(listOf("Steak ready" to 8), offers(steak, "steak-c0", "steak-c1", "steak-out").map { it.title to it.minutes })
    }

    @Test
    @Decision("A long step you stand over still offers a timer, such as boiling pasta.")
    fun `pasta offers a timer even though you stand over it, but searing before the oven doesn't`() {
        val pasta = Food("pasta", "Pasta", cook = listOf(CookStep("hob", 9.0, stay = true)))
        assertEquals(listOf("Pasta ready" to 9), offers(pasta, "pasta-c0").map { it.title to it.minutes })
        val steak = Food("steak", "Steak", cook = listOf(CookStep("hob", 6.0, label = "Sear", stay = true), CookStep("oven", 12.0, temp = "200")))
        assertTrue(offers(steak, "steak-c0").isEmpty())
    }

    @Test
    fun `a long first stage does offer one, such as boiling potatoes before roasting them`() {
        val roast = Food("roast", "Roast potatoes", cook = listOf(CookStep("hob", 10.0, label = "Boil"), CookStep("oven", 40.0, temp = "200")))
        assertEquals(listOf(10), offers(roast, "roast-c0").map { it.minutes })
    }

    @Test
    fun `preheating offers a timer for the oven being hot, not for food that has to be seared first`() {
        val steak = Food("steak", "Steak", cook = listOf(CookStep("hob", 6.0, label = "Sear"), CookStep("oven", 12.0, temp = "200")))
        val hot = offers(steak, "heat0").single()
        assertEquals("Oven hot", hot.title)
        assertEquals("For steak.", hot.detail)
        assertEquals(20, hot.minutes)
        assertTrue(offers(potatoes, "heat0", "potatoes-c0").none { "heat0" in it.from })
    }

    /** Seared at 17:41 for serving at 18:00, so it's due out of the fridge at 17:21. */
    private val chilled = Food(
        "steak", "Steak",
        prep = listOf(PrepStep("Out of the fridge", 20.0, wait = true)),
        cook = listOf(CookStep("hob", 14.0, label = "Sear")),
    )

    private fun chilledPlan(food: Food, out: String): Pair<MealPlan, Meal> {
        val time = LocalTime.parse(out)
        val meal = Meal(
            "m", "Dinner", date = "$today", serve = "18:00", items = listOf(MealItem(food.id)),
            ticks = mapOf("steak-w0" to true), log = mapOf("steak-w0" to time.hour * 60 + time.minute),
        )
        return planMeal(meal, mapOf(food.id to food), settings) to meal
    }

    @Test
    @Decision("A timer lasts as long as the food's own step, even when the next step is much later.")
    fun `food taken out of the fridge early gets its own 20 minutes, not the time until it's cooked`() {
        val (plan, meal) = chilledPlan(chilled, out = "16:10")
        assertEquals("For 20 minutes.", plan.jobs.single { "steak-w0" in it.keys }.detail)
        val timer = timerOffers(plan, meal, today, zone).single()
        assertEquals(20, timer.minutes)
        assertEquals(at("16:30"), timer.due)
        assertEquals("Steak: out of the fridge for 20 minutes", timer.title)
        assertEquals("Next: Sear the steak.", timer.detail)
        assertNull(timer.remaining(at("16:48")))
    }

    @Test
    fun `food taken out of the fridge late still gets its own 20 minutes`() {
        val (plan, meal) = chilledPlan(chilled, out = "17:35")
        assertEquals("For 20 minutes.", plan.jobs.single { "steak-w0" in it.keys }.detail)
        val timer = timerOffers(plan, meal, today, zone).single()
        assertEquals(20, timer.minutes)
        assertEquals("Sear the steak", timer.title)
    }

    @Test
    @Decision("A timer lasts as long as the food's own step, whatever time the step is marked done.")
    fun `cooking and preheating keep their length when marked done earlier or later`() {
        val plain = potatoes.copy(special = emptyList())
        for ((key, minutes) in listOf("potatoes-c0" to 40, "heat0" to 20)) {
            for (time in listOf("16:30", "17:05", "17:25")) {
                val done = LocalTime.parse(time)
                val meal = Meal(
                    "m", "Dinner", date = "$today", serve = "18:00", items = listOf(MealItem("potatoes")),
                    ticks = mapOf(key to true), log = mapOf(key to done.toSecondOfDay() / 60),
                )
                val timer = timerOffers(planMeal(meal, mapOf("potatoes" to plain), settings), meal, today, zone).single()
                assertEquals("$key at $time", minutes, timer.minutes)
                assertEquals("$key at $time", at(time).plusSeconds(minutes * 60L), timer.due)
            }
        }
    }

    @Test
    fun `two waits in a row each get their own time`() {
        val (plan, meal) = chilledPlan(chilled.copy(prep = chilled.prep + chilled.prep), out = "16:10")
        assertEquals(listOf(20), timerOffers(plan, meal, today, zone).map { it.minutes })
    }

    @Test
    fun `the top of the Cook screen shows only the timers for what was done last`() {
        assertEquals(listOf("Potatoes: turn", "Potatoes out"), latestOffers(offers(potatoes, "potatoes-c0")).map { it.title })
        val both = listOf(offers(potatoes, "heat0").single(), offers(potatoes, "potatoes-c0").first())
        assertEquals(listOf("Potatoes: turn"), latestOffers(both).map { it.title })
    }

    @Test
    fun `a quick timer is called what you name it, or how long it is`() {
        assertEquals("9 minute timer", quickTimer(9, at("17:00"), " ").title)
        assertEquals("Pasta", quickTimer(9, at("17:00"), " Pasta ").title)
    }

    @Test
    fun `running timers survive being saved, and damaged ones are left out rather than crashing`() {
        val potatoTimer = offers(potatoes, "potatoes-c0").first()
        val timers = listOf(potatoTimer.full(at("17:15")), potatoTimer.rest(), quickTimer(5, at("17:15")))
        assertEquals(timers, decodeTimers(timers.encode()))
        assertEquals(emptyList<CookTimer>(), decodeTimers("not json"))
        assertEquals(emptyList<CookTimer>(), decodeTimers(null))
    }

    @Test
    fun `a countdown reads like a clock`() {
        val now = at("17:15")
        assertEquals("5:00", countdownText(now.plusSeconds(300), now))
        assertEquals("0:09", countdownText(now.plusMillis(8_100), now))
        assertEquals("1:06:40", countdownText(now.plusSeconds(4000), now))
        assertEquals("0:00", countdownText(now.minusSeconds(5), now))
    }

    @Test
    fun `quick timers are kept shortest first, without repeats or nonsense`() {
        assertEquals(listOf(3, 5, 10), withPreset(listOf(5, 10), 3))
        assertEquals(listOf(5, 10), withPreset(listOf(5, 10), 5))
        assertEquals(listOf(5, 10), withPreset(listOf(5, 10), 0))
    }
}
