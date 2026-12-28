package com.mapgie.kitchensync.alarm

import com.mapgie.kitchensync.data.db.dao.PlannerDocDao
import com.mapgie.kitchensync.data.db.entities.PlannerDoc
import com.mapgie.kitchensync.data.model.CookMethod
import com.mapgie.kitchensync.data.model.CookStep
import com.mapgie.kitchensync.data.model.Food
import com.mapgie.kitchensync.data.model.Meal
import com.mapgie.kitchensync.data.model.MealItem
import com.mapgie.kitchensync.data.model.MethodKind
import com.mapgie.kitchensync.data.model.PlannerSettings
import com.mapgie.kitchensync.data.planner.FakeDao
import com.mapgie.kitchensync.data.planner.PlannerRepository
import com.mapgie.kitchensync.data.preferences.AppPreferences
import com.mapgie.kitchensync.decisions.Decision
import com.mapgie.kitchensync.decisions.ProtectsDecisions
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

/** Two phones cooking the same dinner. Peas go on at 17:50 and come off at 18:00. */
class CookingAlarmsTest {

    @get:Rule
    val decisions = ProtectsDecisions()

    private class FakePhone : AlarmPhone {
        var saved = AlarmMemory()
        var nextRing: Instant? = null
        var notificationsOn = true
        val rang = mutableListOf<Alert>()
        val showing = mutableListOf<Alert>()

        override suspend fun readMemory() = saved
        override suspend fun writeMemory(memory: AlarmMemory) { saved = memory }
        override fun ringAt(at: Instant?) { nextRing = at }
        override fun checkAt(at: Instant?) = Unit
        override fun testAt(at: Instant) = Unit
        override fun checkRegularly(needed: Boolean) = Unit
        override fun deliver(alert: Alert, style: AlarmStyle): Boolean {
            if (notificationsOn) { rang += alert; showing += alert }
            return notificationsOn
        }
        override fun clear(alert: Alert) { showing -= alert }
        override fun clearFinished(left: Set<String>) { showing.removeAll { alert -> alert.ids.none { it in left } } }
    }

    private var now = at("17:50")

    /** What sharing sends between the phones. */
    private val shared = FakeDao()
    private var saving = true
    private val repository = PlannerRepository(object : PlannerDocDao by shared {
        override suspend fun change(collection: String, id: String, change: (PlannerDoc?) -> PlannerDoc?) {
            check(saving) { "The disk is full" }
            shared.change(collection, id, change)
        }
    })

    private inner class Cook {
        val phone = FakePhone()
        val preferences = MutableStateFlow(AppPreferences())
        val alarms = CookingAlarms(phone, repository, preferences, flowOf(true), sync = {}, clock = { now })
    }

    private val mine = Cook()
    private val theirs = Cook()

    private fun at(time: String): Instant =
        LocalDate.of(2026, 6, 10).atTime(LocalTime.parse(time)).atZone(ZoneId.systemDefault()).toInstant()

    @Before
    fun planDinner() = runBlocking {
        repository.saveSettings(PlannerSettings(methods = listOf(CookMethod("hob", "Hob", MethodKind.HOB))))
        repository.saveFood(Food("peas", "Peas", cook = listOf(CookStep("hob", 10.0))))
        repository.addMeal(Meal("tea", "Tea", date = "2026-06-10", serve = "18:00", items = listOf(MealItem("peas"))))
        now = steps().first().at
    }

    private fun steps(): List<StepAlarm> = runBlocking {
        stepAlarms(repository.data.first(), LocalDate.of(2026, 6, 10), ZoneId.systemDefault())
    }

    @Test
    @Decision("Each phone rings for itself. Alarms are not shared.")
    fun `ringing, stopping and snoozing on one phone change nothing on the other`() = runBlocking {
        val before = shared.docs.value

        mine.alarms.ring()
        mine.alarms.stop(mine.phone.rang.single())
        mine.alarms.snooze(mine.phone.rang.single())
        assertTrue(mine.phone.showing.isEmpty())
        assertEquals("nothing about alarms may be shared", before, shared.docs.value)

        theirs.alarms.ring()
        assertEquals(mine.phone.rang, theirs.phone.showing)
    }

    @Test
    @Decision("Each phone rings for itself. Alarms are not shared.")
    fun `switching alarms off on one phone leaves the other ringing`() = runBlocking {
        val before = shared.docs.value
        mine.preferences.value = AppPreferences(alarmsOn = false)

        mine.alarms.ring()
        assertTrue(mine.phone.rang.isEmpty())
        assertNull(mine.phone.nextRing)
        assertEquals("the switch may not be shared", before, shared.docs.value)

        theirs.alarms.ring()
        assertEquals(1, theirs.phone.rang.size)
        assertNotNull(theirs.phone.nextRing)
    }

    @Test
    @Decision("A ticked step never rings.")
    fun `Done on one phone stops that step ringing on both`() = runBlocking {
        mine.alarms.ring()
        mine.alarms.done(mine.phone.rang.single())

        theirs.alarms.ring()
        assertTrue(theirs.phone.rang.isEmpty())
        mine.alarms.ring()
        assertEquals(1, mine.phone.rang.size)
    }

    @Test
    fun `an alarm that couldn't be shown is kept for a minute later`() = runBlocking {
        mine.phone.notificationsOn = false
        mine.alarms.ring()
        assertEquals(AlarmMemory(), mine.phone.saved)
        assertEquals(now.plusSeconds(60), mine.phone.nextRing)
    }

    @Test
    fun `an alarm goes on ringing if Done can't be saved`() {
        runBlocking { mine.alarms.ring() }
        saving = false
        assertThrows(IllegalStateException::class.java) { runBlocking { mine.alarms.done(mine.phone.rang.single()) } }
        assertEquals(mine.phone.rang, mine.phone.showing)
    }
}
