package com.mapgie.kitchensync.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import com.mapgie.kitchensync.data.model.Meal
import com.mapgie.kitchensync.ui.planner.addedText
import com.mapgie.kitchensync.ui.theme.Dimens
import java.time.LocalDate

/**
 * A meal's [buttons], which give way to choosing a day and time once one of them asks to make [meal] again.
 * [onAdd] adds the new meal, and opens it if it's for [today].
 */
@Composable
fun MakeAgain(
    meal: Meal,
    today: LocalDate,
    onAdd: (LocalDate, String) -> Unit,
    modifier: Modifier = Modifier,
    buttons: @Composable (onMakeAgain: () -> Unit) -> Unit,
) {
    var choosing by rememberSaveable(meal.id) { mutableStateOf(false) }
    var added by rememberSaveable(meal.id) { mutableStateOf<String?>(null) }
    Column(modifier.fillMaxWidth()) {
        if (choosing) {
            WhenToMake(
                meal, today,
                onAdd = { day, serve ->
                    onAdd(day, serve)
                    choosing = false
                    added = addedText(day, serve, today).takeIf { day != today }
                },
                onCancel = { choosing = false },
            )
        } else {
            added?.let { Text(it, Modifier.semantics { liveRegion = LiveRegionMode.Polite }, style = MaterialTheme.typography.titleSmall) }
            buttons { choosing = true; added = null }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WhenToMake(meal: Meal, today: LocalDate, onAdd: (LocalDate, String) -> Unit, onCancel: () -> Unit) {
    var date by rememberSaveable { mutableStateOf(today.toString()) }
    var serve by rememberSaveable { mutableStateOf(meal.serve) }
    val day = LocalDate.parse(date)
    val intoView = remember { BringIntoViewRequester() }
    LaunchedEffect(Unit) { intoView.bringIntoView() }
    Column(Modifier.bringIntoViewRequester(intoView), Arrangement.spacedBy(Dimens.related)) {
        Text("Make again", Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium)
        DayAndTime(day, serve, { date = (it ?: day).toString() }, { serve = it }, from = today)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(Dimens.related)) {
            Button(onClick = { onAdd(day, serve) }) { Text(if (day == today) "Cook today" else "Add to meals") }
            TextButton(onClick = onCancel) { Text("Cancel") }
        }
    }
}
