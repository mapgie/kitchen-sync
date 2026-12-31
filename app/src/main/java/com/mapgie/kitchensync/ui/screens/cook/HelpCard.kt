package com.mapgie.kitchensync.ui.screens.cook

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.mapgie.kitchensync.data.model.PlannerData
import com.mapgie.kitchensync.engine.planMeal
import com.mapgie.kitchensync.ui.planner.day
import com.mapgie.kitchensync.ui.theme.Dimens
import com.mapgie.kitchensync.ui.theme.LocalChartColors
import java.time.LocalDateTime

/** Whether a meal is under way, from its first step until it's served. A late dinner can begin the day before. */
internal fun PlannerData.isCooking(now: LocalDateTime): Boolean {
    val today = now.toLocalDate()
    val foods = foods.associateBy { it.id }
    return meals.filter { meal -> meal.day()?.let { it in today.minusDays(1)..today.plusDays(1) } == true }
        .any { progress(planMeal(it, foods, settings), it, now).left != null }
}

/** Tells someone who was here before Help that there is some. */
@Composable
fun HelpCard(onOpen: () -> Unit, onDismiss: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Surface(color = LocalChartColors.current.deck) {
        Card(
            Modifier.fillMaxWidth().padding(horizontal = Dimens.page, vertical = Dimens.related),
            colors = CardDefaults.cardColors(scheme.secondaryContainer, scheme.onSecondaryContainer),
        ) {
            Column(Modifier.padding(start = Dimens.card, end = Dimens.card, top = Dimens.cardGap, bottom = Dimens.line)) {
                Text("There’s a Help section now", Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium)
                Text("Timers, changing the plan, cooking together and more. It’s at the top of Settings.")
                Row(Modifier.padding(top = 2.dp), Arrangement.spacedBy(Dimens.related)) {
                    TextButton(onOpen) { Text("Open Help") }
                    TextButton(onDismiss, Modifier.semantics { contentDescription = "Dismiss the note about Help" }) { Text("Dismiss") }
                }
            }
        }
    }
}
