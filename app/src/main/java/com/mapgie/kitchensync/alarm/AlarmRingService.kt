package com.mapgie.kitchensync.alarm

import android.annotation.SuppressLint
import android.app.Notification
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import androidx.core.content.IntentCompat
import kotlin.time.Duration.Companion.minutes

/**
 * Rings until the alarm is answered or times out, with the alarm's notification as its own.
 *
 * A service does this and not [AlarmActivity], because Android only opens that screen when the
 * phone is locked or asleep, and won't let a closed app open a screen at all. It does let a
 * service start from an exact alarm, so the sound never depends on a screen appearing.
 */
class AlarmRingService : Service() {

    private val handler = Handler(Looper.getMainLooper())
    private var ringer: AlarmRinger? = null
    private var ringingNotifyId: Int? = null
    private val timeout = Runnable { halt(keepNotification = true) }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        instance = this
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val notification = intent?.let { IntentCompat.getParcelableExtra(it, EXTRA_NOTIFICATION, Notification::class.java) }
        if (intent == null || notification == null) {
            stopSelf()
            return START_NOT_STICKY
        }
        val notifyId = intent.getIntExtra(EXTRA_NOTIFY_ID, 0)

        // A newer alarm replaces a ringing one: the older notification stays behind,
        // unanswered, and the ring carries on for the new one.
        if (ringingNotifyId != null && ringingNotifyId != notifyId) {
            ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_DETACH)
        }
        val started = runCatching {
            val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SYSTEM_EXEMPTED
            } else 0
            ServiceCompat.startForeground(this, notifyId, notification, type)
        }.isSuccess
        if (!started) {
            // Refused after all: the alert still goes out as a plain notification. Its
            // full-screen intent opens the ring screen, which rings itself, on a locked phone.
            postPlain(notifyId, notification)
            stopSelf()
            return START_NOT_STICKY
        }

        ringer?.stop()
        ringer = AlarmRinger(applicationContext).also { it.start() }
        ringingNotifyId = notifyId
        handler.removeCallbacks(timeout)
        handler.postDelayed(timeout, RING_TIMEOUT.inWholeMilliseconds)
        // Not sticky: a ring the system killed must not come back minutes later.
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        handler.removeCallbacks(timeout)
        ringer?.stop()
        ringer = null
        ringingNotifyId = null
        if (instance === this) instance = null
        super.onDestroy()
    }

    // Ends the ring. [keepNotification] leaves the alert there to answer later (a
    // timeout, the ring screen closed, the app opened); false takes it away with the ring.
    private fun halt(keepNotification: Boolean) {
        if (ringingNotifyId == null) return
        handler.removeCallbacks(timeout)
        ringer?.stop()
        ringer = null
        ringingNotifyId = null
        ServiceCompat.stopForeground(
            this,
            if (keepNotification) ServiceCompat.STOP_FOREGROUND_DETACH else ServiceCompat.STOP_FOREGROUND_REMOVE,
        )
        stopSelf()
    }

    @SuppressLint("MissingPermission")
    private fun postPlain(notifyId: Int, notification: Notification) {
        runCatching { NotificationManagerCompat.from(this).notify(notifyId, notification) }
    }

    companion object {
        /** How long a ring nobody answers keeps going; the notification stays behind. */
        val RING_TIMEOUT = 2.minutes

        private const val EXTRA_NOTIFY_ID = "ring_notify_id"
        private const val EXTRA_NOTIFICATION = "ring_notification"

        // Everything that silences a ring runs in this process, so a reference is all it takes.
        @Volatile private var instance: AlarmRingService? = null

        /** True while a ring is sounding, so the ring screen does not start a second one. */
        fun isRinging(): Boolean = instance?.ringingNotifyId != null

        /**
         * Starts the ring for the alert posted under [notifyId]. Only call it as an alarm goes
         * off, which is what lets a closed app start it. Returns false when Android refuses,
         * so the caller can post the notification by itself.
         */
        fun start(context: Context, notifyId: Int, notification: Notification): Boolean =
            runCatching {
                ContextCompat.startForegroundService(
                    context,
                    Intent(context, AlarmRingService::class.java)
                        .putExtra(EXTRA_NOTIFY_ID, notifyId)
                        .putExtra(EXTRA_NOTIFICATION, notification),
                )
            }.isSuccess

        /**
         * Silences the ring for the alert posted under [notifyId], if that is the one
         * sounding. A ring for a different alert is left alone.
         */
        fun silence(notifyId: Int, keepNotification: Boolean) {
            Handler(Looper.getMainLooper()).post {
                val service = instance ?: return@post
                if (service.ringingNotifyId == notifyId) service.halt(keepNotification)
            }
        }

        /** Silences whatever is ringing and leaves its notification. */
        fun quieten() {
            Handler(Looper.getMainLooper()).post { instance?.halt(keepNotification = true) }
        }
    }
}
