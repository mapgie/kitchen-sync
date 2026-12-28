package com.mapgie.kitchensync.alarm

import android.content.Context
import android.util.Log
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.mapgie.kitchensync.notification.NotificationHelper
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import java.time.Instant
import java.util.UUID

/** What [CookingTimers] needs from the phone it runs on. Of all this, only [id] reaches the other phone, and only with a shared timer. */
interface TimerPhone {
    /** Tells this phone from the others. Made up, so it says nothing about the phone or who has it. */
    suspend fun id(): String

    val timers: Flow<List<CookTimer>>
    suspend fun save(timers: List<CookTimer>)

    /** The ones that have ended, newest first. */
    val past: Flow<List<PastTimer>>
    suspend fun savePast(past: List<PastTimer>)

    /** When to wake up and ring. Null for never. */
    fun wakeAt(at: Instant?)

    /** Shows and sounds [ringing], in place of anything already ringing. False if nobody will notice it. */
    fun ring(ringing: List<CookTimer>): Boolean

    /** Takes the notification away. The sound stops by itself once nothing is ringing. */
    fun clear()
}

private val Context.timerDataStore by preferencesDataStore(name = "kitchensync_timers")

class AndroidPhone(private val context: Context) : TimerPhone {
    private val key = stringPreferencesKey("timers")
    private val pastKey = stringPreferencesKey("past")
    private val idKey = stringPreferencesKey("phone")
    private val scheduler = AlarmScheduler(context)

    override suspend fun id() = context.timerDataStore.edit { if (it[idKey] == null) it[idKey] = UUID.randomUUID().toString() }[idKey]!!

    override val timers = context.timerDataStore.data.map { decodeTimers(it[key]) }.distinctUntilChanged()

    override suspend fun save(timers: List<CookTimer>) {
        context.timerDataStore.edit { it[key] = timers.encode() }
    }

    override val past = context.timerDataStore.data.map { decodePast(it[pastKey]) }.distinctUntilChanged()

    override suspend fun savePast(past: List<PastTimer>) {
        context.timerDataStore.edit { it[pastKey] = past.encodePast() }
    }

    override fun wakeAt(at: Instant?) = scheduler.wakeAt(at)

    override fun ring(ringing: List<CookTimer>) = try {
        NotificationHelper.ring(context, ringing)
    } catch (e: Exception) {
        Log.e("CookingTimers", "Timer not delivered", e)
        false
    }

    override fun clear() = NotificationHelper.clear(context)
}
