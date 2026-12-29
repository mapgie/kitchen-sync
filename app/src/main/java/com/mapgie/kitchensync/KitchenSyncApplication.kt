package com.mapgie.kitchensync

import android.app.Application
import androidx.hilt.work.HiltWorkerFactory
import androidx.work.Configuration
import com.mapgie.kitchensync.alarm.AndroidDingPhone
import com.mapgie.kitchensync.alarm.AndroidPhone
import com.mapgie.kitchensync.alarm.CookingTimers
import com.mapgie.kitchensync.alarm.StepDinger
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
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import java.time.Duration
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

    val cookingTimers by lazy { CookingTimers(AndroidPhone(this), plannerRepository, sync = kitchenSharing::syncOnce) }

    val stepDinger by lazy {
        StepDinger(
            AndroidDingPhone(this), plannerRepository, sync = kitchenSharing::syncOnce,
            isRinging = { cookingTimers.ringing.value.isNotEmpty() },
            before = preferencesStore.preferences.map { Duration.ofSeconds(it.dingSeconds.toLong()) }.distinctUntilChanged(),
        )
    }

    override fun onCreate() {
        super.onCreate()
        NotificationHelper.createChannels(this)
        appScope.launch { cookingTimers.follow() }
        appScope.launch { stepDinger.follow() }
    }
}
