package com.mapgie.kitchensync.alarm

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.mapgie.kitchensync.MainActivity
import java.time.Instant

/**
 * Wakes the app for the next step.
 *
 * Only the next moment is ever set. What to ring is worked out when it arrives
 * ([CookingAlarms.ring]), so there are no alarms left over from an older plan to hunt down.
 */
class AlarmScheduler(private val context: Context) {
    private val alarmManager = context.getSystemService(AlarmManager::class.java)

    /**
     * Uses an alarm clock alarm because Android holds the other kinds back to one every
     * several minutes on a sleeping phone, and steps can be a minute apart. A time in the
     * past goes off straight away.
     */
    fun ringAt(at: Instant?) = set(AlarmReceiver.ACTION_RING, at) { millis, pending ->
        alarmManager.setAlarmClock(AlarmManager.AlarmClockInfo(millis, openApp()), pending)
    }

    /** A quiet look for changes from the other phone. Doesn't matter if it's held back a little. */
    fun checkAt(at: Instant?) = set(AlarmReceiver.ACTION_CHECK, at) { millis, pending ->
        alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, millis, pending)
    }

    /** A pretend step, for trying the sound out. It goes the same way as a real one. */
    fun testAt(at: Instant) = set(AlarmReceiver.ACTION_TEST, at) { millis, pending ->
        alarmManager.setAlarmClock(AlarmManager.AlarmClockInfo(millis, openApp()), pending)
    }

    private fun set(action: String, at: Instant?, exactly: (Long, PendingIntent) -> Unit) {
        val pending = PendingIntent.getBroadcast(
            context, 0,
            Intent(context, AlarmReceiver::class.java).setPackage(context.packageName).setAction(action),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        when {
            at == null -> alarmManager.cancel(pending)
            canBeExact() -> exactly(at.toEpochMilli(), pending)
            // Late is better than never
            else -> alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at.toEpochMilli(), pending)
        }
    }

    private fun canBeExact() = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarmManager.canScheduleExactAlarms()

    private fun openApp(): PendingIntent = PendingIntent.getActivity(
        context, 0,
        Intent(context, MainActivity::class.java).setPackage(context.packageName),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
}
