package com.mapgie.kitchensync.alarm

import android.content.Context
import android.media.AudioManager
import android.media.MediaPlayer
import androidx.annotation.RawRes
import com.mapgie.kitchensync.R

/**
 * The dings to choose from in Settings, in the order they're offered. Each is saved by its name
 * here, so a name can't change. A sound has to end within [LONGEST_DING_MS].
 */
enum class DingSound(val title: String, @RawRes val sound: Int) {
    DING_DING("Ding-ding", R.raw.ding),
    DING_DING_HIGH("High ding-ding", R.raw.ding_high),
    DING_DING_LOW("Low ding-ding", R.raw.ding_low),
    SINGLE("Single ding", R.raw.ding_single),
    TWO_NOTES("Two notes", R.raw.ding_two_notes),
    CHIME("Chime", R.raw.ding_chime),
    MARIMBA("Marimba", R.raw.ding_marimba),
    FANFARE("Fanfare", R.raw.ding_fanfare),
    BIKE_BELL("Bike bell", R.raw.ding_bike_bell);

    /** Ready to play once at the alarm volume, or null if the phone can't. Whoever asks has to release it. */
    fun player(context: Context): MediaPlayer? {
        val session = context.getSystemService(AudioManager::class.java).generateAudioSessionId()
        return runCatching { MediaPlayer.create(context, sound, ALARM_SOUND, session) }.getOrNull()
    }

    companion object {
        val USUAL = DING_DING

        /** The usual one if [name] is missing, or from a version of the app that had others. */
        fun named(name: String?) = entries.find { it.name == name } ?: USUAL
    }
}

const val LONGEST_DING_MS = 1_500L

/** Plays a ding as it's chosen in Settings. A new one cuts off the last. */
class DingPreview(private val context: Context) {
    private var player: MediaPlayer? = null

    fun play(ding: DingSound) {
        stop()
        player = ding.player(context)?.apply { start() }
    }

    fun stop() {
        player?.release()
        player = null
    }
}
