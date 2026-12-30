package com.mapgie.kitchensync.alarm

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.mapgie.kitchensync.KitchenSyncApplication
import com.mapgie.kitchensync.permission.PermissionHelper
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import java.time.Instant

/** Woken a few seconds before a ding. */
class StepDingReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val due = Instant.ofEpochMilli(intent.getLongExtra(EXTRA_DUE, 0))
        val dinger = (context.applicationContext as KitchenSyncApplication).stepDinger
        finishLater(context) {
            dinger.wake(due)
            // The phone may sleep once this returns, which would cut the ding short
            delay(LONGEST_DING_MS + STARTING_MS)
        }
    }

    companion object {
        const val EXTRA_DUE = "due"
        /** How long the sound can take to start. */
        private const val STARTING_MS = 500L
    }
}

private val Context.dingDataStore by preferencesDataStore(name = "kitchensync_dings")

class AndroidDingPhone(private val context: Context, private val sound: suspend () -> DingSound) : DingPhone {
    private val key = stringSetPreferencesKey("on")
    private val alarmManager = context.getSystemService(AlarmManager::class.java)

    override val on = context.dingDataStore.data.map { it[key].decode() }.distinctUntilChanged()

    override suspend fun change(change: (Set<StepDing>) -> Set<StepDing>) {
        context.dingDataStore.edit { prefs -> prefs[key] = change(prefs[key].decode()).map { it.encode() }.toSet() }
    }

    private fun Set<String>?.decode() = orEmpty().mapNotNull(StepDing::decode).toSet()

    /**
     * An alarm clock alarm, because it's the only kind Android never delays. It holds the others
     * back to one every nine minutes on a sleeping phone. Without permission for exact alarms a
     * ding would come at the wrong time, so there's none, and Cook asks for it.
     */
    override fun wakeAt(at: Instant?, due: Instant?) {
        val pending = PendingIntent.getBroadcast(
            context, 0,
            Intent(context, StepDingReceiver::class.java)
                .putExtra(StepDingReceiver.EXTRA_DUE, due?.toEpochMilli() ?: 0)
                .addFlags(Intent.FLAG_RECEIVER_FOREGROUND),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        if (at == null || !PermissionHelper.canScheduleExactAlarms(context)) alarmManager.cancel(pending)
        else alarmManager.setAlarmClock(AlarmManager.AlarmClockInfo(at.toEpochMilli(), openApp(context)), pending)
    }

    override suspend fun ding() = StepDingService.start(context, sound())
}
