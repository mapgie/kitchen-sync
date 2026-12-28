package com.mapgie.kitchensync.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.mapgie.kitchensync.KitchenSyncApplication

/** The buttons on an alarm's notification. */
class AlarmActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val alert = intent.alert() ?: return
        when (intent.action) {
            ACTION_DONE -> finishLater(context) { done(alert) }
            ACTION_SNOOZE -> finishLater(context) { snooze(alert) }
            // Swiping the notification away lands here too
            ACTION_STOP -> (context.applicationContext as KitchenSyncApplication).cookingAlarms.stop(alert)
        }
    }

    companion object {
        const val ACTION_DONE = "com.mapgie.kitchensync.ACTION_DONE"
        const val ACTION_SNOOZE = "com.mapgie.kitchensync.ACTION_SNOOZE"
        const val ACTION_STOP = "com.mapgie.kitchensync.ACTION_STOP"
    }
}
