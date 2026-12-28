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
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.mapgie.kitchensync.alarm.CookTimer
import com.mapgie.kitchensync.ui.theme.Dimens

/** Readable from across the kitchen, with one button, big enough for a floury thumb. */
@Composable
fun AlarmScreen(ringing: List<CookTimer>, onDismiss: () -> Unit) {
    Surface(Modifier.fillMaxSize()) {
        Column(Modifier.safeDrawingPadding().padding(Dimens.section), Arrangement.spacedBy(Dimens.section)) {
            Column(
                Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
                Arrangement.spacedBy(Dimens.section, Alignment.CenterVertically),
                Alignment.CenterHorizontally,
            ) {
                Text("Time’s up", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary)
                ringing.forEach { timer ->
                    Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(Dimens.related), Alignment.CenterHorizontally) {
                        Text(
                            timer.title,
                            Modifier.semantics { heading(); liveRegion = LiveRegionMode.Assertive },
                            style = MaterialTheme.typography.displaySmall,
                            textAlign = TextAlign.Center,
                        )
                        // A quick timer's own text only repeats the line at the top
                        if (timer.mealId.isNotEmpty() && timer.detail.isNotEmpty()) {
                            Text(timer.detail, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
                        }
                    }
                }
            }
            Button(onDismiss, Modifier.fillMaxWidth().heightIn(min = 96.dp)) {
                Text("Dismiss", style = MaterialTheme.typography.headlineMedium)
            }
        }
    }
}
