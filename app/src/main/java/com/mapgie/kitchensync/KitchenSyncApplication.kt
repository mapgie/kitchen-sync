package com.mapgie.kitchensync

import android.app.Application
import androidx.hilt.work.HiltWorkerFactory
import androidx.work.Configuration
import com.mapgie.kitchensync.data.db.AppDatabase
import com.mapgie.kitchensync.data.preferences.AppPreferences
import com.mapgie.kitchensync.data.preferences.AppPreferencesStore
import com.mapgie.kitchensync.data.planner.PlannerRepository
import com.mapgie.kitchensync.data.sharing.KitchenSharing
import com.mapgie.kitchensync.notification.NotificationHelper
import dagger.hilt.android.HiltAndroidApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import javax.inject.Inject

@HiltAndroidApp
class KitchenSyncApplication : Application(), Configuration.Provider {

    @Inject lateinit var workerFactory: HiltWorkerFactory

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder()
            .setWorkerFactory(workerFactory)
            .build()

    val preferencesStore by lazy { AppPreferencesStore(this) }

    // Application-level coroutine scope for one-shot background work.
    // Use this for fire-and-forget operations tied to the app lifetime, not individual screens.
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    // ── Lazily-initialised singletons ─────────────────────────────────────────
    val database by lazy { AppDatabase.getInstance(this) }
    val customColorThemeDao by lazy { database.customColorThemeDao() }
    val plannerRepository by lazy { PlannerRepository(database.plannerDocDao()) }

    val kitchenSharing by lazy { KitchenSharing(preferencesStore, database.plannerDocDao(), appScope) }

    override fun onCreate() {
        super.onCreate()
        NotificationHelper.createChannels(this)
        // TODO: Uncomment to enable daily background rescheduling of alarms after reboot:
        // WorkManager.getInstance(this).enqueueUniquePeriodicWork(
        //     "boot_reschedule",
        //     ExistingPeriodicWorkPolicy.KEEP,
        //     PeriodicWorkRequestBuilder<BootWorker>(1, TimeUnit.DAYS).build()
        // )
    }
}
