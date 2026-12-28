package com.mapgie.kitchensync.ui.screens.timers

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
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
import com.mapgie.kitchensync.alarm.PastTimer
import com.mapgie.kitchensync.alarm.countdownText
import com.mapgie.kitchensync.alarm.quickTimer
import com.mapgie.kitchensync.alarm.text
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

/** A plain timer to set at the top, then every timer running on this phone, then the ones that have ended. */
@Composable
fun TimersScreen(
    timers: List<CookTimer>,
    past: List<PastTimer>,
    presets: List<Int>,
    change: (suspend CookingTimers.() -> Unit) -> Unit,
    /** Says whether the other phone has a timer, when it should. */
    otherPhone: (CookTimer) -> String? = { null },
) {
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
                    // Keyed, so a name half typed stays with its timer when another one ends
                    key(timer.started, timer.title) {
                        RunningTimer(timer, now, otherPhone(timer), onRename = { change { rename(timer, it) } }, onCancel = { change { cancel(timer) } })
                    }
                }
            }
            if (past.isNotEmpty()) {
                Section("Recent") {
                    val zone = ZoneId.systemDefault()
                    past.forEach { ended ->
                        PastTimer(ended, ended.text(now.atZone(zone).toLocalDate(), zone)) { change { ended.again(Instant.now())?.let { set(it) } } }
                    }
                    TextButton({ change { forgetPast() } }, Modifier.semantics { contentDescription = "Clear recent timers" }) { Text("Clear") }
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
private fun RunningTimer(timer: CookTimer, now: Instant, otherPhone: String?, onRename: (String) -> Unit, onCancel: () -> Unit) {
    // The name being typed, while it's being changed
    var name by remember { mutableStateOf<String?>(null) }
    AppCard {
        Row(Modifier.padding(Dimens.card), Arrangement.spacedBy(Dimens.cardGap), Alignment.CenterVertically) {
            Column(Modifier.weight(1f), Arrangement.spacedBy(Dimens.line)) {
                Text(countdownText(timer.ends, now), style = MaterialTheme.typography.headlineMedium)
                Text(timer.title, style = MaterialTheme.typography.titleMedium)
                val at = "Rings at ${timer.ends.atZone(ZoneId.systemDefault()).format(TIME)}"
                SoftText(if (timer.mealName.isEmpty()) at else "$at. ${timer.mealName}")
                otherPhone?.let { SoftText(it) }
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                OutlinedButton(onCancel, Modifier.semantics { contentDescription = "Cancel ${timer.title}" }) { Text("Cancel") }
                TextButton({ name = if (name == null) timer.title else null }, Modifier.semantics { contentDescription = "Rename ${timer.title}" }) { Text("Rename") }
            }
        }
        name?.let { typed ->
            Column(Modifier.padding(horizontal = Dimens.card).padding(bottom = Dimens.card), Arrangement.spacedBy(Dimens.related)) {
                TextInput("Name", typed, { name = it }, maxLength = MAX_NAME)
                Row(horizontalArrangement = Arrangement.spacedBy(Dimens.related)) {
                    Button({ onRename(typed); name = null }, enabled = typed.isNotBlank()) { Text("Save") }
                    TextButton({ name = null }) { Text("Not now") }
                }
            }
        }
    }
}

/** Plainer than a running one, which matters more. */
@Composable
private fun PastTimer(timer: PastTimer, ended: String, onAgain: () -> Unit) {
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(Dimens.cardGap), Alignment.CenterVertically) {
        Column(Modifier.weight(1f).semantics(mergeDescendants = true) {}, Arrangement.spacedBy(Dimens.line)) {
            Text(timer.title, style = MaterialTheme.typography.titleMedium)
            SoftText(listOfNotNull(timer.minutes?.let { "$it min" }, ended, timer.mealName.ifEmpty { null }).joinToString(". "))
        }
        timer.minutes?.let {
            OutlinedButton(onAgain, Modifier.semantics { contentDescription = "Start ${timer.title} again, $it min" }) { Text("Start again") }
        }
    }
}

private val TIME = DateTimeFormatter.ofPattern("HH:mm")
