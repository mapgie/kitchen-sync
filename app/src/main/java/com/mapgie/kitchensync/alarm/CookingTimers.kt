package com.mapgie.kitchensync.alarm

import com.mapgie.kitchensync.data.planner.PlannerRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import java.time.Duration
import java.time.Instant
import java.time.ZoneId

/**
 * The timers somebody has set on this phone. Nothing rings that wasn't set.
 *
 * Each phone keeps its own timers. What they share is the plan: ticking off the step a timer is
 * for ends it on both phones. Everything that touches Android goes through [phone], so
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
        phone.save(running.first().filterNot { it.isSameWait(timer.mealId, timer.from, timer.to, timer.until) } + timer.copy(started = clock()))
        wakeForNext(tidied())
    }

    suspend fun cancel(timer: CookTimer) = lock.withLock {
        val before = running.first()
        phone.save(before - timer)
        if (timer in before) remember(listOf(timer.past(Ending.CANCELLED, clock())))
        wakeForNext(tidied())
    }

    suspend fun rename(timer: CookTimer, name: String) = lock.withLock {
        phone.save(running.first().map { if (it == timer) it.copy(title = name.trim()) else it })
    }

    suspend fun forgetPast() = lock.withLock { phone.savePast(emptyList()) }

    /** Rings whatever has run out, having first asked whether its step was ticked on the other phone. */
    suspend fun ring() {
        try {
            withTimeoutOrNull(ASK_FOR_MS) { sync() }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // Being offline mustn't cost anyone their timer
        }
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

    /** Silences everything, for good. */
    fun dismiss() {
        ringingNow.value = emptyList()
        phone.clear()
    }

    /** Nobody came. The sound stops, and the notification stays to say what was missed. */
    fun unanswered() {
        ringingNow.value = emptyList()
    }

    private suspend fun tidied(): List<CookTimer> {
        val data = repository.data.first()
        if (ringing.value.isNotEmpty()) {
            ringingNow.update { ringing -> ringing.filterNot { it.isOver(data) } }
            if (ringing.value.isEmpty()) phone.clear()
        }
        val saved = running.first()
        val now = clock()
        val (over, going) = saved.map { it.following(data, now, ZoneId.systemDefault()) }.partition { it.isOver(data) }
        val (missed, left) = going.partition { it.ends < now.minus(TOO_LATE) }
        if (left != saved) phone.save(left)
        remember(missed.map { it.past(Ending.MISSED, it.ends) } + over.map { it.past(it.endingIn(data), now) })
        return left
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
