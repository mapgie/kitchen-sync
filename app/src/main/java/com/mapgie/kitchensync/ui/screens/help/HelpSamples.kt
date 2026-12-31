package com.mapgie.kitchensync.ui.screens.help

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.mapgie.kitchensync.data.model.CookMethod
import com.mapgie.kitchensync.data.model.CookStep
import com.mapgie.kitchensync.data.model.FinishStep
import com.mapgie.kitchensync.data.model.Food
import com.mapgie.kitchensync.data.model.Meal
import com.mapgie.kitchensync.data.model.MealItem
import com.mapgie.kitchensync.data.model.MethodKind
import com.mapgie.kitchensync.data.model.PlannerSettings
import com.mapgie.kitchensync.data.model.SpecialStep
import com.mapgie.kitchensync.engine.JobKind
import com.mapgie.kitchensync.engine.planMeal
import com.mapgie.kitchensync.permission.PermissionHelper
import com.mapgie.kitchensync.ui.planner.HelpSample
import com.mapgie.kitchensync.ui.planner.TimelineNumber
import com.mapgie.kitchensync.ui.screens.cook.ChartNumber
import com.mapgie.kitchensync.ui.screens.cook.PlanChart
import com.mapgie.kitchensync.ui.screens.cook.StepBell
import com.mapgie.kitchensync.ui.screens.cook.StepRow
import com.mapgie.kitchensync.ui.screens.cook.WhatNow
import com.mapgie.kitchensync.ui.screens.cook.progress
import com.mapgie.kitchensync.ui.theme.LocalChartColors
import java.time.LocalDate

/** A made-up dinner, planned like any other, so the examples are the app's own cards and bars. */
private object ExampleDinner {
    private val foods = listOf(
        Food("potatoes", "Roast potatoes", cook = listOf(CookStep("oven", 60.0, temp = "200")), special = listOf(SpecialStep("Turn", 30, step = 0))),
        Food("chicken", "Roast chicken", cook = listOf(CookStep("oven", 45.0, temp = "200")), finish = listOf(FinishStep("Rest", 15.0))),
        Food("carrots", "Carrots", cook = listOf(CookStep("hob", 15.0))),
    )
    private val day = LocalDate.of(2026, 6, 14)
    private val meal = Meal("example", "Sunday dinner", date = "$day", serve = "18:00", items = foods.map { MealItem(it.id) })
    val plan = planMeal(
        meal, foods.associateBy { it.id },
        PlannerSettings(methods = listOf(CookMethod("oven", "Oven", MethodKind.OVEN), CookMethod("hob", "Hob", MethodKind.HOB))),
    )
    val turn = plan.jobs.first { it.kind == JobKind.TURN }.before

    /** As it's time to turn the potatoes, with everything before that done. */
    val turning = progress(
        plan, meal.copy(ticks = plan.jobs.filter { it.before > turn }.flatMap { it.keys }.associateWith { true }),
        day.atStartOfDay().plusMinutes((plan.serve - turn).toLong()),
    )

    /** The time now on the timeline, just before the turn so that the line and the ring can both be seen. */
    val now = turn + 3
    val numbers = listOf(
        ChartNumber(TimelineNumber.BAR.ordinal + 1, "Roast potatoes", plan.bars.first { it.what.startsWith("Roast potatoes") }.from, 14.dp),
        ChartNumber(TimelineNumber.RING.ordinal + 1, "Roast potatoes", turn, 22.dp),
        ChartNumber(TimelineNumber.NOW.ordinal + 1, "Carrots", now, (-15).dp),
    )
}

@Composable
internal fun Sample(sample: HelpSample) {
    when (sample) {
        HelpSample.NOTIFICATIONS -> {
            val context = LocalContext.current
            OutlinedButton({ context.startActivity(PermissionHelper.notificationSettingsIntent(context)) }) { Text("Open notification settings") }
        }
        HelpSample.TIMELINE -> TimelineSample()
        HelpSample.NOW -> Framed { WhatNow(ExampleDinner.plan, null, ExampleDinner.turning, emptyList(), { _, _ -> }, { _, _ -> }, {}, {}) }
        HelpSample.TIMER -> Framed {
            StepSample { StepRow("Potatoes into the oven", "", true, {}, "16:55", {}, label = { OutlinedButton({}) { Text("Set timer") } }) }
        }
        HelpSample.BELL -> Framed { StepSample { StepRow("Preheat the oven", "", false, {}, "16:35", {}, bell = { StepBell("", true) {} }) } }
        HelpSample.MOVED -> Framed { StepSample { StepRow("Chicken into the oven", "", false, {}, "17:15", {}, mark = "Moved from 16:57", onUndo = {}) } }
    }
}

/** Only a picture: it can't be tapped or reached with a keyboard, and isn't read out, as the words beside it say the same. */
@Composable
private fun Picture(content: @Composable () -> Unit) {
    Box(Modifier.clearAndSetSemantics {}.focusProperties { canFocus = false }) {
        content()
        // Takes the taps, and leaves scrolling to the page
        Box(Modifier.matchParentSize().pointerInput(Unit) {})
    }
}

/** The frame shows that it's an example. */
@Composable
private fun Framed(content: @Composable () -> Unit) = Picture {
    Surface(Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.medium, border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant), content = content)
}

/** Cuts off the line under a step, which the frame makes one too many. */
@Composable
private fun StepSample(content: @Composable () -> Unit) {
    Box(
        Modifier.padding(4.dp).clipToBounds().layout { step, constraints ->
            val placed = step.measure(constraints)
            layout(placed.width, placed.height - 2.dp.roundToPx()) { placed.place(0, 0) }
        },
    ) { content() }
}

@Composable
private fun TimelineSample() {
    val colours = LocalChartColors.current
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Picture {
            Surface(color = colours.deck, contentColor = colours.onDeck, shape = MaterialTheme.shapes.medium) {
                Box(Modifier.padding(10.dp)) { PlanChart(ExampleDinner.plan, ExampleDinner.now, selected = null, numbers = ExampleDinner.numbers) {} }
            }
        }
        TimelineNumber.entries.forEach { number ->
            Row(Modifier.clearAndSetSemantics { contentDescription = number.spoken }, Arrangement.spacedBy(12.dp)) {
                val scheme = MaterialTheme.colorScheme
                Surface(Modifier.size(24.dp), CircleShape, scheme.primary, scheme.onPrimary) {
                    // The same size as on the chart, whatever the text size
                    Box(contentAlignment = Alignment.Center) {
                        with(LocalDensity.current) { Text("${number.ordinal + 1}", fontSize = 13.dp.toSp(), lineHeight = 16.dp.toSp(), fontWeight = FontWeight.Bold) }
                    }
                }
                Text(number.text, color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodyLarge)
            }
        }
    }
}
