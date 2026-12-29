package com.mapgie.kitchensync.alarm

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.mapgie.kitchensync.MainActivity
import java.time.Instant

/**
 * Wakes the app for the next timer.
 *
 * Only the next moment is ever set. What to ring is worked out when it arrives
 * ([CookingTimers.ring]), so there are no old alarms to hunt down.
 */
class AlarmScheduler(private val context: Context) {
    private val alarmManager = context.getSystemService(AlarmManager::class.java)

    /**
     * Uses an alarm clock alarm because Android holds the other kinds back to one every
     * several minutes on a sleeping phone, and timers can be a minute apart. A time in the
     * past goes off straight away.
     */
    fun wakeAt(at: Instant?) {
        val pending = PendingIntent.getBroadcast(
            context, 0,
            Intent(context, AlarmReceiver::class.java).setPackage(context.packageName).setAction(AlarmReceiver.ACTION_RING),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        when {
            at == null -> alarmManager.cancel(pending)
            canBeExact() -> alarmManager.setAlarmClock(AlarmManager.AlarmClockInfo(at.toEpochMilli(), openApp(context)), pending)
            // Late is better than never
            else -> alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at.toEpochMilli(), pending)
        }
    }

    private fun canBeExact() = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarmManager.canScheduleExactAlarms()

}

internal fun openApp(context: Context): PendingIntent = PendingIntent.getActivity(
    context, 0,
    Intent(context, MainActivity::class.java).setPackage(context.packageName),
    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
)
