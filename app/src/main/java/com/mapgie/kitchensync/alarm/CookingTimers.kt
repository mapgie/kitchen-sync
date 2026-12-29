package com.mapgie.kitchensync.alarm

import com.mapgie.kitchensync.data.planner.PlannerRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.getAndUpdate
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.util.UUID

/**
 * The timers running on this phone. Nothing rings that wasn't set.
 *
 * Each phone keeps its own timers and rings them itself, so none needs a connection to ring. They
 * share the plan, so ticking off the step a timer is for ends it on both. When a meal is set to
 * ring on both phones, its timers are shared too (see SharedTimers.kt). Everything that touches Android goes through [phone], so
 * CookingTimersTest can cook with two of them.
 */
class CookingTimers(
    private val phone: TimerPhone,
    private val repository: PlannerRepository,
    private val sync: suspend () -> Unit,
    private val clock: () -> Instant = Instant::now,
) {
    private val lock = Mutex()
    private val ringingNow = MutableStateFlow(emptyList<CookTimer>())

    val running = phone.timers
    val past = phone.past

    /**
     * What's ringing. The sound and the full screen both follow this and nothing else, so
     * emptying it always silences the phone. It isn't saved: a ring never outlives the app.
     */
    val ringing: StateFlow<List<CookTimer>> = ringingNow.asStateFlow()

    /** Runs for as long as the app does, ending timers whose step gets ticked and moving those whose done time changes. */
    suspend fun follow() = combine(repository.data, running) { _, _ -> }.collect { refresh() }

    /** Drops what's over and sets the phone to wake for the next one. */
    suspend fun refresh() = lock.withLock { wakeForNext(tidied()) }

    /** Replaces any timer already running for the same wait. */
    suspend fun set(timer: CookTimer) = lock.withLock {
        phone.save(running.first().filterNot { it.isSameWait(timer.mealId, timer.from, timer.to, timer.until) } + timer.copy(started = clock(), id = UUID.randomUUID().toString(), theirs = false))
        wakeForNext(tidied())
    }

    suspend fun cancel(timer: CookTimer) = lock.withLock {
        val before = running.first()
        phone.save(before - timer)
        if (timer in before) {
            remember(listOf(timer.past(Ending.CANCELLED, clock())))
            endEverywhere(listOf(timer), Ending.CANCELLED)
        }
        wakeForNext(tidied())
    }

    suspend fun rename(timer: CookTimer, name: String) = lock.withLock {
        phone.save(running.first().map { if (it == timer) it.copy(title = name.trim()) else it })
        if (timer.shared(repository.data.first()) != null) repository.patchTimer(timer.mealId, timer.id, renamed(name.trim()))
    }

    suspend fun forgetPast() = lock.withLock { phone.savePast(emptyList()) }

    /** Rings whatever has run out, having first asked whether its step was ticked on the other phone. */
    suspend fun ring() {
        askOther()
        lock.withLock {
            val left = tidied()
            val due = left.filter { it.ends <= clock() }
            if (due.isEmpty()) return@withLock wakeForNext(left)

            ringingNow.update { it + due }
            if (phone.ring(ringing.value)) {
                // Forgotten once it has rung, so there's nothing left that could ring again
                phone.save(left - due.toSet())
                remember(due.map { it.past(Ending.RANG, clock()) })
                wakeForNext(left - due.toSet())
            } else {
                ringingNow.update { it - due.toSet() }
                phone.wakeAt(clock().plus(RETRY))
            }
        }
    }

    /** Silences everything, for good. This phone goes quiet first, and then the other one is told. */
    suspend fun dismiss() {
        val rang = ringingNow.getAndUpdate { emptyList() }
        phone.clear()
        val told = lock.withLock { endEverywhere(rang, Ending.DISMISSED) }
        // Sent now, as the app may not be on screen to send it later
        if (told) askOther()
    }

    /** Nobody came. The sound stops, and the notification stays to say what was missed. */
    fun unanswered() {
        ringingNow.value = emptyList()
    }

    private suspend fun tidied(): List<CookTimer> {
        val data = repository.data.first()
        if (ringing.value.isNotEmpty()) {
            ringingNow.update { ringing -> ringing.filterNot { it.isOver(data) || it.shared(data)?.ended != null } }
            if (ringing.value.isEmpty()) phone.clear()
        }
        val saved = running.first()
        val now = clock()
        val zone = ZoneId.systemDefault()
        val sharing = shareTimers(saved, data, phone.id(), now, zone)
        val (over, going) = sharing.timers.map { it.following(data, now, zone) }.partition { it.isOver(data) }
        val (missed, left) = going.partition { it.ends < now.minus(TOO_LATE) }
        if (left != saved) phone.save(left)
        remember(missed.map { it.past(Ending.MISSED, it.ends) } + over.map { it.past(it.endingIn(data), now) } + sharing.ended)
        // After saving, so that being cut off here means telling the other phone again, not losing a timer
        sharing.changes.forEach { repository.patchTimer(it.mealId, it.timerId, it.patch) }
        over.groupBy { it.endingIn(data) }.forEach { (ending, timers) -> endEverywhere(timers, ending) }
        return left
    }

    /** Ends the ones the other phone knows about there as well. Returns whether there were any. */
    private suspend fun endEverywhere(timers: List<CookTimer>, ending: Ending): Boolean {
        val data = repository.data.first()
        val known = timers.filter { timer -> timer.shared(data)?.let { it.ended == null } == true }
        known.forEach { repository.patchTimer(it.mealId, it.id, ended(ending)) }
        return known.isNotEmpty()
    }

    /** Shares changes both ways. Being offline mustn't cost anyone their timer, so it's given up on quickly. */
    private suspend fun askOther() {
        try {
            withTimeoutOrNull(ASK_FOR_MS) { sync() }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
        }
    }

    private suspend fun remember(ended: List<PastTimer>) {
        if (ended.isNotEmpty()) phone.savePast(past.first().adding(ended))
    }

    private fun wakeForNext(timers: List<CookTimer>) = phone.wakeAt(timers.minOfOrNull { it.ends })

    private companion object {
        /** Android gives an alarm about ten seconds, and the ring itself shouldn't wait long. */
        const val ASK_FOR_MS = 4_000L

        val RETRY: Duration = Duration.ofMinutes(1)
    }
}
