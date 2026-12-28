package com.mapgie.kitchensync.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager

/** Android forgets every alarm when the phone restarts, so they're set again here. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED &&
            intent.action != Intent.ACTION_MY_PACKAGE_REPLACED
        ) return

        // Both can arrive close together, and one pass covers them. It doesn't wait for a
        // network: the plan on this phone is enough to start with.
        WorkManager.getInstance(context).enqueueUniqueWork(
            "alarm_restore",
            ExistingWorkPolicy.REPLACE,
            OneTimeWorkRequestBuilder<AlarmRefreshWorker>().build(),
        )
    }
}
