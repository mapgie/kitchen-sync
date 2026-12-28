package com.mapgie.kitchensync.alarm

import android.content.Context
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.mapgie.kitchensync.data.model.PlannerData
import com.mapgie.kitchensync.data.planner.PlannerRepository
import com.mapgie.kitchensync.data.preferences.AppPreferencesStore
import com.mapgie.kitchensync.data.sharing.KitchenSharing
import com.mapgie.kitchensync.data.sharing.SharingState
import com.mapgie.kitchensync.notification.NotificationHelper
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.concurrent.TimeUnit

/**
 * Keeps this phone's alarms in step with the plan.
 *
 * Each phone works out its own alarms from the shared ticks and times. Ticking a step off
 * stops it ringing on both, because it's done. Stopping an alarm only quietens this phone.
 */
class CookingAlarms(
    private val context: Context,
    private val repository: PlannerRepository,
    private val sharing: KitchenSharing,
    private val preferences: AppPreferencesStore,
) {
    private val memory = AlarmMemoryStore(context)
    private val scheduler = AlarmScheduler(context)
    private val lock = Mutex()

    private data class Situation(val data: PlannerData, val on: Boolean, val shared: Boolean)

    private val situation = combine(
        repository.data,
        preferences.preferences.map { it.alarmsOn },
        // Still loading counts as shared, so that starting up doesn't cancel the regular check
        sharing.state.map { it !is SharingState.SignedOut },
        ::Situation,
    ).distinctUntilChanged()

    /** Runs for as long as the app does, resetting the alarms whenever anything changes. */
    suspend fun follow() = situation.collect { now ->
        checkRegularly(now.on && now.shared)
        lock.withLock { set(now) }
    }

    /** Rings whatever is due, having first asked whether the other phone has changed anything. */
    suspend fun ring() {
        withTimeoutOrNull(ASK_FOR_MS) { sharing.syncOnce() }
        lock.withLock {
            val now = situation.first()
            val due = alarmPlan(steps(now), memory.read(), Instant.now()).due
            if (due.isNotEmpty()) {
                NotificationHelper.deliver(context, alertFor(due), style())
                memory.write(memory.read().afterRinging(due, Instant.now()))
            }
            set(now)
        }
    }

    /** Sets the alarms again after a restart, then once more with anything new from the other phone. */
    suspend fun refresh() {
        lock.withLock { set(situation.first()) }
        sharing.syncOnce()
        lock.withLock { set(situation.first()) }
    }

    /** Ticks the steps off, here and on the other phone. */
    suspend fun done(alert: Alert) {
        NotificationHelper.clear(context, alert.notifyId)
        keysByMeal(alert.tickIds).forEach { (meal, keys) -> repository.tick(meal, keys, true) }
        withTimeoutOrNull(ASK_FOR_MS) { sharing.syncOnce() }
    }

    suspend fun snooze(alert: Alert) {
        NotificationHelper.clear(context, alert.notifyId)
        lock.withLock {
            memory.write(memory.read().snooze(alert.ids, Instant.now().plus(SNOOZE)))
            set(situation.first())
        }
    }

    suspend fun ringTest() = NotificationHelper.deliver(
        context,
        Alert(emptyList(), emptyList(), "Test alarm", "This is how a cooking step will sound.", Instant.now()),
        style(),
    )

    fun testIn(seconds: Long) = scheduler.testAt(Instant.now().plusSeconds(seconds))

    private suspend fun style() = AlarmStyle.of(preferences.preferences.first().alarmStyle)

    private fun steps(now: Situation) =
        if (now.on) stepAlarms(now.data, LocalDate.now(), ZoneId.systemDefault()) else emptyList()

    private suspend fun set(now: Situation) {
        val steps = steps(now)
        val plan = alarmPlan(steps, memory.read(), Instant.now())
        scheduler.ringAt(plan.nextRing)
        scheduler.checkAt(plan.nextCheck.takeIf { now.shared })
        NotificationHelper.clearFinished(context, steps.flatMapTo(HashSet()) { it.ids })
    }

    /** Picks up meals planned on the other phone while this app is closed. */
    private fun checkRegularly(needed: Boolean) {
        val work = WorkManager.getInstance(context)
        if (!needed) {
            work.cancelUniqueWork(REGULAR_CHECK)
            return
        }
        work.enqueueUniquePeriodicWork(
            REGULAR_CHECK,
            ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<AlarmRefreshWorker>(30, TimeUnit.MINUTES)
                .setConstraints(Constraints(requiredNetworkType = NetworkType.CONNECTED))
                .build(),
        )
    }

    private companion object {
        /** Android gives an alarm about ten seconds, and the ring itself shouldn't wait long. */
        const val ASK_FOR_MS = 4_000L
        const val REGULAR_CHECK = "alarm_check"
    }
}
