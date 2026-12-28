package com.mapgie.kitchensync.alarm

import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.util.Log
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.lifecycleScope
import com.mapgie.kitchensync.KitchenSyncApplication
import com.mapgie.kitchensync.notification.NotificationHelper
import com.mapgie.kitchensync.ui.screens.alarm.AlarmScreen
import com.mapgie.kitchensync.ui.theme.SavedTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking

/**
 * What a ringing alarm shows on a locked phone. On a phone in use, Android shows the
 * notification instead and this never opens.
 *
 * [AlarmRingService] makes the sound. This rings only if nothing else is, which happens when
 * Android refused the service. Leaving the screen by any route ends the ring.
 */
class AlarmActivity : ComponentActivity() {
    private val ringer by lazy { AlarmRinger(applicationContext) }
    private var alert by mutableStateOf<Alert?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        showOverLockScreen()
        alert = intent.alert()

        // The notification stays behind, so nothing is lost
        lifecycleScope.launch {
            delay(AlarmRingService.RING_TIMEOUT)
            finish()
        }

        val app = application as KitchenSyncApplication
        val prefs = runBlocking { app.preferencesStore.preferences.first() }
        setContent {
            SavedTheme(app.preferencesStore, prefs) {
                alert?.let { shown ->
                    fun answer(how: suspend CookingAlarms.(Alert, onSaved: () -> Unit) -> Unit) {
                        // In the app's scope, because this screen closes once it's saved. If it
                        // can't be saved, the screen stays and goes on ringing.
                        app.appScope.launch {
                            try {
                                app.cookingAlarms.how(shown) { runOnUiThread { finish() } }
                            } catch (e: Exception) {
                                Log.e("CookingAlarms", "Answer not saved", e)
                            }
                        }
                    }
                    AlarmScreen(
                        alert = shown,
                        onDone = { answer { alert, saved -> done(alert, saved) } },
                        onSnooze = { answer { alert, saved -> snooze(alert, saved) } },
                        onStop = { NotificationHelper.clear(this, shown.notifyId); finish() },
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        alert = intent.alert()
    }

    override fun onStart() {
        super.onStart()
        if (!AlarmRingService.isRinging()) ringer.start()
    }

    override fun onStop() {
        ringer.stop()
        super.onStop()
        // Turning the phone round comes through here too, and the alarm carries on
        if (!isChangingConfigurations) {
            alert?.let { AlarmRingService.silence(it.notifyId, keepNotification = true) }
            finish()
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
