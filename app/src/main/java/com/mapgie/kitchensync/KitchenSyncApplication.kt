package com.mapgie.kitchensync

import android.app.Application
import androidx.hilt.work.HiltWorkerFactory
import androidx.work.Configuration
import com.mapgie.kitchensync.alarm.AndroidPhone
import com.mapgie.kitchensync.alarm.CookingAlarms
import com.mapgie.kitchensync.data.db.AppDatabase
import com.mapgie.kitchensync.data.preferences.AppPreferences
import com.mapgie.kitchensync.data.preferences.AppPreferencesStore
import com.mapgie.kitchensync.data.planner.PlannerRepository
import com.mapgie.kitchensync.data.sharing.KitchenSharing
import com.mapgie.kitchensync.data.sharing.SharingState
import com.mapgie.kitchensync.notification.NotificationHelper
import dagger.hilt.android.HiltAndroidApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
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

    val cookingAlarms by lazy {
        CookingAlarms(
            AndroidPhone(this), plannerRepository, preferencesStore.preferences,
            // Still loading counts as shared, so that starting up doesn't cancel the regular check
            shared = kitchenSharing.state.map { it !is SharingState.SignedOut },
            sync = kitchenSharing::syncOnce,
        )
    }

    override fun onCreate() {
        super.onCreate()
        NotificationHelper.createChannels(this)
        appScope.launch { cookingAlarms.follow() }
    }
}
