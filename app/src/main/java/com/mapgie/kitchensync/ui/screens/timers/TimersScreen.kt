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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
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
import com.mapgie.kitchensync.alarm.MAX_NAME
import com.mapgie.kitchensync.alarm.countdownText
import com.mapgie.kitchensync.alarm.quickTimer
import com.mapgie.kitchensync.ui.components.AlarmPermissions
import com.mapgie.kitchensync.ui.components.AppCard
import com.mapgie.kitchensync.ui.components.NumberInput
import com.mapgie.kitchensync.ui.components.ScreenTitle
import com.mapgie.kitchensync.ui.components.Section
import com.mapgie.kitchensync.ui.components.SoftText
import com.mapgie.kitchensync.ui.components.TextInput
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
            QuickTimer(presets) { minutes, name -> change { set(quickTimer(minutes, Instant.now(), name)) } }
            Section("Running") {
                if (timers.isEmpty()) SoftText("No timers running. When you tick off a step with a long wait after it, Cook offers you one.")
                timers.sortedBy { it.ends }.forEach { timer -> 
                    RunningTimer(timer, now, onRename = { change { rename(timer, it) } }, onCancel = { change { cancel(timer) } })
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun QuickTimer(presets: List<Int>, onStart: (minutes: Int, name: String) -> Unit) {
    var typed by rememberSaveable { mutableStateOf<Double?>(null) }
    var name by rememberSaveable { mutableStateOf("") }
    fun start(minutes: Int) { onStart(minutes, name); typed = null; name = "" }
    val minutes = typed?.toInt()?.takeIf { it in 1..MAX_MINUTES }
    Section("Quick timer") {
        TextInput("Name (optional)", name, { name = it }, placeholder = "Pasta", maxLength = MAX_NAME)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(Dimens.related), verticalArrangement = Arrangement.spacedBy(Dimens.related)) {
            presets.forEach { preset ->
                OutlinedButton({ start(preset) }, Modifier.semantics { contentDescription = "Start a $preset minute timer" }) { Text("$preset min") }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(Dimens.cardGap), verticalAlignment = Alignment.CenterVertically) {
            NumberInput("Minutes", typed, { typed = it }, Modifier.width(140.dp), whole = true)
            Button(onClick = { minutes?.let(::start) }, enabled = minutes != null) { Text("Start") }
        }
        SoftText("Choose your own in Settings, Timers.")
    }
}

@Composable
private fun RunningTimer(timer: CookTimer, now: Instant, onRename: (String) -> Unit, onCancel: () -> Unit) {
    var naming by remember { mutableStateOf(false) }
    if (naming) NameDialog(timer.title, onRename) { naming = false }
    AppCard {
        Row(Modifier.padding(Dimens.card), Arrangement.spacedBy(Dimens.cardGap), Alignment.CenterVertically) {
            Column(Modifier.weight(1f), Arrangement.spacedBy(Dimens.line)) {
                Text(countdownText(timer.ends, now), style = MaterialTheme.typography.headlineMedium)
                Text(timer.title, style = MaterialTheme.typography.titleMedium)
                val at = "Rings at ${timer.ends.atZone(ZoneId.systemDefault()).format(TIME)}"
                SoftText(if (timer.mealName.isEmpty()) at else "$at. ${timer.mealName}")
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                OutlinedButton(onCancel, Modifier.semantics { contentDescription = "Cancel ${timer.title}" }) { Text("Cancel") }
                TextButton({ naming = true }, Modifier.semantics { contentDescription = "Rename ${timer.title}" }) { Text("Rename") }
            }
        }
    }
}

@Composable
private fun NameDialog(current: String, onSave: (String) -> Unit, onClose: () -> Unit) {
    var name by rememberSaveable { mutableStateOf(current) }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("Name this timer", style = MaterialTheme.typography.titleLarge) },
        text = { TextInput("Name", name, { name = it }, maxLength = MAX_NAME) },
        confirmButton = { Button({ onSave(name); onClose() }, enabled = name.isNotBlank()) { Text("Save") } },
        dismissButton = { TextButton(onClose) { Text("Cancel") } },
    )
}

private val TIME = DateTimeFormatter.ofPattern("HH:mm")
