package com.mapgie.kitchensync.alarm

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.PowerManager
import android.util.Log
import androidx.core.app.ServiceCompat
import com.mapgie.kitchensync.KitchenSyncApplication
import com.mapgie.kitchensync.notification.NotificationHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlin.time.Duration.Companion.hours

/**
 * Stays connected while a meal that rings on both phones is being cooked, so that a timer set on
 * the other phone gets to this one with the screen off. It only listens: [CookingTimers] takes the
 * timers and rings them. It stops by itself when [cookingTogether] says the cooking is over.
 */
class CookingTogetherService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var awake: PowerManager.WakeLock? = null

    override fun onBind(intent: Intent?) = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (awake != null) return START_NOT_STICKY
        if (!show("")) {
            stopSelf()
            return START_NOT_STICKY
        }
        // Asleep, a phone stops checking for changes. The limit is only in case stopping goes wrong.
        awake = getSystemService(PowerManager::class.java)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "KitchenSync:together")
            .apply { acquire(LONGEST.inWholeMilliseconds) }

        val app = application as KitchenSyncApplication
        scope.launch { app.cookingTogether.collect { meal -> if (meal == null) stopSelf() else show(meal) } }
        scope.launch { app.kitchenSharing.keepUpToDate() }
        // Not sticky: Android wouldn't let it come forward again without the app on screen
        return START_NOT_STICKY
    }

    private fun show(meal: String) = runCatching {
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC else 0
        ServiceCompat.startForeground(this, NotificationHelper.TOGETHER_ID, NotificationHelper.together(this, meal), type)
    }.onFailure { Log.e("CookingTimers", "Can't listen in the background", it) }.isSuccess

    /** Android 15 allows this kind of service six hours a day. */
    override fun onTimeout(startId: Int, fgsType: Int) = stopSelf()

    override fun onDestroy() {
        scope.cancel()
        awake?.takeIf { it.isHeld }?.release()
        super.onDestroy()
    }

    companion object {
        private val LONGEST = 6.hours

        /** Only works while the app is on screen. Does nothing if it's already going. */
        fun start(context: Context) {
            runCatching { context.startService(Intent(context, CookingTogetherService::class.java)) }
        }
    }
}
