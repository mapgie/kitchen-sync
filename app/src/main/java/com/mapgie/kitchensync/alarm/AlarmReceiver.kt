package com.mapgie.kitchensync.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.mapgie.kitchensync.KitchenSyncApplication
import kotlinx.coroutines.launch

/** Woken by [AlarmScheduler] when a timer runs out, and by its notification's Dismiss button. */
class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            ACTION_RING -> finishLater(context) { ring() }
            // Swiping the notification away lands here too
            ACTION_DISMISS -> (context.applicationContext as KitchenSyncApplication).cookingTimers.dismiss()
        }
    }

    companion object {
        const val ACTION_RING = "com.mapgie.kitchensync.ACTION_RING"
        const val ACTION_DISMISS = "com.mapgie.kitchensync.ACTION_DISMISS"
    }
}

/** Keeps the phone awake until [work] is finished. */
internal fun BroadcastReceiver.finishLater(context: Context, work: suspend CookingTimers.() -> Unit) {
    val app = context.applicationContext as KitchenSyncApplication
    val result = goAsync()
    app.appScope.launch {
        try {
            app.cookingTimers.work()
        } catch (e: Exception) {
            Log.e("CookingTimers", "Timer not handled", e)
        } finally {
            result.finish()
        }
    }
}
