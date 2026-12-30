package com.mapgie.kitchensync.ui.screens.cook

import com.mapgie.kitchensync.data.model.Meal
import com.mapgie.kitchensync.engine.JobKind
import com.mapgie.kitchensync.engine.MealPlan
import com.mapgie.kitchensync.engine.PlanJob
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/** What the top of the Cook screen says to do. Dinner is at 18:00, with jobs at 16:30, 17:30 (two) and 17:50. */
class ProgressTest {
    private val today = LocalDate.of(2026, 1, 3)
    private val dinner = Meal("dinner", "Dinner", "2026-01-03", "18:00")
    private val heat = job("heat", 90)
    private val pie = job("pie", 30)
    private val peas = job("peas", 30)
    private val out = job("out", 10)
    private val plan = plan(heat, pie, peas, out)

    private fun job(key: String, before: Int) = PlanJob(listOf(key), before, key, "", JobKind.DO, null, false)
    private fun plan(vararg jobs: PlanJob) =
        MealPlan(jobs.toList(), emptyList(), emptyList(), emptyList(), 0, emptyList(), 90, 0, 0, emptyList(), 18 * 60)

    private fun at(hour: Int, minute: Int, vararg done: PlanJob) =
        progress(plan, dinner.copy(ticks = done.flatMap { it.keys }.associateWith { true }), today.atTime(hour, minute))

    @Test
    fun `before cooking starts it shows the first job and when`() {
        val early = at(12, 0)
        assertNull(early.left)
        assertEquals(Moment("First at 16:30", listOf(heat)), early.main)
        assertEquals(Moment("Then at 17:30", listOf(pie, peas)), early.then)
        assertEquals("First, Sat 3 Jan at 16:30", progress(plan, dinner, today.minusDays(1).atTime(12, 0)).main?.label)
    }

    @Test
    fun `a job is now from its time until it is ticked`() {
        assertEquals(Moment("Now", listOf(heat), due = true), at(16, 30).main)
        assertEquals(Moment("Now, since 16:30", listOf(heat), due = true), at(16, 50).main)
        assertEquals(Moment("Next, in 40 min", listOf(pie, peas)), at(16, 50).then)
    }

    @Test
    fun `once it is ticked the next job takes its place`() {
        val ticked = at(16, 30, heat)
        assertEquals(Moment("Next, in 1 hr", listOf(pie, peas)), ticked.main)
        assertEquals(Moment("Then at 17:50", listOf(out)), ticked.then)
    }

    @Test
    fun `an unticked job gives way when the next one is due`() {
        assertEquals(listOf(pie, peas), at(17, 30).main?.jobs)
    }

    @Test
    fun `jobs at the same time are shown together, and only those not done`() {
        assertEquals(listOf(peas), at(17, 32, pie).main?.jobs)
        assertEquals("Next, in 18 min", at(17, 32, pie, peas).main?.label)
    }

    @Test
    fun `a skipped job is neither now nor next, and gives way to nothing`() {
        fun skipping(hour: Int, minute: Int, vararg jobs: PlanJob) =
            progress(plan, dinner.copy(skips = jobs.flatMap { it.keys }.associateWith { true }), today.atTime(hour, minute))
        assertEquals(listOf(pie, peas), skipping(16, 30, heat).main?.jobs)
        assertEquals(listOf(peas), skipping(17, 30, pie).main?.jobs)
        // Still time to preheat, though the skipped jobs' time has come
        assertEquals(Moment("Now, since 16:30", listOf(heat), due = true), skipping(17, 35, pie, peas).main)
        assertEquals("Everything’s done. Serve up in 10 min.", skipping(17, 50, heat, pie, peas, out).note)
    }

    @Test
    fun `it says when to serve, even if everything was ticked early`() {
        assertEquals("Everything’s done. Serve up in 5 min.", at(17, 55, heat, pie, peas, out).note)
        assertEquals("Serving time was 18:00.", at(21, 0).note)
    }

    @Test
    fun `once a meal is ready and every step is done, there's nothing left to say`() {
        listOf(at(18, 0, heat, pie, peas, out), at(18, 1, heat, pie, peas, out)).forEach {
            assertNull(it.note)
            assertNull(it.main)
            assertTrue(it.served)
        }
        assertEquals("Serving time was 18:00.", at(18, 1, heat).note)
    }

    @Test
    fun `a meal with no jobs asks for foods`() {
        assertEquals("Add some foods to this meal.", progress(plan(), dinner, today.atTime(12, 0)).note)
    }

    @Test
    fun `food moved past serving is still shown once everyone's been served`() {
        val gravy = job("gravy", -10)
        fun after(minute: Int, vararg done: PlanJob) = progress(plan(heat, pie, peas, out, gravy), dinner.copy(ticks = (listOf(heat, pie, peas, out) + done).flatMap { it.keys }.associateWith { true }), today.atTime(18, minute))
        assertEquals(listOf(gravy), after(5).main?.jobs)
        assertEquals(listOf(gravy), after(12).main?.jobs)
        assertNull(after(12, gravy).left)
        assertNull("nobody ticked it", after(55).left)
    }

    @Test
    fun `it's time to say how a meal was once every step is done, or serving time has passed for one that was begun`() {
        assertFalse(at(17, 50, heat, pie, peas).served)
        assertTrue(at(18, 0, heat, pie, peas, out).served)
        assertTrue(at(18, 1, heat).served)
        assertFalse("nobody has begun", at(18, 1).served)
    }

    @Test
    fun `after Not now it isn't asked about again, unless it has stars or a photo already`() {
        val rating = Rating("dinner") {}
        assertFalse(rating.asks(dinner, hasPhoto = false))
        assertTrue(rating.asks(dinner, hasPhoto = true))
        assertTrue(rating.asks(dinner.copy(stars = 3), hasPhoto = false))
        assertTrue(rating.asks(dinner.copy(id = "lunch"), hasPhoto = false))
    }
}
