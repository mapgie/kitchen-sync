package com.mapgie.kitchensync.ui.screens.alarm

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.mapgie.kitchensync.alarm.Alert
import com.mapgie.kitchensync.notification.NotificationHelper
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** Readable from across the kitchen, with buttons big enough for a floury thumb. */
@Composable
fun AlarmScreen(alert: Alert, onDone: () -> Unit, onSnooze: () -> Unit, onStop: () -> Unit) {
    Surface(Modifier.fillMaxSize()) {
        Column(Modifier.safeDrawingPadding().padding(24.dp), Arrangement.spacedBy(12.dp)) {
            Column(
                Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
                Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
                Alignment.CenterHorizontally,
            ) {
                Text(
                    alert.at.atZone(ZoneId.systemDefault()).format(TIME),
                    style = MaterialTheme.typography.displayLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                )
                Text(
                    alert.title,
                    Modifier.semantics { heading(); liveRegion = LiveRegionMode.Assertive },
                    style = MaterialTheme.typography.headlineLarge,
                    textAlign = TextAlign.Center,
                )
                if (alert.text.isNotEmpty()) {
                    Text(alert.text, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
                }
            }
            val big = Modifier.fillMaxWidth().heightIn(min = 72.dp)
            if (alert.tickIds.isNotEmpty()) {
                Button(onDone, big) { Text("Done", style = MaterialTheme.typography.titleLarge) }
            }
            if (alert.ids.isNotEmpty()) {
                OutlinedButton(onSnooze, big) { Text(NotificationHelper.snoozeLabel, style = MaterialTheme.typography.titleLarge) }
            }
            OutlinedButton(onStop, big) { Text("Stop", style = MaterialTheme.typography.titleLarge) }
        }
    }
}

private val TIME = DateTimeFormatter.ofPattern("HH:mm")
