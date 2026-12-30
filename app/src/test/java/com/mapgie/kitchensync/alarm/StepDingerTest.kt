package com.mapgie.kitchensync.alarm

import com.mapgie.kitchensync.data.model.CookMethod
import com.mapgie.kitchensync.data.model.CookStep
import com.mapgie.kitchensync.data.model.Food
import com.mapgie.kitchensync.data.model.Meal
import com.mapgie.kitchensync.data.model.MealItem
import com.mapgie.kitchensync.data.model.MethodKind
import com.mapgie.kitchensync.data.model.PlannerSettings
import com.mapgie.kitchensync.data.planner.FakeDao
import com.mapgie.kitchensync.data.planner.PlannerRepository
import com.mapgie.kitchensync.decisions.Decision
import com.mapgie.kitchensync.decisions.ProtectsDecisions
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

/** Two phones cooking peas and corn on the hob for 18:00. Peas go on at 17:40, and corn at 17:43. */
class StepDingerTest {

    @get:Rule
    val decisions = ProtectsDecisions()

    private val today = LocalDate.of(2026, 6, 10)
    private val zone = ZoneId.systemDefault()
    private var now = at("17:30")
    private val repository = PlannerRepository(FakeDao())
    private val tea = Meal("tea", "Tea", date = "$today", serve = "18:00", items = listOf(MealItem("peas"), MealItem("corn")))

    private val both = setOf("peas-c0", "corn-c0")

    private inner class Phone : DingPhone {
        override val on = MutableStateFlow(emptySet<StepDing>())
        val before = MutableStateFlow(Duration.ofSeconds(5))
        override suspend fun change(change: (Set<StepDing>) -> Set<StepDing>) { on.value = change(on.value) }
        var alarm: Pair<Instant, Instant>? = null
        override fun wakeAt(at: Instant?, due: Instant?) { alarm = if (at == null || due == null) null else at to due }
        val dings = mutableListOf<String>()
        override suspend fun ding() { dings += now.atZone(zone).toLocalTime().toString() }

        var ringing = false
        var whileWaiting: suspend () -> Unit = {}
        val dinger = StepDinger(this, repository, sync = {}, isRinging = { ringing }, before = before, clock = { now }, pause = { now = now.plusMillis(it); whileWaiting() })

        /** Lets every alarm go off until [time], each [late]. */
        suspend fun carryOn(time: String, late: Duration = Duration.ZERO) {
            repeat(50) {
                dinger.refresh()
                val (wake, due) = alarm?.takeIf { it.first <= at(time) } ?: return@repeat
                now = maxOf(now, wake.plus(late))
                dinger.wake(due)
            }
            now = maxOf(now, at(time))
        }
    }

    private val mine = Phone()
    private val theirs = Phone()

    private fun at(time: String): Instant = today.atTime(LocalTime.parse(time)).atZone(zone).toInstant()

    @Before
    fun planTea() = runBlocking {
        repository.saveSettings(PlannerSettings(methods = listOf(CookMethod("hob", "Hob", MethodKind.HOB))))
        repository.saveFood(Food("peas", "Peas", cook = listOf(CookStep("hob", 15.0))))
        repository.saveFood(Food("corn", "Corn", cook = listOf(CookStep("hob", 10.0))))
        repository.addMeal(tea)
    }

    @Test
    @Decision("A step whose bell is on plays a single ding just before it, 5 seconds unless changed in Settings.")
    fun `each step with its bell on dings once, 5 seconds before it`() = runBlocking {
        mine.dinger.turn(true, tea, both, today)
        mine.carryOn("19:00")
        assertEquals(listOf("17:39:55", "17:42:55"), mine.dings)
        assertNull(mine.alarm)
    }

    @Test
    fun `nothing dings until a bell is tapped, and then only on that phone`() = runBlocking {
        mine.dinger.turn(true, tea, both, today)
        theirs.dinger.refresh()
        assertNull(theirs.alarm)
        mine.dinger.turn(false, tea, both, today)
        assertNull(mine.alarm)
        assertTrue(mine.on.value.isEmpty())
    }

    @Test
    fun `tapping bells part-way doesn't ding for what has passed`() = runBlocking {
        now = at("17:40:02")
        mine.dinger.turn(true, tea, both, today)
        mine.carryOn("17:44")
        assertEquals(listOf("17:42:55"), mine.dings)
    }

    @Test
    fun `a step ticked or skipped before its ding stays quiet, even in the last seconds`() = runBlocking {
        mine.dinger.turn(true, tea, both, today)
        mine.whileWaiting = { repository.tick("tea", listOf("peas-c0"), true) }
        mine.carryOn("17:41")
        assertTrue(mine.dings.isEmpty())
    }

    @Test
    fun `turning it off in the last seconds stops the ding`() = runBlocking {
        mine.dinger.turn(true, tea, both, today)
        mine.whileWaiting = { mine.dinger.turn(false, tea, both, today) }
        mine.carryOn("17:41")
        assertTrue(mine.dings.isEmpty())
    }

    @Test
    fun `moving dinner moves the ding, and the old time stays quiet`() = runBlocking {
        mine.dinger.turn(true, tea, both, today)
        val (_, old) = mine.alarm!!
        repository.setServe("tea", "18:10")
        now = at("17:39:50")
        mine.dinger.wake(old)
        assertTrue(mine.dings.isEmpty())
        mine.carryOn("17:51")
        assertEquals(listOf("17:49:55"), mine.dings)
    }

    @Test
    fun `an alarm delivered twice dings once`() = runBlocking {
        mine.dinger.turn(true, tea, both, today)
        val (wake, due) = mine.alarm!!
        now = wake
        mine.dinger.wake(due)
        mine.dinger.wake(due)
        assertEquals(1, mine.dings.size)
    }

    @Test
    fun `an alarm a few seconds late still dings on time, and one far too late doesn't ding`() = runBlocking {
        mine.dinger.turn(true, tea, both, today)
        mine.carryOn("17:41", late = Duration.ofSeconds(4))
        assertEquals(listOf("17:39:55"), mine.dings)
        mine.carryOn("17:44", late = Duration.ofMinutes(1))
        assertEquals(1, mine.dings.size)
    }

    @Test
    fun `a ringing timer isn't dinged over, and later steps still ding`() = runBlocking {
        mine.dinger.turn(true, tea, both, today)
        mine.ringing = true
        mine.carryOn("17:41")
        mine.ringing = false
        mine.carryOn("17:44")
        assertEquals(listOf("17:42:55"), mine.dings)
    }

    @Test
    fun `each bell is only for its own step`() = runBlocking {
        mine.dinger.turn(true, tea, both, today)
        mine.dinger.turn(false, tea, setOf("peas-c0"), today)
        mine.carryOn("19:00")
        assertEquals(listOf("17:42:55"), mine.dings)
    }

    @Test
    fun `two steps due together share one ding`() = runBlocking {
        repository.addMeal(tea.copy(id = "supper"))
        listOf(tea, tea.copy(id = "supper")).forEach { mine.dinger.turn(true, it, setOf("peas-c0"), today) }
        mine.carryOn("19:00")
        assertEquals(1, mine.dings.size)
    }

    @Test
    fun `how long before can be changed, even with a bell already on`() = runBlocking {
        mine.dinger.turn(true, tea, both, today)
        mine.before.value = Duration.ofMinutes(2)
        mine.carryOn("19:00")
        assertEquals(listOf("17:38", "17:41"), mine.dings)
    }

    @Test
    fun `a meal without a date dings only on the day its bell was tapped`() = runBlocking {
        repository.addMeal(tea.copy(id = "any", date = ""))
        val any = repository.data.first().meals.single { it.id == "any" }
        mine.dinger.turn(true, any, both, today)
        assertTrue(mine.on.value.isOn(any, both, today) && !mine.on.value.isOn(any, both, today.plusDays(1)))
        mine.carryOn("19:00")
        assertEquals(2, mine.dings.size)
        now = now.plus(Duration.ofDays(2))
        mine.dinger.refresh()
        assertNull(mine.alarm)
        assertTrue(mine.on.value.isEmpty())
    }

    @Test
    fun `what's turned on is saved and read back`() {
        val ding = StepDing("a-meal", "a food-c0", today)
        assertEquals(ding, StepDing.decode(ding.encode()))
        assertNull(StepDing.decode("nonsense"))
    }
}
