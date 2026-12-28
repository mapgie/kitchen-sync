package com.mapgie.kitchensync.ui.screens.timers

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.mapgie.kitchensync.alarm.CookTimer
import com.mapgie.kitchensync.alarm.CookingTimers
import com.mapgie.kitchensync.alarm.MAX_MINUTES
import com.mapgie.kitchensync.alarm.countdownText
import com.mapgie.kitchensync.alarm.quickTimer
import com.mapgie.kitchensync.ui.components.AlarmPermissions
import com.mapgie.kitchensync.ui.components.AppCard
import com.mapgie.kitchensync.ui.components.NumberInput
import com.mapgie.kitchensync.ui.components.ScreenTitle
import com.mapgie.kitchensync.ui.components.Section
import com.mapgie.kitchensync.ui.components.SoftText
import com.mapgie.kitchensync.ui.theme.Dimens
import kotlinx.coroutines.delay
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** A plain timer to set at the top, then every timer running on this phone. */
@Composable
fun TimersScreen(timers: List<CookTimer>, presets: List<Int>, change: (suspend CookingTimers.() -> Unit) -> Unit) {
    val now by produceState(Instant.now()) {
        while (true) {
            // Just after each second turns, so none is skipped
            delay(1_000 - System.currentTimeMillis() % 1_000)
            value = Instant.now()
        }
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        ScreenTitle("Timers")
        Column(Modifier.padding(Dimens.page), Arrangement.spacedBy(Dimens.section)) {
            AlarmPermissions()
            QuickTimer(presets) { minutes -> change { set(quickTimer(minutes, Instant.now())) } }
            Section("Running") {
                if (timers.isEmpty()) SoftText("No timers running. When you tick off a step with a long wait after it, Cook offers you one.")
                timers.sortedBy { it.ends }.forEach { timer -> RunningTimer(timer, now) { change { cancel(timer) } } }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun QuickTimer(presets: List<Int>, onStart: (Int) -> Unit) {
    var typed by rememberSaveable { mutableStateOf<Double?>(null) }
    val minutes = typed?.toInt()?.takeIf { it in 1..MAX_MINUTES }
    Section("Quick timer") {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(Dimens.related), verticalArrangement = Arrangement.spacedBy(Dimens.related)) {
            presets.forEach { preset ->
                OutlinedButton({ onStart(preset) }, Modifier.semantics { contentDescription = "Start a $preset minute timer" }) { Text("$preset min") }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(Dimens.cardGap), verticalAlignment = Alignment.CenterVertically) {
            NumberInput("Minutes", typed, { typed = it }, Modifier.width(140.dp), whole = true)
            Button(onClick = { minutes?.let(onStart); typed = null }, enabled = minutes != null) { Text("Start") }
        }
        SoftText("Choose your own in Settings, Timers.")
    }
}

@Composable
private fun RunningTimer(timer: CookTimer, now: Instant, onCancel: () -> Unit) {
    AppCard {
        Row(Modifier.padding(Dimens.card), Arrangement.spacedBy(Dimens.cardGap), Alignment.CenterVertically) {
            Column(Modifier.weight(1f), Arrangement.spacedBy(Dimens.line)) {
                Text(countdownText(timer.ends, now), style = MaterialTheme.typography.headlineMedium)
                Text(timer.title, style = MaterialTheme.typography.titleMedium)
                val at = "Rings at ${timer.ends.atZone(ZoneId.systemDefault()).format(TIME)}"
                SoftText(if (timer.mealName.isEmpty()) at else "$at. ${timer.mealName}")
            }
            OutlinedButton(onCancel, Modifier.semantics { contentDescription = "Cancel ${timer.title}" }) { Text("Cancel") }
        }
    }
}

private val TIME = DateTimeFormatter.ofPattern("HH:mm")
