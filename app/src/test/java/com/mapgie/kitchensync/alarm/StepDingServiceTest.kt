package com.mapgie.kitchensync.alarm

import android.app.Application
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.os.Vibrator
import androidx.test.core.app.ApplicationProvider
import com.mapgie.kitchensync.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class StepDingServiceTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()

    @Test
    fun `a ding comes from a foreground service, which Android 17 needs, with a buzz for anyone who can't hear it`() {
        @Suppress("DEPRECATION")
        val vibrator = shadowOf(context.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator)
        vibrator.setHasVibrator(true)
        val service = Robolectric.buildService(StepDingService::class.java, Intent()).create().startCommand(0, 1).get()
        assertNotNull(shadowOf(service).lastForegroundNotification)
        assertTrue(shadowOf(service).lastForegroundNotificationId != 0)
        assertEquals(400L, vibrator.milliseconds)
    }

    @Test
    fun `it uses the alarm volume, and the sound is about a second long`() {
        assertEquals(AudioAttributes.USAGE_ALARM, ALARM_SOUND.usage)
        val bytes = context.resources.openRawResource(R.raw.ding).use { it.readBytes() }
        // The last page of an Ogg file says how many samples came before
        val page = String(bytes, Charsets.ISO_8859_1).lastIndexOf("OggS")
        val samples = (0..7).sumOf { (bytes[page + 6 + it].toLong() and 0xff) shl (8 * it) }
        assertTrue(samples / 44_100.0 in 0.5..1.5)
    }
}
