package com.mapgie.kitchensync.ui.screens.cook

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.mapgie.kitchensync.alarm.CookTimer
import com.mapgie.kitchensync.alarm.TimerOffer
import com.mapgie.kitchensync.alarm.isFor
import com.mapgie.kitchensync.alarm.minutesLeft
import com.mapgie.kitchensync.ui.components.SoftText
import com.mapgie.kitchensync.ui.theme.Dimens
import java.time.Instant

/** Offers a timer for a step that's been ticked, or shows the one already running for it. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun StepTimer(
    offer: TimerOffer,
    timers: List<CookTimer>,
    now: Instant,
    /** Says whether the other phone has a timer, when it should. */
    otherPhone: (CookTimer) -> String?,
    onSet: (CookTimer) -> Unit,
    onCancel: (CookTimer) -> Unit,
    modifier: Modifier = Modifier,
) {
    var choosing by rememberSaveable(offer.mealId, offer.from.joinToString(), offer.to.joinToString()) { mutableStateOf(false) }
    val running = timers.find { it.isFor(offer) }
    fun set(timer: CookTimer) { onSet(timer); choosing = false }

    Column(modifier, Arrangement.spacedBy(Dimens.line)) {
        // Not "then", because other steps can come first
        SoftText("Timer for: ${offer.title}")
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(Dimens.related),
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            when {
                running != null -> {
                    Text("Timer: ${minutesLeft(running.ends, now).coerceAtLeast(0)} min left")
                    TextButton({ onCancel(running) }, Modifier.semantics { contentDescription = "Cancel the timer for ${offer.title}" }) { Text("Cancel") }
                }
                choosing -> {
                    OutlinedButton({ set(offer.full(Instant.now())) }) { Text("${offer.minutes} minute alarm") }
                    offer.remaining(now)?.let { OutlinedButton({ set(offer.rest()) }) { Text("Time remaining: $it min") } }
                    TextButton({ choosing = false }) { Text("Not now") }
                }
                else -> OutlinedButton(
                    // One tap, unless there are two lengths to choose from
                    { if (offer.remaining(now) == null) set(offer.full(Instant.now())) else choosing = true },
                    Modifier.semantics { contentDescription = "Set timer for ${offer.title}" },
                ) { Text("Set timer") }
            }
        }
        running?.let(otherPhone)?.let { SoftText(it) }
    }
}
