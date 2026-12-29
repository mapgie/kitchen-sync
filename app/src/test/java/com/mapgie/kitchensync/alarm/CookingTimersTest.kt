package com.mapgie.kitchensync.alarm

import com.mapgie.kitchensync.data.model.CookMethod
import com.mapgie.kitchensync.data.model.CookStep
import com.mapgie.kitchensync.data.model.Food
import com.mapgie.kitchensync.data.model.Meal
import com.mapgie.kitchensync.data.model.MealItem
import com.mapgie.kitchensync.data.model.MethodKind
import com.mapgie.kitchensync.data.model.PlannerJson
import com.mapgie.kitchensync.data.model.PlannerSettings
import com.mapgie.kitchensync.data.model.PrepStep
import com.mapgie.kitchensync.data.model.SpecialFrom
import com.mapgie.kitchensync.data.model.SpecialStep
import com.mapgie.kitchensync.data.planner.FakeDao
import com.mapgie.kitchensync.data.planner.PlannerRepository
import com.mapgie.kitchensync.decisions.Decision
import com.mapgie.kitchensync.decisions.ProtectsDecisions
import com.mapgie.kitchensync.engine.planMeal
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

/** Two phones cooking the same dinner. Peas need 15 minutes, and go on at 17:45. */
class CookingTimersTest {

    @get:Rule
    val decisions = ProtectsDecisions()

    private class FakePhone(private val name: String) : TimerPhone {
        override suspend fun id() = name
        override val timers = MutableStateFlow(emptyList<CookTimer>())
        var wake: Instant? = null
        var working = true
        var rings = 0
        var showing = emptyList<CookTimer>()

        override suspend fun save(timers: List<CookTimer>) { this.timers.value = timers }
        override val past = MutableStateFlow(emptyList<PastTimer>())
        override suspend fun savePast(past: List<PastTimer>) { this.past.value = past }
        override fun wakeAt(at: Instant?) { wake = at }
        override fun ring(ringing: List<CookTimer>): Boolean {
            if (working) { rings++; showing = ringing }
            return working
        }
        override fun clear() { showing = emptyList() }
    }

    private val today = LocalDate.of(2026, 6, 10)
    private val zone = ZoneId.systemDefault()
    private var now = at("17:45")

    /** What sharing sends between the phones. */
    private val shared = FakeDao()
    private val repository = PlannerRepository(shared)

    private inner class Cook(name: String) {
        val phone = FakePhone(name)
        val timers = CookingTimers(phone, repository, sync = {}, clock = { now })
    }

    private val mine = Cook("mine")
    private val theirs = Cook("theirs")

    private fun at(time: String): Instant = today.atTime(LocalTime.parse(time)).atZone(zone).toInstant()

    @Before
    fun planDinner() = runBlocking {
        repository.saveSettings(PlannerSettings(methods = listOf(CookMethod("hob", "Hob", MethodKind.HOB))))
        repository.saveFood(Food("peas", "Peas", cook = listOf(CookStep("hob", 15.0))))
        repository.addMeal(Meal("tea", "Tea", date = "$today", serve = "18:00", items = listOf(MealItem("peas"))))
    }

    private suspend fun offers(): List<TimerOffer> {
        val data = repository.data.first()
        val meal = data.meals.single()
        return timerOffers(planMeal(meal, data.foods.associateBy { it.id }, data.settings), meal, today, zone)
    }

    private suspend fun offer() = offers().first()

    /** Opens the app and wakes it at each of [times]. */
    private suspend fun Cook.carryOn(vararg times: String) = times.forEach {
        now = at(it)
        timers.refresh()
        timers.ring()
    }

    @Test
    @Decision("No alarm starts unless someone sets a timer.")
    fun `cooking a whole meal without setting a timer never rings`() = runBlocking {
        mine.carryOn("17:40", "17:45")
        repository.tick("tea", listOf("peas-c0"), true)
        mine.carryOn("17:45", "18:00", "18:20")
        assertEquals(0, mine.phone.rings)
        assertNull(mine.phone.wake)
    }

    @Test
    fun `a timer rings once when it runs out, and dismissing it is the end of it`() = runBlocking {
        repository.tick("tea", listOf("peas-c0"), true)
        mine.timers.set(offer().full(now))
        assertEquals(at("18:00"), mine.phone.wake)

        mine.carryOn("17:50", "18:00")
        assertEquals(1, mine.phone.rings)
        assertEquals("tea", mine.phone.showing.single().mealId)

        mine.timers.dismiss()
        mine.carryOn("18:00", "18:01", "18:05", "19:00")
        assertEquals(1, mine.phone.rings)
        assertNull(mine.phone.wake)
        assertTrue(mine.timers.ringing.value.isEmpty() && mine.phone.showing.isEmpty())
    }

    @Test
    fun `starting a meal now leaves running and recent timers alone`() = runBlocking {
        fun clock() = now.atZone(zone).toLocalDateTime()
        repository.tick("tea", listOf("peas-c0"), true)
        mine.timers.set(offer().rest())
        val running = mine.phone.timers.value

        // Being cooked, so it can't be started
        assertNull(repository.startNow("tea", clock()))
        mine.timers.refresh()
        assertEquals(running, mine.phone.timers.value)

        // Served, which ends its timer. Cooking it again is another meal, with its own.
        repository.tick("tea", listOf("serve"), true)
        mine.timers.refresh()
        val past = mine.phone.past.value
        mine.timers.set(quickTimer(30, now))
        val quick = mine.phone.timers.value
        assertTrue(past.isNotEmpty())
        assertTrue(repository.startNow("tea", clock()) != "tea")
        mine.timers.refresh()
        assertEquals(quick, mine.phone.timers.value)
        assertEquals(past, mine.phone.past.value)
    }

    @Test
    fun `a timer whose step was unticked still ends when it was set to after Start now`() = runBlocking {
        repository.tick("tea", listOf("peas-c0"), true)
        mine.timers.set(offer().full(now))
        repository.tick("tea", listOf("peas-c0"), false)
        now = at("17:50")
        assertEquals("tea", repository.startNow("tea", now.atZone(zone).toLocalDateTime()))
        mine.timers.refresh()
        assertEquals(at("18:00"), mine.phone.wake)
    }

    @Test
    fun `one Dismiss silences every timer that's ringing, including one that joined late`() = runBlocking {
        mine.timers.set(quickTimer(1, now))
        mine.timers.set(quickTimer(2, now))
        mine.carryOn("17:46", "17:47")
        assertEquals(2, mine.phone.showing.size)

        mine.timers.dismiss()
        assertTrue(mine.timers.ringing.value.isEmpty())
        assertTrue(mine.timers.running.first().isEmpty())
    }

    @Test
    @Decision("Any timer can be named.")
    fun `naming a running timer changes what it's called when it rings, not when`() = runBlocking {
        repository.tick("tea", listOf("peas-c0"), true)
        mine.timers.set(quickTimer(5, now))
        mine.timers.set(offer().full(now))
        mine.timers.running.first().forEach { mine.timers.rename(it, "Mine, ${it.title} ") }
        assertEquals(at("17:50"), mine.phone.wake)
        mine.carryOn("17:50")
        assertEquals("Mine, 5 minute timer", mine.phone.showing.single().title)
        mine.timers.dismiss()
        mine.carryOn("18:00")
        assertEquals("Mine, Peas done", mine.phone.showing.single().title)
    }

    @Test
    @Decision("The whole cooking timer runs beside the one for the next step, and only the end of cooking ends it.")
    fun `doing or skipping a step part-way leaves the whole cooking timer running`() = runBlocking {
        repository.saveFood(Food("peas", "Peas", cook = listOf(CookStep("hob", 30.0)), special = listOf(SpecialStep("Stir", 2, SpecialFrom.TIMES))))
        repository.tick("tea", listOf("peas-c0"), true)
        now = at("17:25")
        val (stir, whole) = offers()
        mine.timers.set(stir.rest())
        mine.timers.set(whole.rest())
        suspend fun left(): List<String> { mine.timers.refresh(); return mine.timers.running.first().map { it.title } }
        assertEquals(listOf("Peas: stir", "Peas done"), left())
        // Setting it again replaces it, and not the other one
        mine.timers.set(whole.full(now))
        assertEquals(2, left().size)

        repository.skip("tea", listOf("peas-s0-1"), true)
        assertEquals(listOf("Peas done"), left())
        repository.tick("tea", listOf("peas-s0-2"), true)
        assertEquals(listOf("Peas done"), left())
        repository.tick("tea", listOf("peas-out"), true)
        assertTrue(left().isEmpty())
    }

    @Test
    @Decision("Skipping a step stops its timer on both phones, moves nothing else, and can be undone.")
    fun `skipping a step stops its timer, and the next one counts to the step after`() = runBlocking {
        val turned = Food("peas", "Peas", cook = listOf(CookStep("hob", 30.0)), special = listOf(SpecialStep("Stir", 2, SpecialFrom.TIMES)))
        repository.saveFood(turned)
        suspend fun plan() = repository.data.first().let { planMeal(it.meals.single(), mapOf("peas" to turned), it.settings) }
        repository.tick("tea", listOf("peas-c0"), true)
        val before = plan()
        now = at("17:30")
        mine.timers.set(offer().rest())
        theirs.timers.set(offer().full(now))
        assertEquals(listOf("peas-s0-1"), offer().to)

        // Not the step these are for
        repository.skip("tea", listOf("peas-s0-2"), true)
        mine.timers.refresh()
        assertEquals(1, mine.timers.running.first().size)

        repository.skip("tea", listOf("peas-s0-1"), true)
        mine.timers.refresh()
        theirs.timers.refresh()
        assertTrue(mine.timers.running.first().isEmpty() && theirs.timers.running.first().isEmpty())
        assertNull(mine.phone.wake)
        assertEquals(listOf("Peas done"), offers().map { it.title })
        assertEquals(30, offer().minutes)
        assertEquals(before.jobs, plan().jobs)

        repository.skip("tea", listOf("peas-s0-1"), false)
        assertEquals(listOf("peas-s0-1"), offer().to)

        // Doing a skipped step after all is just doing it
        repository.skip("tea", listOf("peas-s0-1"), true)
        repository.tick("tea", listOf("peas-s0-1"), true)
        repository.data.first().meals.single().let { assertTrue(it.isDone("peas-s0-1") && !it.isSkipped("peas-s0-1")) }
        repository.tick("tea", listOf("peas-s0-1"), false)
        assertTrue(!repository.data.first().meals.single().isSkipped("peas-s0-1"))
    }

    @Test
    @Decision("Timers that have ended can still be seen, saying how and when each ended.")
    fun `recent timers say whether they rang, were cancelled, stopped or were missed`() = runBlocking {
        suspend fun recent() = mine.timers.past.first().map { "${it.title}: ${it.text(today, zone)}" }
        repository.tick("tea", listOf("peas-c0"), true)
        mine.timers.set(quickTimer(5, now, "Eggs"))
        mine.timers.set(quickTimer(6, now, "Toast"))
        mine.timers.set(offer().full(now))
        assertTrue(recent().isEmpty())

        mine.carryOn("17:47")
        mine.timers.cancel(mine.timers.running.first().single { it.title == "Toast" })
        mine.carryOn("17:50", "17:55")
        repository.tick("tea", listOf("peas-out"), true)
        mine.carryOn("17:56", "17:57")
        mine.timers.set(quickTimer(3, now, "Tea"))
        mine.carryOn("19:00")
        assertEquals(
            listOf(
                "Tea: Didn’t ring. It was due at 18:00",
                "Peas done: Stopped at 17:56, when the step was done",
                "Eggs: Rang at 17:50",
                "Toast: Cancelled at 17:47",
            ),
            recent(),
        )
        assertTrue(theirs.timers.past.first().isEmpty())
        val saved = mine.timers.past.first()
        assertEquals(saved, decodePast(saved.encodePast()))
        assertEquals("Rang on Wed 10 Jun at 17:50", saved[2].text(today.plusDays(1), zone))

        mine.timers.forgetPast()
        assertTrue(recent().isEmpty())
    }

    @Test
    @Decision("A recent timer can be started again with the same name and length.")
    fun `starting a recent timer again keeps its name and length`() = runBlocking {
        mine.timers.set(quickTimer(9, now))
        mine.timers.rename(mine.timers.running.first().single(), "Pasta")
        mine.carryOn("17:54")
        repository.tick("tea", listOf("peas-c0"), true)
        mine.timers.set(offer().full(now))
        mine.timers.cancel(mine.timers.running.first().single())
        assertEquals(listOf("Peas done" to 15, "Pasta" to 9), mine.timers.past.first().map { it.title to it.minutes })

        now = at("18:10")
        mine.timers.past.first().forEach { mine.timers.set(it.again(now)!!) }
        assertEquals(listOf("Peas done" to at("18:25"), "Pasta" to at("18:19")), mine.timers.running.first().map { it.title to it.ends })
        // A timer of its own, so ticking the peas doesn't stop it
        repository.tick("tea", listOf("peas-out"), true)
        mine.timers.refresh()
        assertEquals(2, mine.timers.running.first().size)
        // An older version didn't save when a timer was set
        assertNull(quickTimer(9, now).past(Ending.RANG, now).again(now))
    }

    @Test
    fun `only the latest timers are remembered`() = runBlocking {
        repeat(MAX_PAST + 5) { mine.timers.set(quickTimer(5, now, "Timer $it")); mine.timers.cancel(mine.timers.running.first().single()) }
        assertEquals(MAX_PAST, mine.timers.past.first().size)
        assertEquals("Timer ${MAX_PAST + 4}", mine.timers.past.first().first().title)
    }

    @Test
    fun `opening the app long after a timer ran out doesn't set it off`() = runBlocking {
        mine.timers.set(quickTimer(5, now))
        mine.carryOn("18:30")
        assertEquals(0, mine.phone.rings)
        assertNull(mine.phone.wake)
        assertTrue(mine.timers.running.first().isEmpty())
    }

    @Test
    fun `a timer that can't be shown is tried again a minute later, but not for ever`() = runBlocking {
        mine.phone.working = false
        mine.timers.set(quickTimer(5, now))
        mine.carryOn("17:50")
        assertEquals(at("17:51"), mine.phone.wake)
        mine.carryOn("18:01")
        assertNull(mine.phone.wake)
    }

    @Test
    @Decision("A ticked step never rings.")
    fun `ticking the step a timer is for ends it, whichever phone ticks it`() = runBlocking {
        repository.tick("tea", listOf("peas-c0"), true)
        mine.timers.set(offer().full(now))
        theirs.timers.set(offer().full(now))
        theirs.carryOn("18:00")
        assertEquals(1, theirs.phone.showing.size)

        repository.tick("tea", listOf("peas-out"), true)
        mine.carryOn("18:00")
        theirs.timers.refresh()
        assertEquals(0, mine.phone.rings)
        assertTrue(theirs.timers.ringing.value.isEmpty() && theirs.phone.showing.isEmpty())
    }

    @Test
    @Decision("Changing when a step was done moves its time remaining. An x minute alarm stays as it was set.")
    fun `correcting a step's done time moves time remaining, but not an x minute alarm`() = runBlocking {
        repository.tick("tea", listOf("peas-c0"), true)
        mine.timers.set(offer().rest())
        theirs.timers.set(offer().full(now))

        fun time(text: String) = LocalTime.parse(text).toSecondOfDay() / 60
        suspend fun done(text: String) {
            repository.logTime("tea", listOf("peas-c0"), time(text))
            mine.timers.refresh()
            theirs.timers.refresh()
        }
        done("17:50")
        assertEquals(15, offer().minutes)
        assertEquals(at("18:05"), mine.phone.wake)
        assertEquals(at("18:00"), theirs.phone.wake)
        done("17:35")
        assertEquals(15, offer().minutes)
        assertEquals(at("17:50"), mine.phone.wake)
        assertEquals(at("18:00"), theirs.phone.wake)

        // It went on so long ago that it's overdue, so it rings straight away
        done("17:00")
        assertEquals(now, mine.phone.wake)
        mine.timers.ring()
        assertEquals(1, mine.phone.rings)
    }

    @Test
    @Decision("A timer rings only on the phone that set it.")
    fun `nothing about a timer reaches the other phone`() = runBlocking {
        repository.tick("tea", listOf("peas-c0"), true)
        val before = shared.docs.value
        mine.timers.set(offer().full(now))
        mine.carryOn("18:00")
        theirs.carryOn("18:00")
        mine.timers.dismiss()
        assertEquals(1, mine.phone.rings)
        assertEquals(0, theirs.phone.rings)
        assertEquals(before, shared.docs.value)
    }

    // ── Meals set to ring on both phones ──────────────────────────────────

    /** Peas on, with the meal set to ring on both. */
    private suspend fun together(on: Boolean = true) {
        repository.updateMealPlan(repository.data.first().meals.single().copy(ringBoth = on))
        repository.tick("tea", listOf("peas-c0"), true)
    }

    private suspend fun Cook.has() = timers.running.first().map { it.title }
    private suspend fun Cook.recent() = timers.past.first().map { "${it.title}: ${it.text(today, zone)}" }
    private suspend fun bothRefresh() { mine.timers.refresh(); theirs.timers.refresh() }

    @Test
    @Decision("Meals ring on one phone unless they're set to ring on both.")
    fun `a new meal is set to ring on one phone`() = runBlocking {
        assertFalse(repository.data.first().meals.single().ringBoth)
        together()
        assertTrue(repository.data.first().meals.single().ringBoth)
        together(on = false)
        assertFalse(repository.data.first().meals.single().ringBoth)
    }

    @Test
    @Decision("When a meal is set to ring on both phones, a timer set on one rings on both.")
    fun `a timer for a meal that rings on both rings on both, once each`() = runBlocking {
        together()
        mine.timers.set(offer().full(now))
        theirs.timers.refresh()
        assertEquals(at("18:00"), theirs.phone.wake)

        mine.carryOn("18:00")
        theirs.carryOn("18:00")
        assertEquals("Peas done", theirs.phone.showing.single().title)
        // Nobody answers, and neither phone starts again
        mine.timers.unanswered()
        theirs.timers.unanswered()
        mine.carryOn("18:01", "18:05")
        theirs.carryOn("18:01", "18:05")
        assertEquals(1 to 1, mine.phone.rings to theirs.phone.rings)
    }

    @Test
    @Decision("Dismissing a timer that rings on both phones silences the other one too.")
    fun `dismissing on either phone silences the other, or stops it ringing at all`() = runBlocking {
        together()
        mine.timers.set(offer().full(now))
        theirs.timers.refresh()
        mine.carryOn("18:00")
        theirs.carryOn("18:00")
        theirs.timers.dismiss()
        mine.timers.refresh()
        assertTrue(mine.timers.ringing.value.isEmpty() && mine.phone.showing.isEmpty())

        // A phone that's a little late never starts
        now = now.plusSeconds(1)
        mine.timers.set(offer().full(now))
        theirs.timers.refresh()
        mine.carryOn("18:16")
        mine.timers.dismiss()
        theirs.carryOn("18:16")
        assertEquals(1, theirs.phone.rings)
        assertEquals("Peas done: Dismissed on the other phone at 18:16", theirs.recent().first())
    }

    @Test
    fun `dismissing tells the other phone straight away, but only about shared timers`() = runBlocking {
        var sent = 0
        val timers = CookingTimers(mine.phone, repository, sync = { sent++ }, clock = { now })
        timers.set(quickTimer(1, now))
        now = at("17:46")
        timers.ring()
        sent = 0
        timers.dismiss()
        assertEquals(0, sent)
        together()
        timers.set(offer().full(now))
        now = at("18:01")
        timers.ring()
        sent = 0
        timers.dismiss()
        assertEquals(1, sent)
    }

    @Test
    @Decision("Quick timers ring only on the phone that set them.")
    fun `a quick timer stays on its phone, even beside a meal that rings on both`() = runBlocking {
        together()
        val before = shared.docs.value
        mine.timers.set(quickTimer(5, now, "Eggs"))
        bothRefresh()
        assertTrue(theirs.has().isEmpty())
        assertEquals(before, shared.docs.value)
    }

    @Test
    fun `cancelling, renaming and replacing a shared timer happen on both phones`() = runBlocking {
        together()
        mine.timers.set(offer().full(now))
        theirs.timers.refresh()
        theirs.timers.rename(theirs.timers.running.first().single(), "Petits pois")
        bothRefresh()
        assertEquals(listOf("Petits pois"), mine.has())

        now = at("17:47")
        theirs.timers.set(offer().rest())
        bothRefresh()
        assertEquals(1 to 1, mine.has().size to theirs.has().size)
        assertEquals(at("17:55") to at("17:55"), mine.phone.wake to theirs.phone.wake)
        assertEquals(mine.timers.running.first().single().id, theirs.timers.running.first().single().id)

        mine.timers.cancel(mine.timers.running.first().single())
        bothRefresh()
        assertTrue(mine.has().isEmpty() && theirs.has().isEmpty())
        assertEquals(listOf("Peas done: Cancelled at 17:47"), theirs.recent())
        assertNull(theirs.phone.wake)
    }

    @Test
    fun `time remaining moves on both phones when the done time changes`() = runBlocking {
        together()
        mine.timers.set(offer().rest())
        theirs.timers.refresh()
        repository.logTime("tea", listOf("peas-c0"), 17 * 60 + 50)
        bothRefresh()
        assertEquals(at("18:05") to at("18:05"), mine.phone.wake to theirs.phone.wake)
    }

    @Test
    fun `turning the setting on or off part-way changes which phones ring`() = runBlocking {
        together(on = false)
        mine.timers.set(offer().full(now))
        bothRefresh()
        assertTrue(theirs.has().isEmpty())
        together()
        bothRefresh()
        assertEquals(1, theirs.has().size)
        together(on = false)
        bothRefresh()
        assertEquals(1 to 0, mine.has().size to theirs.has().size)
        together()
        bothRefresh()
        assertEquals(1 to 1, mine.has().size to theirs.has().size)
    }

    @Test
    fun `a shared timer that's over doesn't come back when its step is unticked`() = runBlocking {
        together()
        mine.timers.set(offer().full(now))
        repository.tick("tea", listOf("peas-out"), true)
        mine.timers.refresh()
        repository.tick("tea", listOf("peas-out"), false)
        bothRefresh()
        assertTrue(mine.has().isEmpty() && theirs.has().isEmpty())
    }

    @Test
    fun `a phone that opens the app hours later doesn't ring for an old timer`() = runBlocking {
        together()
        mine.timers.set(offer().rest())
        repository.logTime("tea", listOf("peas-c0"), 17 * 60 + 40)
        theirs.carryOn("20:00")
        assertEquals(0, theirs.phone.rings)
        assertTrue(theirs.recent().isEmpty())
    }

    @Test
    @Decision("The app never suggests the other phone will ring until that phone has the timer.")
    fun `a timer says whether the other phone has it`() = runBlocking {
        suspend fun said() = mine.timers.running.first().single().otherPhone(repository.data.first())
        together()
        mine.timers.set(offer().full(now))
        assertEquals("Not on the other phone yet. It needs Kitchen Sync open there.", said())
        theirs.timers.refresh()
        assertEquals("On both phones.", said())
        together(on = false)
        assertNull(said())
    }

    @Test
    fun `saving the timers on a phone and in a backup keeps what each needs`() = runBlocking {
        together()
        mine.timers.set(offer().rest())
        theirs.timers.refresh()
        val saved = theirs.timers.running.first()
        assertEquals(saved, decodeTimers(saved.encode()))
        assertTrue(saved.single().theirs)
        // Timers are for this cook, so a backup leaves them out
        val backup = PlannerJson.parseExport(PlannerJson.export(repository.data.first())).meals.single()
        assertTrue(backup.ringBoth && backup.timers.isEmpty())
        assertTrue(repository.data.first().meals.single().uncooked().let { it.ringBoth && it.timers.isEmpty() })
    }

    @Test
    fun `phones listen from half an hour before a shared meal starts until it's served`() = runBlocking {
        suspend fun listening(time: String) = cookingTogether(repository.data.first(), today.atTime(LocalTime.parse(time))) != null
        assertFalse(listening("17:45"))
        repository.updateMealPlan(repository.data.first().meals.single().copy(ringBoth = true))
        assertEquals(listOf(false, true, true, false), listOf("17:05", "17:15", "19:50", "20:10").map { listening(it) })
        repository.tick("tea", listOf("serve"), true)
        assertFalse(listening("17:45"))
    }

    @Test
    fun `there's never a second timer for one step, wherever on the way it's set`() = runBlocking {
        // On the hob, food is done with nothing to take it out of. Stirred at 10 and 20 of 30 minutes.
        for (method in listOf("hob", "oven")) {
            repository.saveSettings(
                PlannerSettings(methods = listOf(CookMethod("hob", "Hob", MethodKind.HOB), CookMethod("oven", "Oven", MethodKind.OVEN))),
            )
            repository.saveFood(Food("peas", "Peas", cook = listOf(CookStep(method, 30.0, temp = "200")), special = listOf(SpecialStep("Stir", 2, SpecialFrom.TIMES))))
            repository.restart(repository.data.first().meals.single())
            now = at("17:25")
            suspend fun offered() = offers().notAlreadyTimed(mine.timers.running.first()).map { it.from to it.title }

            repository.tick("tea", listOf("peas-c0"), true)
            val whole = offers().last()
            mine.timers.set(whole.rest())
            repository.tick("tea", listOf("peas-s0-1"), true)
            // The next stir, and the one already running where it was set
            assertEquals(listOf(listOf("peas-s0-1") to "Peas: stir", whole.from to whole.title).toSet(), offered().toSet())
            repository.tick("tea", listOf("peas-s0-2"), true)
            assertEquals(listOf(whole.from to whole.title), offered())

            // Set from the last stir instead, it takes over
            val last = offers().single { it.from == listOf("peas-s0-2") }
            assertEquals(whole.title, last.title)
            mine.timers.set(last.full(now))
            assertEquals(last.from, mine.timers.running.first().single().from)
            assertEquals(listOf(last.from to last.title), offered())

            // Once it's cancelled, either will do
            mine.timers.cancel(mine.timers.running.first().single())
            assertEquals(2, offered().size)
        }
    }

    @Test
    fun `the oven being hot and food being ready to go in it are timed apart`() = runBlocking {
        repository.saveSettings(PlannerSettings(methods = listOf(CookMethod("oven", "Oven", MethodKind.OVEN))))
        repository.saveFood(
            Food("peas", "Peas", prep = listOf(PrepStep("Defrost", 40.0, wait = true)), cook = listOf(CookStep("oven", 15.0, temp = "200"))),
        )
        repository.tick("tea", listOf("peas-w0"), true)
        repository.tick("tea", listOf("heat0"), true)
        offers().forEach { mine.timers.set(it.full(now)) }
        assertEquals(2, offers().size)
        assertEquals(2, offers().notAlreadyTimed(mine.timers.running.first()).size)
        assertEquals(2, mine.timers.running.first().size)
    }

    @Test
    fun `phones that time the end of cooking from different steps end up with one timer`() = runBlocking {
        repository.saveFood(Food("peas", "Peas", cook = listOf(CookStep("hob", 30.0)), special = listOf(SpecialStep("Stir", 8, SpecialFrom.START))))
        together()
        now = at("17:25")
        mine.timers.set(offers().last().rest())
        repository.tick("tea", listOf("peas-s0"), true)
        now = at("17:33")
        theirs.timers.set(offers().single { it.from == listOf("peas-s0") }.rest())
        bothRefresh()
        assertEquals(1 to 1, mine.has().size to theirs.has().size)
        assertEquals(theirs.timers.running.first().single().id, mine.timers.running.first().single().id)
    }

    @Test
    fun `turning ring on both off while both phones ring still lets one Dismiss quiet both`() = runBlocking {
        together()
        mine.timers.set(offer().full(now))
        theirs.timers.refresh()
        mine.carryOn("18:00")
        theirs.carryOn("18:00")
        together(on = false)
        bothRefresh()
        assertEquals(1 to 1, mine.timers.ringing.value.size to theirs.timers.ringing.value.size)
        mine.timers.dismiss()
        theirs.timers.refresh()
        assertTrue(theirs.timers.ringing.value.isEmpty() && theirs.phone.showing.isEmpty())
    }
}
