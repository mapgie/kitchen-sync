package com.mapgie.kitchensync.alarm

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioManager
import android.media.MediaPlayer
import android.os.Build
import android.os.VibrationEffect
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.mapgie.kitchensync.R

/**
 * Plays one ding with a buzz, and stops. A service does it because Android 17 silences sound from
 * an app that's neither on screen nor running one, without any error.
 *
 * The sound and buzz count as an alarm, as a timer's do (see [AlarmRinger]). It's gone before
 * Android shows its notification, which it has to have.
 */
class StepDingService : Service() {
    private var player: MediaPlayer? = null

    override fun onBind(intent: Intent?) = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (!comeForward()) {
            stopSelf()
            return START_NOT_STICKY
        }
        vibrateAsAlarm(VibrationEffect.createOneShot(BUZZ_MS, VibrationEffect.DEFAULT_AMPLITUDE))
        player?.release()
        val session = getSystemService(AudioManager::class.java).generateAudioSessionId()
        player = runCatching { MediaPlayer.create(this, R.raw.ding, ALARM_SOUND, session) }.getOrNull()
        player?.setOnCompletionListener { stopSelf() }
        player?.start() ?: stopSelf()
        return START_NOT_STICKY
    }

    private fun comeForward() = runCatching {
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CHANNEL, getString(R.string.channel_dings_name), NotificationManager.IMPORTANCE_LOW),
        )
        val notification = NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_alarm)
            .setContentTitle("Next step in a few seconds")
            .setContentIntent(openApp(this))
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_DEFERRED)
            .build()
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_SYSTEM_EXEMPTED
        } else 0
        ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, type)
    }.onFailure { Log.e("StepDings", "Ding refused", it) }.isSuccess

    override fun onDestroy() {
        player?.release()
        player = null
        super.onDestroy()
    }

    companion object {
        private const val CHANNEL = "step_dings_v1"
        /** 1 and 2 belong to timers. */
        private const val NOTIFICATION_ID = 3
        private const val BUZZ_MS = 400L

        /** Only call it as an alarm goes off, which is what lets a closed app start it. */
        fun start(context: Context) {
            runCatching { ContextCompat.startForegroundService(context, Intent(context, StepDingService::class.java)) }
                .onFailure { Log.e("StepDings", "Ding not started", it) }
        }
    }
}
