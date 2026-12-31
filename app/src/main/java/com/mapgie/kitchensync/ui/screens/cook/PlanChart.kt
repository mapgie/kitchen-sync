package com.mapgie.kitchensync.ui.screens.cook

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.mapgie.kitchensync.engine.BarGroup
import com.mapgie.kitchensync.engine.BarKind
import com.mapgie.kitchensync.engine.BarSpan
import com.mapgie.kitchensync.engine.MealPlan
import com.mapgie.kitchensync.engine.PlanBar
import com.mapgie.kitchensync.engine.chartBoxes
import com.mapgie.kitchensync.engine.clockTime
import com.mapgie.kitchensync.engine.drawnSpans
import com.mapgie.kitchensync.ui.components.BarSwatch
import com.mapgie.kitchensync.ui.components.drawTimelineBar
import com.mapgie.kitchensync.ui.planner.degrees
import com.mapgie.kitchensync.ui.planner.numberText
import com.mapgie.kitchensync.ui.planner.plural
import com.mapgie.kitchensync.ui.theme.ChartColors
import com.mapgie.kitchensync.ui.theme.LocalBeyondColour
import com.mapgie.kitchensync.ui.theme.LocalChartColors
import com.mapgie.kitchensync.ui.theme.LocalTimelineLook
import com.mapgie.kitchensync.ui.theme.TimelineLook
import com.mapgie.kitchensync.ui.theme.TimelineSlot
import kotlin.math.max

private val LABEL_WIDTH = 108.dp
private val ROW_HEIGHT = 40.dp
private val BAR_HEIGHT = 22.dp
private val SHORTEST_PREP = 14.dp

/** A number on the chart, for Help to explain. It goes [aside] of the time [before] serving, on [row]. */
data class ChartNumber(val number: Int, val row: String, val before: Int, val aside: Dp = 0.dp)

/**
 * What's in each oven and on the hob over time. Tapping a coloured section shows its times below.
 *
 * Each bar has the look chosen in Settings. With "WCAG accessible colours" on, its name is above it too.
 *
 * @param now minutes before serving, for the line showing the time now, or null to leave it off.
 * @param numbers drawn on top, whatever the size of the text. Only Help has any.
 */
@Composable
fun PlanChart(plan: MealPlan, now: Int?, selected: PlanBar?, numbers: List<ChartNumber> = emptyList(), onSelect: (PlanBar?) -> Unit) {
    val colours = LocalChartColors.current
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        plan.chartBoxes().forEach { (group, oven, rows) ->
            Column(
                Modifier.fillMaxWidth()
                    .background(colours.panel, RoundedCornerShape(16.dp))
                    .padding(horizontal = 12.dp, vertical = 8.dp),
            ) {
                val title = when (group) {
                    BarGroup.PREP -> "Prep"
                    BarGroup.SIDE -> "Waiting and resting"
                    BarGroup.TOP -> "Hob, grill and microwave"
                    BarGroup.OVEN -> plan.ovens.getOrNull(oven ?: 0)
                        ?.let { "${it.name}: ${numberText(it.temp)}${degrees(it.fan)}" } ?: "Oven"
                }
                Text(title, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                rows.forEach { ChartRow(it.name, it.bars, plan, now, selected, numbers.filter { n -> n.row == it.name }, onSelect) }
            }
        }
        TimeAxis(plan)
        Text(
            selected?.let { bar -> describe(bar, plan) } ?: if (LocalBeyondColour.current) "Tap a section to see its times." else "Tap a coloured section to see its times.",
            Modifier.fillMaxWidth()
                .background(colours.panel, RoundedCornerShape(14.dp))
                .padding(horizontal = 16.dp, vertical = 12.dp)
                .semantics { liveRegion = LiveRegionMode.Polite },
            style = MaterialTheme.typography.bodyMedium,
        )
        ChartKey(plan)
    }
}

/** "Chips, in oven 2: 25 minutes (17:30-17:55). Turn at 17:42." */
internal fun describe(bar: PlanBar, plan: MealPlan): String {
    fun at(before: Int) = clockTime(plan.serve, before)
    val marks = bar.marks.groupBy { it.text }
        .map { (text, times) -> " $text at ${times.joinToString(", ") { at(it.before) }}." }.joinToString("")
    return "${bar.what}: ${plural(bar.from - bar.to, "minute", "minutes")} (${at(bar.from)}-${at(bar.to)}).$marks"
}

/** Maps minutes before serving to a distance across the chart, from 0 to 1. */
private fun MealPlan.across(before: Int): Float = (start - before).toFloat() / max(1, start - end)

private fun gridTimes(plan: MealPlan): List<Int> {
    val span = plan.start - plan.end
    val step = if (span > 150) 60 else if (span > 75) 30 else 15
    return (plan.end..plan.start).filter { (plan.serve - it).mod(step) == 0 }
}

@Composable
internal fun ChartRow(
    name: String,
    bars: List<PlanBar>,
    plan: MealPlan,
    now: Int?,
    selected: PlanBar?,
    numbers: List<ChartNumber> = emptyList(),
    onSelect: (PlanBar?) -> Unit,
) {
    val colours = LocalChartColors.current
    val beyondColour = LocalBeyondColour.current
    val look = LocalTimelineLook.current
    val grid = gridTimes(plan)
    val measurer = rememberTextMeasurer()
    val scheme = MaterialTheme.colorScheme
    val labelStyle = MaterialTheme.typography.labelSmall.copy(color = colours.onDeck)
    // Room above the bars for their names, which grows with the phone's text size
    val labelHeight = if (beyondColour) measurer.measure(BarKind.PREP.title, labelStyle).size.height else 0
    val rowHeight = if (beyondColour) with(LocalDensity.current) { labelHeight.toDp() } + BAR_HEIGHT + 10.dp else ROW_HEIGHT
    Row(
        // Read out as one line, since the sections themselves are only drawn
        Modifier.fillMaxWidth().clearAndSetSemantics { contentDescription = bars.joinToString(" ") { describe(it, plan) } },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(name, Modifier.width(LABEL_WIDTH).padding(end = 6.dp), style = MaterialTheme.typography.labelMedium)
        Canvas(
            Modifier.weight(1f).height(rowHeight).pointerInput(plan, selected) {
                detectTapGestures { tap ->
                    // Short jobs are only a few pixels wide, so take the nearest one within reach
                    val hit = bars.zip(spans(bars, plan, size.width.toFloat()))
                        .minByOrNull { (_, span) -> span.distance(tap.x) }
                        ?.takeIf { (_, span) -> span.distance(tap.x) < 24.dp.toPx() }?.first
                    onSelect(hit.takeIf { it != selected })
                }
            },
        ) {
            grid.forEach { t ->
                val x = plan.across(t) * size.width
                drawLine(colours.onDeck.copy(alpha = .15f), Offset(x, 0f), Offset(x, size.height), 1.dp.toPx())
            }
            val middle = if (beyondColour) size.height - 4.dp.toPx() - BAR_HEIGHT.toPx() / 2 else size.height / 2
            // Prep goes on top, in case there was no room to widen it without covering something
            bars.zip(spans(bars, plan, size.width)).sortedBy { (bar, _) -> bar.kind == BarKind.PREP }
                .forEach { (bar, span) -> drawBar(bar, span, plan, bar == selected, colours, look, middle, beyondColour) }
            if (now != null) {
                val x = plan.across(now) * size.width
                drawLine(colours.onDeck, Offset(x, 0f), Offset(x, size.height), 2.dp.toPx())
            }
            if (beyondColour) drawLabels(bars, plan, measurer, labelStyle, colours.panel, 4.dp.toPx())
            numbers.forEach { drawNumber(it, Offset(plan.across(it.before) * size.width + it.aside.toPx(), middle), measurer, scheme.primary, scheme.onPrimary) }
        }
    }
}

/** In a circle that stays the same size, so its number does too. */
private fun DrawScope.drawNumber(number: ChartNumber, centre: Offset, measurer: TextMeasurer, fill: Color, ink: Color) {
    drawCircle(ink, 12.dp.toPx(), centre)
    drawCircle(fill, 10.5.dp.toPx(), centre)
    val text = measurer.measure("${number.number}", TextStyle(ink, 13.dp.toSp(), FontWeight.Bold))
    drawText(text, topLeft = centre - Offset(text.size.width / 2f, text.size.height / 2f))
}

private fun Density.spans(bars: List<PlanBar>, plan: MealPlan, width: Float): List<BarSpan> =
    drawnSpans(bars, SHORTEST_PREP.toPx()) { BarSpan(plan.across(it.from) * width, plan.across(it.to) * width) }

private fun BarSpan.distance(x: Float): Float = max(0f, max(left - x, x - right))

/** Each section's name above it, shortened where the line has no room for the word. */
private fun DrawScope.drawLabels(bars: List<PlanBar>, plan: MealPlan, measurer: TextMeasurer, style: TextStyle, ground: Color, top: Float) {
    val sections = spans(bars, plan, size.width)
    val gap = 5.dp.toPx()
    val full = bars.map { measurer.measure(it.kind.title, style) }
    val short = bars.map { measurer.measure(it.kind.shortTitle, style) }
    fun List<TextLayoutResult>.widths() = map { it.size.width.toFloat() }
    val shorten = labelsToShorten(sections, full.widths(), short.widths(), size.width, gap)
    val words = bars.indices.map { if (it in shorten) short[it] else full[it] }
    words.zip(placeLabels(sections, words.widths(), size.width, gap).lefts).forEach { (word, left) ->
        // Clears the lines for the time, so they don't run through the letters
        drawRect(ground, Offset(left, top), Size(word.size.width.toFloat(), word.size.height.toFloat()))
        drawText(word, topLeft = Offset(left, top))
    }
}

private fun DrawScope.drawBar(
    bar: PlanBar,
    span: BarSpan,
    plan: MealPlan,
    selected: Boolean,
    colours: ChartColors,
    look: TimelineLook,
    middle: Float,
    beyondColour: Boolean,
) {
    val left = span.left
    val width = max(3.dp.toPx(), span.right - left)
    val height = BAR_HEIGHT.toPx()
    val origin = Offset(left, middle - height / 2)
    val corner = CornerRadius(6.dp.toPx())
    // With patterns it stops just short of the next one, so two that touch are seen as two
    val drawn = if (beyondColour || look.patterns.isNotEmpty()) max(3.dp.toPx(), width - 1.5.dp.toPx()) else width
    drawTimelineBar(bar.kind, bar.oven, colours, look, origin, Size(drawn, height), corner)
    if (selected) drawRoundRect(colours.onDeck, origin, Size(width, height), corner, Stroke(3.dp.toPx()))
    bar.marks.forEach { mark ->
        val centre = Offset(plan.across(mark.before) * size.width, middle)
        drawCircle(colours.deck, 6.dp.toPx(), centre)
        drawCircle(colours.onDeck, 6.dp.toPx(), centre, style = Stroke(1.5.dp.toPx()))
    }
}

@Composable
private fun TimeAxis(plan: MealPlan) {
    val colours = LocalChartColors.current
    val measurer = rememberTextMeasurer()
    val style = MaterialTheme.typography.labelMedium.copy(color = colours.onDeck)
    // Every time is spoken with its job, so the axis is only for looking at
    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp).clearAndSetSemantics { }) {
        Text("", Modifier.width(LABEL_WIDTH))
        Canvas(Modifier.weight(1f).height(18.dp)) {
            var clear = Float.NEGATIVE_INFINITY
            gridTimes(plan).reversed().forEach { t ->
                val text = measurer.measure(clockTime(plan.serve, t), style)
                val x = (plan.across(t) * size.width - text.size.width / 2f)
                    .coerceIn(0f, max(0f, size.width - text.size.width))
                if (x > clear) {
                    drawText(text, topLeft = Offset(x, 0f))
                    clear = x + text.size.width + 8.dp.toPx()
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ChartKey(plan: MealPlan) {
    val colours = LocalChartColors.current
    // With patterns the key needs bigger samples, and the ovens too
    val patterned = LocalBeyondColour.current || LocalTimelineLook.current.patterns.isNotEmpty()
    val bars = plan.bars.map { it.kind to it.oven.takeIf { _ -> it.kind == BarKind.OVEN } }.distinct()
        .filter { (kind, _) -> patterned || kind != BarKind.OVEN }
        .sortedBy { (kind, oven) -> TimelineSlot.of(kind, oven) }
    // On the same ground as the chart, so its patterns look the same here
    val ground = if (patterned) {
        Modifier.fillMaxWidth().background(colours.panel, RoundedCornerShape(14.dp)).padding(horizontal = 16.dp, vertical = 12.dp)
    } else {
        Modifier
    }
    FlowRow(ground, horizontalArrangement = Arrangement.spacedBy(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        bars.forEach { (kind, oven) ->
            val name = oven?.let { plan.ovens.getOrNull(it)?.name } ?: kind.title
            KeyItem(name) { BarSwatch(kind, oven, if (patterned) Modifier else Modifier.size(12.dp).clip(CircleShape)) }
        }
        if (plan.bars.any { it.marks.isNotEmpty() }) {
            KeyDot("Turn, stir or add") { drawCircle(colours.onDeck, size.minDimension / 2 - 1, style = Stroke(1.5.dp.toPx())) }
        }
    }
}

@Composable
private fun KeyDot(name: String, draw: DrawScope.() -> Unit) = KeyItem(name) { Canvas(Modifier.size(12.dp), draw) }

@Composable
private fun KeyItem(name: String, sample: @Composable () -> Unit) {
    Row(Modifier.heightIn(min = 20.dp), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) {
        sample()
        Text(name, style = MaterialTheme.typography.labelMedium)
    }
}
