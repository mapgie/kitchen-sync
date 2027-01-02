package com.mapgie.kitchensync.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.History
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.mapgie.kitchensync.ui.planner.lastCookedText
import java.time.LocalDate

/** True with "Show last cooked on cards" on. It's always in a food's or meal's details. */
val LocalShowLastCooked = staticCompositionLocalOf { false }

/** For a card in a list, where it only shows if someone has asked for it. */
@Composable
fun LastCookedOnCard(day: LocalDate?, today: LocalDate) {
    if (LocalShowLastCooked.current) LastCookedLine(day, today)
}

/** When a food or meal was last cooked. Nothing at all until it has been. */
@Composable
fun LastCookedLine(day: LocalDate?, today: LocalDate, modifier: Modifier = Modifier) {
    if (day == null) return
    val colour = MaterialTheme.colorScheme.onSurfaceVariant
    Row(modifier, Arrangement.spacedBy(6.dp), Alignment.CenterVertically) {
        Icon(Icons.Default.History, contentDescription = null, Modifier.size(16.dp), tint = colour)
        Text(lastCookedText(day, today), style = MaterialTheme.typography.labelMedium, color = colour)
    }
}
