package com.mapgie.kitchensync.alarm

import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.lifecycle.lifecycleScope
import com.mapgie.kitchensync.KitchenSyncApplication
import com.mapgie.kitchensync.ui.screens.alarm.AlarmScreen
import com.mapgie.kitchensync.ui.theme.SavedTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking

/**
 * Fills the screen while a timer rings, over the lock screen too. It makes no sound itself and
 * keeps nothing: it shows [CookingTimers.ringing], and closes when that's empty.
 *
 * Android opens it on a locked phone, and the app opens it when it's on screen already. If
 * another app is being used, Android shows the notification instead, which also has Dismiss.
 */
class AlarmActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        showOverLockScreen()

        val app = application as KitchenSyncApplication
        lifecycleScope.launch {
            app.cookingTimers.ringing.first { it.isEmpty() }
            finish()
        }
        val prefs = runBlocking { app.preferencesStore.preferences.first() }
        setContent {
            SavedTheme(app.preferencesStore, prefs) {
                val ringing by app.cookingTimers.ringing.collectAsState()
                if (ringing.isNotEmpty()) AlarmScreen(ringing, onDismiss = { app.appScope.launch { app.cookingTimers.dismiss() } })
            }
        }
    }

    private fun showOverLockScreen() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON)
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }
}
