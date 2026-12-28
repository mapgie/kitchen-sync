package com.mapgie.kitchensync.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** Android forgets every alarm when the phone restarts, so running timers are set again here. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED || intent.action == Intent.ACTION_MY_PACKAGE_REPLACED) {
            finishLater(context) { refresh() }
        }
    }
}
