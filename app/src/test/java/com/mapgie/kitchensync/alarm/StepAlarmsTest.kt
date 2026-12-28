package com.mapgie.kitchensync.alarm

import com.mapgie.kitchensync.data.model.CookMethod
import com.mapgie.kitchensync.data.model.CookStep
import com.mapgie.kitchensync.data.model.Food
import com.mapgie.kitchensync.data.model.Kitchen
import com.mapgie.kitchensync.data.model.Meal
import com.mapgie.kitchensync.data.model.MealItem
import com.mapgie.kitchensync.data.model.MethodKind
import com.mapgie.kitchensync.data.model.PlannerData
import com.mapgie.kitchensync.data.model.PlannerSettings
import com.mapgie.kitchensync.data.model.PrepStep
import com.mapgie.kitchensync.data.model.SpecialFrom
import com.mapgie.kitchensync.data.model.SpecialStep
import com.mapgie.kitchensync.decisions.Decision
import com.mapgie.kitchensync.decisions.ProtectsDecisions
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

/** When alarms ring. Potatoes go in at 17:15, get turned at 17:35 and come out at 17:55, for serving at 18:00. */
class StepAlarmsTest {

    @get:Rule
    val decisions = ProtectsDecisions()

    private val zone = ZoneId.of("Europe/London")
    private val today = LocalDate.of(2026, 6, 10)
    private val settings = PlannerSettings(
        methods = listOf(CookMethod("oven", "Oven", MethodKind.OVEN)),
        kitchen = Kitchen(preheat = 20, plate = 5),
    )
    private val potatoes = Food(
        "potatoes", "Potatoes",
        cook = listOf(CookStep("oven", 40.0, temp = "200")),
        special = listOf(SpecialStep("Turn", from = SpecialFrom.HALF)),
    )
    private val dinner = Meal("m", "Dinner", date = "2026-06-10", serve = "18:00", items = listOf(MealItem("potatoes")))

    private fun at(time: String, day: LocalDate = today): Instant = day.atTime(LocalTime.parse(time)).atZone(zone).toInstant()
    private fun time(at: Instant?) = at?.atZone(zone)?.toLocalTime()?.toString()

    private fun steps(meal: Meal = dinner, food: Food = potatoes) =
        stepAlarms(PlannerData(settings, listOf(food), listOf(meal)), today, zone)

    private fun List<StepAlarm>.timeOf(key: String) = time(single { key in it.keys }.at)

    private fun plan(now: String, meal: Meal = dinner, memory: AlarmMemory = AlarmMemory()) =
        alarmPlan(steps(meal), memory, at(now))

    private fun AlarmPlan.dueKeys() = due.flatMap { it.keys }

    // What gets an alarm

    @Test
    fun `every step in the plan has an alarm, and so does serving`() {
        assertEquals(listOf("17:15", "17:35", "17:55", "18:00"), steps().filter { "heat0" !in it.keys }.map { time(it.at) })
        assertEquals("16:55", steps().timeOf("heat0"))
    }

    @Test
    @Decision("A ticked step never rings.")
    fun `a ticked step has no alarm`() {
        val ticked = dinner.copy(ticks = mapOf("heat0" to true, "potatoes-c0" to true))
        assertFalse(steps(ticked).any { "potatoes-c0" in it.keys || "heat0" in it.keys })
    }

    @Test
    fun `entering a later time moves the steps after it, and serving`() {
        val late = dinner.copy(log = mapOf("potatoes-c0" to 17 * 60 + 25), ticks = mapOf("potatoes-c0" to true))
        assertEquals("17:45", steps(late).timeOf("potatoes-s0"))
        assertEquals("18:05", steps(late).timeOf("potatoes-out"))
        assertEquals("18:10", steps(late).timeOf("serve"))
    }

    @Test
    fun `entering an earlier time brings the steps after it forward`() {
        val early = dinner.copy(log = mapOf("potatoes-c0" to 17 * 60 + 5), ticks = mapOf("potatoes-c0" to true))
        assertEquals("17:45", steps(early).timeOf("potatoes-out"))
    }

    @Test
    fun `meals with no date, and meals before yesterday, have no alarms`() {
        assertTrue(steps(dinner.copy(date = "")).isEmpty())
        assertTrue(steps(dinner.copy(date = "2026-06-08")).isEmpty())
    }

    @Test
    fun `steps before midnight belong to the evening before a meal served after it`() {
        val late = steps(dinner.copy(date = "2026-06-11", serve = "00:10"))
        assertEquals(at("23:25"), late.single { "potatoes-c0" in it.keys }.at)
    }

    @Test
    fun `prep to do first has one alarm, until any of it is ticked`() {
        val chopped = potatoes.copy(prep = listOf(PrepStep("Peel", 10.0), PrepStep("Chop", 5.0)))
        val start = steps(food = chopped).single { "potatoes-p0" in it.keys }
        assertEquals("16:40", time(start.at))
        assertFalse(start.canTick)
        assertFalse(steps(dinner.copy(ticks = mapOf("potatoes-p0" to true)), chopped).any { "potatoes-p1" in it.keys })
    }

    // When it rings

    @Test
    fun `the next alarm is the next step`() {
        val plan = plan("17:26")
        assertEquals("17:35", time(plan.nextRing))
        assertTrue(plan.due.isEmpty())
    }

    @Test
    fun `a step rings once`() {
        val rung = AlarmMemory().afterRinging(plan("17:35").due, at("17:35"))
        assertEquals(listOf("potatoes-s0"), plan("17:35").dueKeys())
        assertTrue(plan("17:36", memory = rung).due.isEmpty())
        assertEquals("17:55", time(plan("17:36", memory = rung).nextRing))
    }

    @Test
    fun `a step that has rung rings again if the plan moves it later`() {
        val rung = AlarmMemory().afterRinging(plan("17:55").due, at("17:55"))
        val late = dinner.copy(log = mapOf("potatoes-c0" to 17 * 60 + 25), ticks = mapOf("potatoes-c0" to true, "potatoes-s0" to true))
        assertEquals("18:05", time(plan("17:56", late, rung).nextRing))
    }

    @Test
    @Decision("A ticked step never rings.")
    fun `a ticked step never rings again, even if serving moves later`() {
        val rung = AlarmMemory().afterRinging(plan("17:35").due, at("17:35"))
        val later = dinner.copy(serve = "18:30", ticks = mapOf("potatoes-s0" to true))
        assertFalse(steps(later).any { "potatoes-s0" in it.keys })
        assertFalse("potatoes-s0" in plan("18:05", later, rung).dueKeys())
    }

    @Test
    fun `an alarm that couldn't be delivered is tried again a minute later`() {
        val plan = plan("17:35")
        assertEquals("17:36", time(plan.ringAt(at("17:35"), failed = true)))
        assertEquals("17:35", time(plan.ringAt(at("17:35"))))
        assertEquals(listOf("potatoes-s0"), plan("17:36").dueKeys())
    }

    @Test
    fun `a step brought forward past now rings straight away`() {
        val early = dinner.copy(log = mapOf("potatoes-c0" to 16 * 60 + 50), ticks = mapOf("potatoes-c0" to true, "potatoes-s0" to true))
        assertEquals(listOf("potatoes-out"), plan("17:32", early).dueKeys())
    }

    @Test
    fun `steps missed while the phone was off ring within ten minutes and not after`() {
        assertEquals(listOf("potatoes-c0"), plan("17:22").dueKeys())
        assertTrue(plan("17:26").due.isEmpty())
    }

    @Test
    fun `snoozing rings again when asked, unless the step gets done`() {
        val ids = plan("17:35").due.flatMap { it.ids }
        val snoozed = AlarmMemory().afterRinging(plan("17:35").due, at("17:35")).snooze(ids, at("17:37"))
        assertEquals("17:37", time(plan("17:36", memory = snoozed).nextRing))
        assertEquals(listOf("potatoes-s0"), plan("17:37", memory = snoozed).dueKeys())
        assertTrue(plan("17:37", dinner.copy(ticks = mapOf("potatoes-s0" to true)), snoozed).due.isEmpty())
        assertEquals("17:55", time(plan("17:38", memory = snoozed.afterRinging(plan("17:37", memory = snoozed).due, at("17:37"))).nextRing))
    }

    // Looking for changes from the other phone

    @Test
    fun `a sleeping phone starts checking an hour before cooking, then every five minutes`() {
        assertEquals("15:55", time(plan("09:00").nextCheck))
        assertEquals("16:05", time(plan("16:00").nextCheck))
    }

    @Test
    fun `there's no separate check when an alarm is about to do it, or once dinner is served`() {
        assertNull(plan("17:52").nextCheck)
        assertNull(plan("19:00").nextCheck)
    }

    // What it says

    @Test
    fun `steps due together share one alarm`() {
        val both = alertFor(steps().filter { "potatoes-out" in it.keys || "serve" in it.keys })
        assertEquals("2 things to do now", both.title)
        assertEquals("• Potatoes out\n• Serve up", both.text)
    }

    @Test
    fun `done ticks the right steps in the right meal`() {
        val alert = alertFor(steps().filter { "potatoes-out" in it.keys || "serve" in it.keys })
        assertEquals(mapOf("m" to listOf("potatoes-out", "serve")), keysByMeal(alert.tickIds))
    }

    @Test
    fun `what has rung survives a restart`() {
        val memory = AlarmMemory(mapOf("m\nserve" to at("18:00")), mapOf("m\nheat0" to at("17:00")))
        assertEquals(memory, AlarmMemory.decode(memory.encode()))
        assertEquals(AlarmMemory(), AlarmMemory.decode(null))
        assertEquals(AlarmMemory(), AlarmMemory.decode("not json"))
    }
}
