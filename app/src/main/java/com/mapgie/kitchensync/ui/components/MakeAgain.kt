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
import androidx.compose.runtime.MutableState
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

/** Whether someone is choosing when to make a meal again. */
class MakeAgainState(choosing: MutableState<Boolean>, added: MutableState<String?>) {
    var choosing by choosing
        private set
    internal var added by added

    fun open() {
        choosing = true
        added = null
    }

    fun close() {
        choosing = false
    }
}

@Composable
fun rememberMakeAgain(meal: Meal): MakeAgainState {
    val choosing = rememberSaveable(meal.id) { mutableStateOf(false) }
    val added = rememberSaveable(meal.id) { mutableStateOf<String?>(null) }
    return remember(choosing, added) { MakeAgainState(choosing, added) }
}

/**
 * Asks for the day and time to make [meal] again, once [state] is opened, then says it's been added.
 * [onAdd] adds the new meal, and opens it if it's for [today].
 */
@Composable
fun MakeAgain(state: MakeAgainState, meal: Meal, today: LocalDate, onAdd: (LocalDate, String) -> Unit, modifier: Modifier = Modifier) {
    if (state.choosing) {
        WhenToMake(
            meal, today,
            onAdd = { day, serve ->
                onAdd(day, serve)
                state.close()
                state.added = addedText(day, serve, today).takeIf { day != today }
            },
            onCancel = state::close,
            modifier,
        )
    }
    state.added?.let { Text(it, modifier.semantics { liveRegion = LiveRegionMode.Polite }, style = MaterialTheme.typography.titleSmall) }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WhenToMake(meal: Meal, today: LocalDate, onAdd: (LocalDate, String) -> Unit, onCancel: () -> Unit, modifier: Modifier) {
    var date by rememberSaveable { mutableStateOf(today.toString()) }
    var serve by rememberSaveable { mutableStateOf(meal.serve) }
    val day = LocalDate.parse(date)
    val intoView = remember { BringIntoViewRequester() }
    LaunchedEffect(Unit) { intoView.bringIntoView() }
    Column(modifier.fillMaxWidth().bringIntoViewRequester(intoView), Arrangement.spacedBy(Dimens.cardGap)) {
        Text("Make again", Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium)
        DayAndTime(day, serve, { date = (it ?: day).toString() }, { serve = it }, from = today)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(Dimens.related)) {
            Button(onClick = { onAdd(day, serve) }) { Text(if (day == today) "Cook today" else "Add to meals") }
            TextButton(onClick = onCancel) { Text("Cancel") }
        }
    }
}
