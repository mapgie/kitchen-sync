package com.mapgie.kitchensync.alarm

import com.mapgie.kitchensync.data.model.PlannerData
import com.mapgie.kitchensync.data.planner.PlannerRepository
import com.mapgie.kitchensync.data.preferences.AppPreferences
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import java.time.Instant
import java.time.ZoneId

/**
 * Keeps this phone's alarms in step with the plan.
 *
 * Each phone works out its own alarms from the shared ticks and times. Ticking a step off
 * stops it ringing on both, because it's done. Stopping an alarm only quietens this phone.
 *
 * [preferences] are this phone's own. [shared] says whether there may be another phone, and
 * [sync] swaps changes with it. Everything that touches Android goes through [phone], so
 * CookingAlarmsTest can cook with two of them.
 */
class CookingAlarms(
    private val phone: AlarmPhone,
    private val repository: PlannerRepository,
    private val preferences: Flow<AppPreferences>,
    shared: Flow<Boolean>,
    private val sync: suspend () -> Unit,
    private val clock: () -> Instant = Instant::now,
) {
    private val lock = Mutex()

    private data class Situation(val data: PlannerData, val on: Boolean, val shared: Boolean)

    private val situation = combine(repository.data, preferences.map { it.alarmsOn }, shared, ::Situation)
        .distinctUntilChanged()

    /** Runs for as long as the app does, resetting the alarms whenever anything changes. */
    suspend fun follow() = situation.collect { now ->
        phone.checkRegularly(now.on && now.shared)
        lock.withLock { set(now) }
    }

    /** Rings whatever is due, having first asked whether the other phone has changed anything. */
    suspend fun ring() {
        withTimeoutOrNull(ASK_FOR_MS) { sync() }
        lock.withLock {
            val now = situation.first()
            val due = alarmPlan(steps(now), phone.readMemory(), clock()).due
            // Only what really rang counts as rung. Anything else is tried again, and a failure
            // must never stop the next alarm being set.
            val rang = due.isNotEmpty() && phone.deliver(alertFor(due), style())
            if (rang) phone.writeMemory(phone.readMemory().afterRinging(due, clock()))
            set(now, failed = due.isNotEmpty() && !rang)
        }
    }

    /** Sets the alarms again after a restart, then once more with anything new from the other phone. */
    suspend fun refresh() {
        lock.withLock { set(situation.first()) }
        sync()
        lock.withLock { set(situation.first()) }
    }

    /** Ticks the steps off, here and on the other phone. Saved first: if that fails, it goes on ringing. */
    suspend fun done(alert: Alert, onSaved: () -> Unit = {}) {
        keysByMeal(alert.tickIds).forEach { (meal, keys) -> repository.tick(meal, keys, true) }
        phone.clear(alert)
        onSaved()
        withTimeoutOrNull(ASK_FOR_MS) { sync() }
    }

    suspend fun snooze(alert: Alert, onSaved: () -> Unit = {}) {
        lock.withLock {
            phone.writeMemory(phone.readMemory().snooze(alert.ids, clock().plus(SNOOZE)))
            set(situation.first())
        }
        phone.clear(alert)
        onSaved()
    }

    /** Quietens this phone. The step is still to do, and the other phone goes on ringing. */
    fun stop(alert: Alert) = phone.clear(alert)

    suspend fun ringTest() {
        phone.deliver(Alert(emptyList(), emptyList(), "Test alarm", "This is how a cooking step will sound.", clock()), style())
    }

    fun testIn(seconds: Long) = phone.testAt(clock().plusSeconds(seconds))

    private suspend fun style() = AlarmStyle.of(preferences.first().alarmStyle)

    private fun steps(now: Situation): List<StepAlarm> {
        val zone = ZoneId.systemDefault()
        return if (now.on) stepAlarms(now.data, clock().atZone(zone).toLocalDate(), zone) else emptyList()
    }

    private suspend fun set(now: Situation, failed: Boolean = false) {
        val steps = steps(now)
        val plan = alarmPlan(steps, phone.readMemory(), clock())
        phone.ringAt(plan.ringAt(clock(), failed))
        phone.checkAt(plan.nextCheck.takeIf { now.shared })
        phone.clearFinished(steps.flatMapTo(HashSet()) { it.ids })
    }

    private companion object {
        /** Android gives an alarm about ten seconds, and the ring itself shouldn't wait long. */
        const val ASK_FOR_MS = 4_000L
    }
}
