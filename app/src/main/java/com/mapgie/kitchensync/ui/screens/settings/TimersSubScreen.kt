package com.mapgie.kitchensync.ui.screens.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.mapgie.kitchensync.alarm.DING_CHOICES
import com.mapgie.kitchensync.alarm.DingPreview
import com.mapgie.kitchensync.alarm.DingSound
import com.mapgie.kitchensync.alarm.MAX_MINUTES
import com.mapgie.kitchensync.alarm.dingText
import com.mapgie.kitchensync.alarm.withPreset
import com.mapgie.kitchensync.ui.components.ChoiceChips
import com.mapgie.kitchensync.ui.components.NumberInput
import com.mapgie.kitchensync.ui.components.Section
import com.mapgie.kitchensync.ui.theme.Dimens

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TimersSubScreen(viewModel: SettingsViewModel, onBack: () -> Unit) {
    val preferences = viewModel.preferences.collectAsState().value
    val presets = preferences.timerPresets
    var typed by rememberSaveable { mutableStateOf<Double?>(null) }
    val minutes = typed?.toInt()?.takeIf { it in 1..MAX_MINUTES }

    val context = LocalContext.current
    val preview = remember { DingPreview(context.applicationContext) }
    DisposableEffect(preview) { onDispose { preview.stop() } }

    SettingsSubScreenScaffold("Timers", onBack) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).imePadding().verticalScroll(rememberScrollState()).padding(Dimens.page)) {
            Section("Quick timers", help = "The buttons at the top of the Timers screen. Tap one here to remove it.") {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(Dimens.related), verticalArrangement = Arrangement.spacedBy(Dimens.related)) {
                    presets.forEach { preset ->
                        OutlinedButton(
                            { viewModel.setTimerPresets(presets - preset) },
                            Modifier.semantics { contentDescription = "Remove $preset minutes" },
                        ) {
                            Text("$preset min")
                            Icon(Icons.Default.Close, contentDescription = null, Modifier.padding(start = Dimens.line).size(18.dp))
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(Dimens.cardGap), verticalAlignment = Alignment.CenterVertically) {
                    NumberInput("Minutes", typed, { typed = it }, Modifier.width(140.dp), whole = true)
                    Button({ minutes?.let { viewModel.setTimerPresets(withPreset(presets, it)) }; typed = null }, enabled = minutes != null) { Text("Add") }
                }
            }
            DingSection(preferences.dingSeconds, viewModel::setDingSeconds)
            DingSoundSection(preferences.dingSound) { sound ->
                viewModel.setDingSound(sound)
                preview.play(sound)
            }
        }
    }
}

@Composable
internal fun DingSection(seconds: Int, onChoose: (Int) -> Unit) {
    Section(
        "Ding before a step",
        Modifier.padding(top = Dimens.section),
        help = "On Cook, tap the bell on a step to hear one ding just before it’s due, with a buzz. Choose how long before. This is only for this phone.",
    ) {
        ChoiceChips(DING_CHOICES.map { it to dingText(it) }, seconds, onChoose)
    }
}

/** Choosing a sound is also how to hear it, so [onChoose] is called for the chosen one too. */
@Composable
internal fun DingSoundSection(chosen: DingSound, onChoose: (DingSound) -> Unit) {
    Section(
        "Ding sound",
        Modifier.padding(top = Dimens.section),
        help = "Tap a sound to choose it and hear it, at your phone’s alarm volume. This is only for this phone. Timers use your phone’s own alarm sound.",
    ) {
        ChoiceChips(DingSound.entries.map { it to it.title }, chosen, onChoose)
    }
}
