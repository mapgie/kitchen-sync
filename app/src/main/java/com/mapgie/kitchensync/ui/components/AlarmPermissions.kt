package com.mapgie.kitchensync.ui.components

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.core.app.ActivityCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.mapgie.kitchensync.permission.PermissionHelper
import com.mapgie.kitchensync.ui.screens.settings.PermissionWarningBanner

private enum class Missing(val message: String, val settings: (Context) -> Intent) {
    NOTIFICATIONS("Allow notifications, so timers can tell you when they finish.", PermissionHelper::notificationSettingsIntent),
    EXACT_ALARMS("Allow alarms and reminders, so timers and dings are on time.", PermissionHelper::exactAlarmSettingsIntent),
    FULL_SCREEN("Allow full screen notifications, so timers show on a locked phone.", PermissionHelper::fullScreenIntentSettingsIntent),
}

private fun firstMissing(context: Context, dingsOnly: Boolean) = when {
    dingsOnly -> Missing.EXACT_ALARMS.takeIf { !PermissionHelper.canScheduleExactAlarms(context) }
    !PermissionHelper.areNotificationsEnabled(context) -> Missing.NOTIFICATIONS
    !PermissionHelper.canScheduleExactAlarms(context) -> Missing.EXACT_ALARMS
    !PermissionHelper.canUseFullScreenIntent(context) -> Missing.FULL_SCREEN
    else -> null
}

/**
 * Asks for whatever timers still need, one thing at a time. Shows nothing once they have it all.
 * With [dingsOnly], asks just for what a ding before a step needs.
 */
@Composable
fun AlarmPermissions(modifier: Modifier = Modifier, dingsOnly: Boolean = false) {
    val context = LocalContext.current
    var missing by remember { mutableStateOf(firstMissing(context, dingsOnly)) }
    // People come back from the Settings app without this screen starting again
    LifecycleResumeEffect(dingsOnly) {
        missing = firstMissing(context, dingsOnly)
        onPauseOrDispose {}
    }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        missing = firstMissing(context, dingsOnly)
        // Android has stopped showing the question, so the only way left is through Settings
        val refused = !granted && context is Activity && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            !ActivityCompat.shouldShowRequestPermissionRationale(context, Manifest.permission.POST_NOTIFICATIONS)
        if (refused) context.startActivity(PermissionHelper.notificationSettingsIntent(context))
    }
    missing?.let { it ->
        PermissionWarningBanner(it.message, modifier = modifier, onAllow = {
            if (it == Missing.NOTIFICATIONS && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                ask.launch(Manifest.permission.POST_NOTIFICATIONS)
            } else {
                context.startActivity(it.settings(context))
            }
        })
    }
}
