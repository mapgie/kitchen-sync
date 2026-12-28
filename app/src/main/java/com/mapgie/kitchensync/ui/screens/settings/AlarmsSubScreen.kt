package com.mapgie.kitchensync.ui.screens.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import com.mapgie.kitchensync.alarm.AlarmStyle
import com.mapgie.kitchensync.ui.components.AlarmPermissions
import com.mapgie.kitchensync.ui.components.Picker
import com.mapgie.kitchensync.ui.components.Section
import com.mapgie.kitchensync.ui.components.SoftText
import com.mapgie.kitchensync.ui.theme.Dimens

/** Long enough to lock the phone first. An alarm tried with the app still open proves little. */
private const val TEST_SECONDS = 60L

@Composable
fun AlarmsSubScreen(viewModel: SettingsViewModel, onTest: (seconds: Long) -> Unit, onBack: () -> Unit) {
    val prefs by viewModel.preferences.collectAsState()
    val style = AlarmStyle.of(prefs.alarmStyle)
    var testing by rememberSaveable { mutableStateOf(false) }

    SettingsSubScreenScaffold("Alarms", onBack) { padding ->
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(padding).padding(Dimens.page),
            Arrangement.spacedBy(Dimens.section),
        ) {
            SwitchRow(
                label = "Alarms on this phone",
                supportingText = "One for each step, at the time in the plan. Every phone has its own switch.",
                checked = prefs.alarmsOn,
                onCheckedChange = viewModel::setAlarmsOn,
            )
            if (prefs.alarmsOn) {
                AlarmPermissions(rings = style == AlarmStyle.ALARM)
                Picker(
                    "How they reach you", style,
                    listOf(
                        AlarmStyle.ALARM to "Ring like an alarm",
                        AlarmStyle.NOTIFICATION to "Notification with a sound",
                        AlarmStyle.SILENT to "Silent notification",
                    ),
                    { viewModel.setAlarmStyle(it.name) }, Modifier.fillMaxWidth(),
                )
                Section("Try it", help = "Rings in a minute, so you can lock your phone or leave the app first.") {
                    OutlinedButton(onClick = { onTest(TEST_SECONDS); testing = true }) { Text("Test alarm") }
                    if (testing) SoftText("Set for a minute from now.", Modifier.semantics { liveRegion = LiveRegionMode.Polite })
                }
                Section("Cooking together") {
                    SoftText("Ticking a step off, or entering when you did it, updates the alarms on both phones. Stopping an alarm only quietens the phone you’re holding.")
                    SoftText("A locked phone checks for changes every few minutes, and again just before it rings. With no internet it rings by the last plan it saw.")
                }
            }
        }
    }
}
