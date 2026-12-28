package com.mapgie.kitchensync.alarm

import android.content.Context
import android.util.Log
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.mapgie.kitchensync.notification.NotificationHelper
import java.time.Instant
import java.util.concurrent.TimeUnit

/** What [CookingAlarms] needs from the phone it runs on. Nothing here ever reaches the other phone. */
interface AlarmPhone {
    suspend fun readMemory(): AlarmMemory
    suspend fun writeMemory(memory: AlarmMemory)

    /** When to wake up and ring. Null for never. */
    fun ringAt(at: Instant?)

    /** When to wake up and look for changes from the other phone. Null for never. */
    fun checkAt(at: Instant?)

    fun testAt(at: Instant)

    /** Picks up meals planned on the other phone while this app is closed. */
    fun checkRegularly(needed: Boolean)

    /** False if nobody will notice it. */
    fun deliver(alert: Alert, style: AlarmStyle): Boolean

    fun clear(alert: Alert)

    /** Clears alerts for steps that have since been done. [left] holds the steps that haven't. */
    fun clearFinished(left: Set<String>)
}

class AndroidPhone(private val context: Context) : AlarmPhone {
    private val memory = AlarmMemoryStore(context)
    private val scheduler = AlarmScheduler(context)

    override suspend fun readMemory() = memory.read()
    override suspend fun writeMemory(memory: AlarmMemory) = this.memory.write(memory)

    override fun ringAt(at: Instant?) = scheduler.ringAt(at)
    override fun checkAt(at: Instant?) = scheduler.checkAt(at)
    override fun testAt(at: Instant) = scheduler.testAt(at)

    override fun deliver(alert: Alert, style: AlarmStyle) = try {
        NotificationHelper.deliver(context, alert, style)
    } catch (e: Exception) {
        Log.e("CookingAlarms", "Alarm not delivered", e)
        false
    }

    override fun clear(alert: Alert) = NotificationHelper.clear(context, alert.notifyId)
    override fun clearFinished(left: Set<String>) = NotificationHelper.clearFinished(context, left)

    override fun checkRegularly(needed: Boolean) {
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
        const val REGULAR_CHECK = "alarm_check"
    }
}
