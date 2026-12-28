package com.mapgie.kitchensync.alarm

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.mapgie.kitchensync.KitchenSyncApplication

/** Sets the alarms again after a restart or update, and now and then while the app is closed. */
class AlarmRefreshWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        (applicationContext as KitchenSyncApplication).cookingAlarms.refresh()
        return Result.success()
    }
}
