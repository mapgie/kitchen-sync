package com.mapgie.kitchensync

import android.app.Application
import androidx.hilt.work.HiltWorkerFactory
import androidx.work.Configuration
import com.mapgie.kitchensync.alarm.AndroidDingPhone
import com.mapgie.kitchensync.alarm.AndroidPhone
import com.mapgie.kitchensync.alarm.CookingTimers
import com.mapgie.kitchensync.alarm.cookingTogether
import com.mapgie.kitchensync.alarm.StepDinger
import com.mapgie.kitchensync.data.db.AppDatabase
import com.mapgie.kitchensync.data.preferences.AppPreferences
import com.mapgie.kitchensync.data.preferences.AppPreferencesStore
import com.mapgie.kitchensync.data.photos.MealPhotos
import com.mapgie.kitchensync.data.planner.PlannerRepository
import com.mapgie.kitchensync.data.sharing.KitchenSharing
import com.mapgie.kitchensync.data.sharing.SharingState
import com.mapgie.kitchensync.notification.NotificationHelper
import dagger.hilt.android.HiltAndroidApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import java.time.Duration
import java.time.LocalDateTime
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
    val mealPhotos by lazy { MealPhotos(this) }

    val kitchenSharing by lazy { KitchenSharing(preferencesStore, database.plannerDocDao(), appScope) }

    val cookingTimers by lazy { CookingTimers(AndroidPhone(this), plannerRepository, sync = kitchenSharing::syncOnce) }

    /** The meal being cooked that rings on both phones, while this one is sharing. */
    val cookingTogether by lazy {
        val everyMinute = flow { while (true) { emit(Unit); delay(60_000) } }
        combine(plannerRepository.data, kitchenSharing.state, everyMinute) { data, sharing, _ ->
            // Loading is only the sign-in being read again
            if (sharing is SharingState.SignedOut) null else cookingTogether(data, LocalDateTime.now())
        }.map { it?.name }.distinctUntilChanged()
    }

    val stepDinger by lazy {
        StepDinger(
            AndroidDingPhone(this) { preferencesStore.preferences.first().dingSound }, plannerRepository, sync = kitchenSharing::syncOnce,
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
