package com.mapgie.kitchensync.alarm

import android.app.Notification
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.util.Log
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import androidx.core.content.IntentCompat
import com.mapgie.kitchensync.KitchenSyncApplication
import com.mapgie.kitchensync.notification.NotificationHelper
import com.mapgie.kitchensync.permission.PermissionHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.time.Duration.Companion.minutes

/**
 * The only thing that rings (a ding before a step is [StepDingService]). It rings while [CookingTimers.ringing] has
 * anything in it, and stops the moment it hasn't, however that came about.
 *
 * A service does this and not [AlarmActivity], because Android only opens that screen by itself
 * when the phone is locked or asleep. It does let a service start from an exact alarm, so the
 * sound never depends on a screen appearing.
 */
class AlarmRingService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val timers get() = (application as KitchenSyncApplication).cookingTimers
    private var ringer: AlarmRinger? = null
    internal val isSounding get() = ringer != null
    private var timeout: Job? = null

    override fun onBind(intent: Intent?) = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val notification = intent?.let { IntentCompat.getParcelableExtra(it, EXTRA_NOTIFICATION, Notification::class.java) }
        if (notification == null || !comeForward(notification)) {
            stopSelf()
            return START_NOT_STICKY
        }
        timeout?.cancel()
        timeout = scope.launch {
            delay(RING_TIMEOUT)
            stop(keepNotification = true)
            timers.unanswered()
        }
        if (ringer == null) {
            ringer = AlarmRinger(applicationContext).also { it.start() }
            // Already empty if it was dismissed before the service got going
            scope.launch { timers.ringing.collect { if (it.isEmpty()) stop(keepNotification = false) } }
            // So that Dismiss on the other phone, or ticking the step there, stops this one within seconds
            scope.launch { (application as KitchenSyncApplication).kitchenSharing.keepUpToDate() }
        }
        // Not sticky: a ring the system killed must not come back minutes later.
        return START_NOT_STICKY
    }

    private fun comeForward(notification: Notification) = runCatching {
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_SYSTEM_EXEMPTED
        } else 0
        ServiceCompat.startForeground(this, NotificationHelper.TIMER_ID, notification, type)
    }.onFailure { Log.e("CookingTimers", "Ring refused", it) }.isSuccess

    private fun stop(keepNotification: Boolean) {
        if (ringer == null) return
        silence()
        ServiceCompat.stopForeground(
            this,
            if (keepNotification) ServiceCompat.STOP_FOREGROUND_DETACH else ServiceCompat.STOP_FOREGROUND_REMOVE,
        )
        stopSelf()
    }

    private fun silence() {
        ringer?.stop()
        ringer = null
    }

    override fun onDestroy() {
        silence()
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        /** How long a ring nobody answers keeps going. The notification stays behind. */
        val RING_TIMEOUT = 2.minutes

        private const val EXTRA_NOTIFICATION = "ring_notification"

        /**
         * Starts the ring. Only call it as an alarm goes off, which is what lets a closed app
         * start it. Returns false when Android won't allow it, so the caller can post the
         * notification by itself.
         */
        fun start(context: Context, notification: Notification): Boolean {
            // The service type needs this permission, and being refused after starting would crash
            if (!PermissionHelper.canScheduleExactAlarms(context)) return false
            return runCatching {
                ContextCompat.startForegroundService(
                    context,
                    Intent(context, AlarmRingService::class.java).putExtra(EXTRA_NOTIFICATION, notification),
                )
            }.isSuccess
        }
    }
}
