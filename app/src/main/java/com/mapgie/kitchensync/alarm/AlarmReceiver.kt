package com.mapgie.kitchensync.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.mapgie.kitchensync.KitchenSyncApplication
import kotlinx.coroutines.launch

/** Woken by [AlarmScheduler]. */
class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action
        finishLater(context) { if (action == ACTION_TEST) ringTest() else ring() }
    }

    companion object {
        const val ACTION_RING = "com.mapgie.kitchensync.ACTION_RING"
        const val ACTION_CHECK = "com.mapgie.kitchensync.ACTION_CHECK"
        const val ACTION_TEST = "com.mapgie.kitchensync.ACTION_TEST"
    }
}

/** Keeps the phone awake until [work] is finished. */
internal fun BroadcastReceiver.finishLater(context: Context, work: suspend CookingAlarms.() -> Unit) {
    val app = context.applicationContext as KitchenSyncApplication
    val result = goAsync()
    app.appScope.launch {
        try {
            app.cookingAlarms.work()
        } catch (e: Exception) {
            Log.e("CookingAlarms", "Alarm not handled", e)
        } finally {
            result.finish()
        }
    }
}
