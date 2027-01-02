package com.mapgie.kitchensync.alarm

import com.mapgie.kitchensync.data.model.Meal
import com.mapgie.kitchensync.data.planner.PlannerRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** What [StepDinger] needs from the phone it runs on. Nothing here ever reaches the other phone. */
interface DingPhone {
    val on: Flow<Set<StepDing>>
    suspend fun change(change: (Set<StepDing>) -> Set<StepDing>)

    /** When to call [StepDinger.wake], and the step's time to give it. Null for never. */
    fun wakeAt(at: Instant?, due: Instant?)

    /** One short sound and a buzz. */
    suspend fun ding()
}

/**
 * Dings just before each step whose bell is on, on this phone. It has its own alarm
 * and never touches the timers, apart from keeping quiet while one is ringing.
 */
class StepDinger(
    private val phone: DingPhone,
    private val repository: PlannerRepository,
    private val sync: suspend () -> Unit,
    private val isRinging: () -> Boolean,
    /** How long before a step to ding. */
    private val before: Flow<Duration>,
    private val clock: () -> Instant = Instant::now,
    private val pause: suspend (Long) -> Unit = { delay(it) },
) {
    private val lock = Mutex()

    /** The step last dinged for, because Android can deliver an alarm again while the plan changes. */
    private var last: Instant = Instant.MIN

    val on = phone.on

    suspend fun turn(on: Boolean, meal: Meal, keys: Set<String>, today: LocalDate) {
        phone.change { was ->
            was.filterNot { it.mealId == meal.id && it.key in keys }.toSet() + if (on) keys.map { StepDing(meal.id, it, today) } else emptyList()
        }
        refresh()
    }

    /** Has the bells of meal [from] ding for [to] instead, which has the steps that were left. [day] is when they'd ding for a meal without a date. */
    suspend fun move(from: String, to: String, day: LocalDate) {
        phone.change { was -> was.map { if (it.mealId == from) it.copy(mealId = to, day = day) else it }.toSet() }
        refresh()
    }

    /** Runs for as long as the app does, so that a change to the plan moves the next ding. */
    suspend fun follow() = combine(repository.data, on, before) { _, _, _ -> }.collect { refresh() }

    suspend fun refresh() = lock.withLock { wakeForNext() }

    /**
     * The phone wakes a little early. That leaves time to hear from the other phone, and a slow
     * start doesn't make the ding late. Whether to ding is only decided at the last moment.
     */
    suspend fun wake(due: Instant) {
        try {
            withTimeoutOrNull(ASK_FOR_MS) { sync() }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // Offline, so this phone's own plan will do
        }
        val early = Duration.between(clock(), due.minus(before.first())).toMillis()
        // Not when the alarm was for something else, or the clock was put back
        if (early in 1..WAKE_EARLY.toMillis()) pause(early)
        lock.withLock {
            val now = clock()
            val isTime = now >= due.minus(before.first()) && now < due.plus(DING_TOO_LATE)
            if (isTime && due > last && due in moments()) {
                last = due
                if (!isRinging()) phone.ding()
            }
            wakeForNext()
        }
    }

    private suspend fun moments(): Set<Instant> {
        val data = repository.data.first()
        return on.first().moments(data, ZoneId.systemDefault())
    }

    private suspend fun wakeForNext() {
        val data = repository.data.first()
        val today = clock().atZone(ZoneId.systemDefault()).toLocalDate()
        if (on.first().any { it.isOver(data, today) }) phone.change { was -> was.filterNot { it.isOver(data, today) }.toSet() }
        // Only ones whose ding is still to come, so that tapping a bell never sets one off
        val early = before.first()
        val next = moments().firstOrNull { it > last && it.minus(early) > clock() }
        phone.wakeAt(next?.minus(early)?.minus(WAKE_EARLY), next)
    }

    companion object {
        val WAKE_EARLY: Duration = Duration.ofSeconds(5)

        private const val ASK_FOR_MS = 3_000L
    }
}
