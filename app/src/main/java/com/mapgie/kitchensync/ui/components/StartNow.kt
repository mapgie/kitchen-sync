package com.mapgie.kitchensync.ui.components

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import com.mapgie.kitchensync.data.model.Meal
import com.mapgie.kitchensync.data.model.PlannerData
import com.mapgie.kitchensync.engine.startNow
import com.mapgie.kitchensync.ui.planner.startNowText
import java.time.LocalDate
import java.time.LocalDateTime

/**
 * Starts [meal] this minute, after saying when that means serving, because it changes the plan
 * on both phones. [button] is left out for a meal that can't be started.
 */
@Composable
fun StartNow(data: PlannerData, meal: Meal, today: LocalDate, onStart: () -> Unit, button: @Composable (onClick: () -> Unit) -> Unit) {
    fun starting() = startNow(meal, data.foods.associateBy { it.id }, data.settings, LocalDateTime.now())
    var asking by rememberSaveable(meal.id) { mutableStateOf(false) }
    val start = remember(meal, data.foods, data.settings, today, asking) { starting() } ?: return

    button { asking = true }
    if (asking) {
        AlertDialog(
            onDismissRequest = { asking = false },
            title = { Text("Start ${meal.name} now?") },
            text = { Text(startNowText(start, today)) },
            confirmButton = { Button(onClick = { asking = false; onStart() }) { Text("Start now") } },
            dismissButton = { TextButton(onClick = { asking = false }) { Text("Cancel") } },
        )
    }
}
