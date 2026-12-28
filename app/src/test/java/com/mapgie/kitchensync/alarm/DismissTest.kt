package com.mapgie.kitchensync.alarm

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Intent
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import com.mapgie.kitchensync.KitchenSyncApplication
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowAlarmManager
import java.time.Instant

/** The real service, notification and screen, on a pretend phone. An earlier version wouldn't stop ringing. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class DismissTest {
    private val app = ApplicationProvider.getApplicationContext<KitchenSyncApplication>()
    private val timers = app.cookingTimers

    private fun settle() = repeat(5) { Thread.sleep(50); shadowOf(Looper.getMainLooper()).idle() }
    private fun PendingIntent.saved(): Intent = shadowOf(this).savedIntent
    private fun service(start: Intent) =
        Robolectric.buildService(AlarmRingService::class.java, start).create().startCommand(0, 1).get().also { settle() }

    /** Runs a timer out, and returns what Android is asked to start. */
    private fun runOut(): Intent = runBlocking {
        ShadowAlarmManager.setCanScheduleExactAlarms(true)
        timers.set(quickTimer(1, Instant.now().minusSeconds(60)))
        val alarms = shadowOf(app.getSystemService(AlarmManager::class.java)).scheduledAlarms
        assertEquals(AlarmReceiver.ACTION_RING, alarms.single().operation!!.saved().action)
        timers.ring()
        checkNotNull(shadowOf(app).nextStartedService)
    }

    @Test
    fun `a finished timer rings and fills the screen, and Dismiss stops both`() {
        val service = service(runOut())
        val shown = shadowOf(service).lastForegroundNotification
        assertTrue(service.isSounding)
        // Android ignores a service's notification numbered 0, which would leave a ring with no Dismiss
        assertNotEquals(0, shadowOf(service).lastForegroundNotificationId)
        assertNotNull(shown.fullScreenIntent)
        // The channel mustn't make its own sound, because the app can't stop that one
        val channel = app.getSystemService(android.app.NotificationManager::class.java).getNotificationChannel(shown.channelId)
        assertEquals(null, channel.sound)

        val screen = Robolectric.buildActivity(AlarmActivity::class.java, shown.fullScreenIntent.saved()).setup().get()
        settle()
        assertFalse(screen.isFinishing)

        AlarmReceiver().onReceive(app, shown.actions.single { it.title == "Dismiss" }.actionIntent.saved())
        settle()
        assertFalse(service.isSounding)
        assertTrue(shadowOf(service).isStoppedBySelf)
        assertTrue(screen.isFinishing)
        assertTrue(runBlocking { timers.running.first() }.isEmpty())
    }

    @Test
    fun `dismissing before the sound has started keeps it from starting`() {
        val start = runOut()
        runBlocking { timers.dismiss() }
        val service = service(start)
        assertFalse(service.isSounding)
        assertTrue(shadowOf(service).isStoppedBySelf)
    }
}
