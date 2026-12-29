package com.mapgie.kitchensync.ui.screens.cook

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.mapgie.kitchensync.data.model.PlannerData
import com.mapgie.kitchensync.ui.components.AppCard
import com.mapgie.kitchensync.ui.components.SoftText
import com.mapgie.kitchensync.ui.planner.FirstStep
import com.mapgie.kitchensync.ui.planner.kitchenText
import com.mapgie.kitchensync.ui.planner.plural
import com.mapgie.kitchensync.ui.planner.stepsLeft
import com.mapgie.kitchensync.ui.theme.Dimens

/** What Cook shows until there's a meal: how to get to the first one, ticked off as it's done. */
@Composable
internal fun FirstSteps(data: PlannerData, onKitchen: () -> Unit, onNewFood: () -> Unit, onPlan: () -> Unit) {
    val left = stepsLeft(data)
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(Dimens.page), Arrangement.spacedBy(Dimens.cardGap)) {
        Text("Three steps to your first meal", Modifier.padding(top = Dimens.related).semantics { heading() }, style = MaterialTheme.typography.headlineSmall)
        FirstStep.entries.forEach { step ->
            val done = step !in left
            val next = step == left.firstOrNull()
            when (step) {
                FirstStep.KITCHEN -> StepCard(
                    1, done, next, "Set up your kitchen",
                    if (done) kitchenText(data.settings.kitchen) else "Say what you cook with, and who for.",
                    if (done) "Change" else "Set up", onKitchen,
                )
                FirstStep.FOODS -> StepCard(
                    2, done, next, "Add your foods",
                    if (done) "${plural(data.foods.size, "food", "foods")} so far." else "One for each thing on the plate. Copy the time and temperature from the pack.",
                    if (done) "Add more" else "Add a food", onNewFood,
                )
                // Nothing to plan with until there's a food
                FirstStep.MEAL -> StepCard(
                    3, done, next, "Plan a meal", "Pick the foods and when you want to eat. The timings then show up here.",
                    "Plan a meal".takeIf { data.foods.isNotEmpty() }, onPlan,
                )
            }
        }
    }
}

@Composable
private fun StepCard(number: Int, done: Boolean, next: Boolean, title: String, detail: String, action: String?, onAction: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    // Beside the words, large text would leave them too narrow to read
    val scale = LocalDensity.current.fontScale
    val large = scale > 1.3f
    AppCard {
        Row(Modifier.padding(Dimens.card), Arrangement.spacedBy(12.dp)) {
            Box(
                Modifier.size(32.dp * scale.coerceIn(1f, 1.5f)).then(if (done) Modifier.background(scheme.primaryContainer, CircleShape) else Modifier.border(1.5.dp, scheme.outline, CircleShape)),
                Alignment.Center,
            ) {
                if (done) Icon(Icons.Default.Check, "Done", Modifier.size(20.dp), tint = scheme.onPrimaryContainer) else Text("$number", fontWeight = FontWeight.Bold)
            }
            Column(Modifier.weight(1f), Arrangement.spacedBy(Dimens.line)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                SoftText(detail)
                if (action != null && done && large) TextButton(onAction) { Text(action) }
                if (action != null && !done) {
                    val below = Modifier.padding(top = Dimens.line)
                    if (next) Button(onAction, below) { Text(action) } else OutlinedButton(onAction, below) { Text(action) }
                }
            }
            if (action != null && done && !large) TextButton(onAction) { Text(action) }
        }
    }
}
