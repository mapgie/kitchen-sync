package com.mapgie.kitchensync.notification

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.mapgie.kitchensync.MainActivity
import com.mapgie.kitchensync.R
import com.mapgie.kitchensync.alarm.AlarmActivity
import com.mapgie.kitchensync.alarm.AlarmReceiver
import com.mapgie.kitchensync.alarm.AlarmRingService
import com.mapgie.kitchensync.alarm.CookTimer
import com.mapgie.kitchensync.alarm.CookingTogetherService
import com.mapgie.kitchensync.alarm.ringingText
import com.mapgie.kitchensync.alarm.ringingTitle

object NotificationHelper {
    // A channel's importance, sound and vibration can't be changed once it exists on a phone,
    // so changing any of them needs a new channel ID, and the old one added to OLD_CHANNELS.
    /** Silent on purpose. [AlarmRingService] makes the sound, and a channel's own alarm sound can go on looping after it stops. */
    private const val CHANNEL_RINGING = "timers_ringing_v1"

    /** For when Android won't start the service. One short sound. */
    private const val CHANNEL_PLAIN = "timers_plain_v1"
    private val OLD_CHANNELS = listOf("app_reminders_alarm_v1", "app_reminders_notif_v1", "app_reminders_silent_v1")

    /** For [CookingTogetherService]. Makes no sound and stays out of the way. */
    private const val CHANNEL_TOGETHER = "cooking_together_v1"
    const val TOGETHER_ID = 2

    /** There's one notification, whatever is ringing, so Dismiss can't be for the wrong one. Never 0: Android ignores that for a service. */
    const val TIMER_ID = 1

    private const val CLEAR_AFTER_MS = 30 * 60_000L

    fun createChannels(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java)
        OLD_CHANNELS.forEach(nm::deleteNotificationChannel)
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_RINGING, context.getString(R.string.channel_timers_name), NotificationManager.IMPORTANCE_HIGH).apply {
                description = context.getString(R.string.channel_timers_desc)
                setSound(null, null)
                enableVibration(false)
            },
        )
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_PLAIN, context.getString(R.string.channel_timers_plain_name), NotificationManager.IMPORTANCE_HIGH).apply {
                description = context.getString(R.string.channel_timers_plain_desc)
                enableVibration(true)
            },
        )
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_TOGETHER, context.getString(R.string.channel_together_name), NotificationManager.IMPORTANCE_LOW).apply {
                description = context.getString(R.string.channel_together_desc)
            },
        )
    }

    fun together(context: Context, mealName: String): Notification = NotificationCompat.Builder(context, CHANNEL_TOGETHER)
        .setSmallIcon(R.drawable.ic_alarm)
        .setContentTitle(if (mealName.isBlank()) "Cooking together" else "Cooking $mealName")
        .setContentText("Listening for timers set on the other phone.")
        .setContentIntent(
            PendingIntent.getActivity(
                context, 0,
                Intent(context, MainActivity::class.java).setPackage(context.packageName),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            ),
        )
        .setOngoing(true)
        .setSilent(true)
        .setPriority(NotificationCompat.PRIORITY_LOW)
        .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
        .build()

    /**
     * Shows [ringing] and starts the sound. Only call it as an alarm goes off: that's what lets
     * the sound start with the app closed. Returns false if nobody will notice it.
     */
    // Without permission Android drops the notification. The Timers and Cook screens ask for it.
    @SuppressLint("MissingPermission")
    fun ring(context: Context, ringing: List<CookTimer>): Boolean {
        if (AlarmRingService.start(context, notificationFor(context, ringing, CHANNEL_RINGING))) return true
        val notifications = NotificationManagerCompat.from(context)
        if (!notifications.areNotificationsEnabled()) return false
        notifications.notify(TIMER_ID, notificationFor(context, ringing, CHANNEL_PLAIN))
        return true
    }

    fun clear(context: Context) = NotificationManagerCompat.from(context).cancel(TIMER_ID)

    private fun notificationFor(context: Context, ringing: List<CookTimer>, channel: String): Notification {
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        val dismiss = PendingIntent.getBroadcast(
            context, 0,
            Intent(context, AlarmReceiver::class.java).setPackage(context.packageName).setAction(AlarmReceiver.ACTION_DISMISS),
            flags,
        )
        val fullScreen = PendingIntent.getActivity(
            context, 0,
            Intent(context, AlarmActivity::class.java).setPackage(context.packageName).setFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            flags,
        )
        val text = ringingText(ringing)
        return NotificationCompat.Builder(context, channel)
            .setSmallIcon(R.drawable.ic_alarm)
            .setContentTitle(ringingTitle(ringing))
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setWhen(ringing.minOf { it.ends }.toEpochMilli())
            .setShowWhen(true)
            .setContentIntent(fullScreen)
            .setFullScreenIntent(fullScreen, true)
            .setDeleteIntent(dismiss)
            .addAction(0, "Dismiss", dismiss)
            .setAutoCancel(true)
            .setTimeoutAfter(CLEAR_AFTER_MS)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .build()
    }
}
