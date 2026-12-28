package com.mapgie.kitchensync.notification

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.net.Uri
import android.os.Bundle
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.mapgie.kitchensync.MainActivity
import com.mapgie.kitchensync.R
import com.mapgie.kitchensync.alarm.AlarmActionReceiver
import com.mapgie.kitchensync.alarm.AlarmActivity
import com.mapgie.kitchensync.alarm.AlarmRingService
import com.mapgie.kitchensync.alarm.AlarmStyle
import com.mapgie.kitchensync.alarm.Alert
import com.mapgie.kitchensync.alarm.SNOOZE
import com.mapgie.kitchensync.alarm.putAlert

object NotificationHelper {
    // One channel for each style. A channel's importance, sound and vibration can't be changed
    // once it exists on a phone, so changing any of them needs a new channel ID.
    const val CHANNEL_APP_REMINDERS_ALARM  = "app_reminders_alarm_v1"
    const val CHANNEL_APP_REMINDERS_NOTIF  = "app_reminders_notif_v1"
    const val CHANNEL_APP_REMINDERS_SILENT = "app_reminders_silent_v1"

    private const val EXTRA_STEP_IDS = "step_ids"
    private const val CLEAR_AFTER_MS = 30 * 60_000L

    val snoozeLabel = "Again in ${SNOOZE.toMinutes()} min"

    fun createChannels(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java)

        nm.createNotificationChannel(
            NotificationChannel(
                CHANNEL_APP_REMINDERS_ALARM,
                context.getString(R.string.channel_app_reminders_alarm_name),
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = context.getString(R.string.channel_app_reminders_alarm_desc)
                setSound(RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM), soundFor(AudioAttributes.USAGE_ALARM))
                enableVibration(true)
            }
        )
        nm.createNotificationChannel(
            NotificationChannel(
                CHANNEL_APP_REMINDERS_NOTIF,
                context.getString(R.string.channel_app_reminders_notif_name),
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = context.getString(R.string.channel_app_reminders_notif_desc)
                setSound(RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION), soundFor(AudioAttributes.USAGE_NOTIFICATION))
                enableVibration(true)
            }
        )
        nm.createNotificationChannel(
            NotificationChannel(
                CHANNEL_APP_REMINDERS_SILENT,
                context.getString(R.string.channel_app_reminders_silent_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = context.getString(R.string.channel_app_reminders_silent_desc)
                setSound(null, null)
                enableVibration(false)
            }
        )
    }

    private fun soundFor(usage: Int) = AudioAttributes.Builder()
        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
        .setUsage(usage)
        .build()

    /**
     * Shows [alert], and rings if that's the [style]. Only call it as an alarm goes off:
     * that's what lets the ringing start with the app closed. Returns false if nobody will notice it.
     */
    // Without permission Android drops the notification. The Cook and Alarms screens ask for it.
    @SuppressLint("MissingPermission")
    fun deliver(context: Context, alert: Alert, style: AlarmStyle): Boolean {
        val notification = notificationFor(context, alert, style)
        if (style == AlarmStyle.ALARM && AlarmRingService.start(context, alert.notifyId, notification)) return true
        val notifications = NotificationManagerCompat.from(context)
        if (!notifications.areNotificationsEnabled()) return false
        notifications.notify(alert.notifyId, notification)
        return true
    }

    /** Stops the ringing, if it's this alert that's ringing, and takes its notification away. */
    fun clear(context: Context, notifyId: Int) {
        // While it rings, the notification belongs to the service and cancel can't remove it
        AlarmRingService.silence(notifyId, keepNotification = false)
        NotificationManagerCompat.from(context).cancel(notifyId)
    }

    /** Clears alerts for steps that have since been done. [left] holds the steps that haven't. */
    fun clearFinished(context: Context, left: Set<String>) {
        context.getSystemService(NotificationManager::class.java).activeNotifications.forEach { shown ->
            val ids = shown.notification.extras.getStringArray(EXTRA_STEP_IDS).orEmpty()
            if (ids.isNotEmpty() && ids.none { it in left }) clear(context, shown.id)
        }
    }

    private fun notificationFor(context: Context, alert: Alert, style: AlarmStyle): Notification {
        val channel = when (style) {
            AlarmStyle.ALARM -> CHANNEL_APP_REMINDERS_ALARM
            AlarmStyle.NOTIFICATION -> CHANNEL_APP_REMINDERS_NOTIF
            AlarmStyle.SILENT -> CHANNEL_APP_REMINDERS_SILENT
        }
        fun action(name: String) = PendingIntent.getBroadcast(
            context, 0,
            Intent(context, AlarmActionReceiver::class.java)
                .setPackage(context.packageName).setAction(name).setData(uriOf(alert)).putAlert(alert),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        return NotificationCompat.Builder(context, channel)
            .setSmallIcon(R.drawable.ic_alarm)
            .setContentTitle(alert.title)
            .setContentText(alert.text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(alert.text))
            .setWhen(alert.at.toEpochMilli())
            .setShowWhen(true)
            .setContentIntent(
                PendingIntent.getActivity(
                    context, 0,
                    Intent(context, MainActivity::class.java)
                        .setPackage(context.packageName).setFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                )
            )
            .setAutoCancel(true)
            // Someone who cooks without ticking things off shouldn't end up with a pile of these
            .setTimeoutAfter(CLEAR_AFTER_MS)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .addExtras(Bundle().apply { putStringArray(EXTRA_STEP_IDS, alert.ids.toTypedArray()) })
            .setDeleteIntent(action(AlarmActionReceiver.ACTION_STOP))
            .apply {
                if (alert.tickIds.isNotEmpty()) addAction(0, "Done", action(AlarmActionReceiver.ACTION_DONE))
                if (alert.ids.isNotEmpty()) addAction(0, snoozeLabel, action(AlarmActionReceiver.ACTION_SNOOZE))
                if (style == AlarmStyle.ALARM) {
                    addAction(0, "Stop", action(AlarmActionReceiver.ACTION_STOP))
                    setCategory(NotificationCompat.CATEGORY_ALARM)
                    setFullScreenIntent(ringScreen(context, alert), true)
                } else {
                    setCategory(NotificationCompat.CATEGORY_REMINDER)
                }
            }
            .build()
    }

    /** Shown over the lock screen. Clearing the task swaps an older alarm's screen for this one. */
    private fun ringScreen(context: Context, alert: Alert) = PendingIntent.getActivity(
        context, 0,
        Intent(context, AlarmActivity::class.java)
            .setPackage(context.packageName).setData(uriOf(alert)).putAlert(alert)
            .setFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    /** Android tells pending intents apart by address and not by extras, so each alert needs its own. */
    private fun uriOf(alert: Alert) = Uri.fromParts("kitchensync", "alert/${alert.notifyId}", null)
}
