package com.mapgie.kitchensync.alarm

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager

/**
 * Loops the phone's alarm sound and vibrates. Both count as an alarm to Android, so they
 * use the alarm volume and get through Do Not Disturb the way a clock alarm does,
 * whatever the notification's own channel is set to.
 */
class AlarmRinger(private val context: Context) {

    private var player: MediaPlayer? = null
    private var vibrator: Vibrator? = null

    fun start() {
        if (player != null) return
        startSound()
        startVibration()
    }

    fun stop() {
        player?.let { p ->
            runCatching { if (p.isPlaying) p.stop() }
            p.release()
        }
        player = null
        vibrator?.cancel()
        vibrator = null
    }

    // A phone with no alarm sound set falls back to the ringtone, then the notification
    // sound, rather than ringing silently.
    private fun startSound() {
        val candidates = listOf(
            RingtoneManager.TYPE_ALARM,
            RingtoneManager.TYPE_RINGTONE,
            RingtoneManager.TYPE_NOTIFICATION,
        ).mapNotNull { RingtoneManager.getDefaultUri(it) }
        for (uri in candidates) {
            val started = tryPlay(uri)
            if (started != null) {
                player = started
                return
            }
        }
    }

    private fun tryPlay(uri: Uri): MediaPlayer? {
        val mp = MediaPlayer()
        return runCatching {
            mp.setAudioAttributes(ALARM_SOUND)
            mp.setDataSource(context, uri)
            mp.isLooping = true
            mp.prepare()
            mp.start()
            mp
        }.getOrElse {
            mp.release()
            null
        }
    }

    private fun startVibration() {
        vibrator = context.vibrateAsAlarm(VibrationEffect.createWaveform(longArrayOf(0, 700, 500), 0))
    }
}

/** Android treats this as an alarm, so it uses the alarm volume and gets through Do Not Disturb. */
internal val ALARM_SOUND: AudioAttributes = AudioAttributes.Builder()
    .setUsage(AudioAttributes.USAGE_ALARM)
    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
    .build()

/** Returns what's vibrating, or null when the phone can't. */
internal fun Context.vibrateAsAlarm(effect: VibrationEffect): Vibrator? {
    val v = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        (getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
    } else {
        @Suppress("DEPRECATION")
        getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
    } ?: return null
    if (!v.hasVibrator()) return null
    runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            v.vibrate(effect, VibrationAttributes.createForUsage(VibrationAttributes.USAGE_ALARM))
        } else {
            @Suppress("DEPRECATION")
            v.vibrate(effect, ALARM_SOUND)
        }
    }
    return v
}
