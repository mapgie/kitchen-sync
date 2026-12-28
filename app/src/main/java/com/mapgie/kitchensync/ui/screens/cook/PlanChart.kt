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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.lerp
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
import androidx.compose.ui.unit.dp
import com.mapgie.kitchensync.engine.BarGroup
import com.mapgie.kitchensync.engine.BarKind
import com.mapgie.kitchensync.engine.BarSpan
import com.mapgie.kitchensync.engine.MealPlan
import com.mapgie.kitchensync.engine.PlanBar
import com.mapgie.kitchensync.engine.chartBoxes
import com.mapgie.kitchensync.engine.clockTime
import com.mapgie.kitchensync.engine.drawnSpans
import com.mapgie.kitchensync.ui.components.PatternSwatch
import com.mapgie.kitchensync.ui.components.drawPatterned
import com.mapgie.kitchensync.ui.components.pattern
import com.mapgie.kitchensync.ui.planner.numberText
import com.mapgie.kitchensync.ui.planner.plural
import com.mapgie.kitchensync.ui.theme.ChartColors
import com.mapgie.kitchensync.ui.theme.LocalBeyondColour
import com.mapgie.kitchensync.ui.theme.LocalChartColors
import kotlin.math.ceil
import kotlin.math.max

private val LABEL_WIDTH = 108.dp
private val ROW_HEIGHT = 40.dp
private val BAR_HEIGHT = 22.dp
private val SHORTEST_PREP = 14.dp

/**
 * What's in each oven and on the hob over time. Tapping a coloured section shows its times below.
 *
 * With "WCAG accessible colours" on, each kind of section has its own pattern and its name above it.
 *
 * @param now minutes before serving, for the line showing the time now, or null to leave it off.
 */
@Composable
fun PlanChart(plan: MealPlan, degrees: String, now: Int?, selected: PlanBar?, onSelect: (PlanBar?) -> Unit) {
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
                        ?.let { "${it.name}: ${numberText(it.temp)}$degrees" } ?: "Oven"
                }
                Text(title, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                rows.forEach { ChartRow(it.name, it.bars, plan, now, selected, onSelect) }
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
private fun ChartRow(
    name: String,
    bars: List<PlanBar>,
    plan: MealPlan,
    now: Int?,
    selected: PlanBar?,
    onSelect: (PlanBar?) -> Unit,
) {
    val colours = LocalChartColors.current
    val beyondColour = LocalBeyondColour.current
    val grid = gridTimes(plan)
    val measurer = rememberTextMeasurer()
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
                .forEach { (bar, span) -> drawBar(bar, span, plan, bar == selected, colours, middle, beyondColour) }
            if (now != null) {
                val x = plan.across(now) * size.width
                drawLine(colours.onDeck, Offset(x, 0f), Offset(x, size.height), 2.dp.toPx())
            }
            if (beyondColour) drawLabels(bars, plan, measurer, labelStyle, colours.panel, 4.dp.toPx())
        }
    }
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
    middle: Float,
    beyondColour: Boolean,
) {
    val left = span.left
    val width = max(3.dp.toPx(), span.right - left)
    val height = BAR_HEIGHT.toPx()
    val origin = Offset(left, middle - height / 2)
    val corner = CornerRadius(6.dp.toPx())
    val colour = colours.bar(bar.kind, bar.oven)

    if (beyondColour) {
        // Stops just short of the next one, so two that touch are seen as two
        val drawn = max(3.dp.toPx(), width - 1.5.dp.toPx())
        drawPatterned(bar.kind.pattern, colour, colours.panel, origin, Size(drawn, height), corner)
    } else if (bar.kind == BarKind.HEAT) {
        // Striped, so preheating isn't told apart from cooking by shade alone
        drawRoundRect(colour.copy(alpha = .35f), origin, Size(width, height), corner)
        clipRect(left, origin.y, left + width, origin.y + height) {
            var x = left - height
            while (x < left + width) {
                drawLine(colour, Offset(x, origin.y + height), Offset(x + height / 2, origin.y), 4.dp.toPx())
                x += 9.dp.toPx()
            }
        }
    } else if (bar.kind == BarKind.PREP) {
        // Checked, so prep isn't told apart from the cooking it leads into by colour alone
        val shape = Path().apply { addRoundRect(RoundRect(Rect(origin, Size(width, height)), corner)) }
        drawPath(shape, colour)
        clipPath(shape) { drawChecks(origin, Size(width, height), height / 4, lerp(colour, colours.panel, .3f)) }
    } else {
        drawRoundRect(colour, origin, Size(width, height), corner)
    }
    if (selected) drawRoundRect(colours.onDeck, origin, Size(width, height), corner, Stroke(3.dp.toPx()))
    bar.marks.forEach { mark ->
        val centre = Offset(plan.across(mark.before) * size.width, middle)
        drawCircle(colours.deck, 6.dp.toPx(), centre)
        drawCircle(colours.onDeck, 6.dp.toPx(), centre, style = Stroke(1.5.dp.toPx()))
    }
}

/** Every other square of a [side] sized grid, in [light]. */
private fun DrawScope.drawChecks(origin: Offset, area: Size, side: Float, light: Color) {
    for (row in 0 until ceil(area.height / side).toInt()) {
        for (column in 0 until ceil(area.width / side).toInt()) {
            if ((row + column) % 2 == 0) drawRect(light, origin + Offset(column * side, row * side), Size(side, side))
        }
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
    val beyondColour = LocalBeyondColour.current
    val kinds = listOf(
        BarKind.HEAT, BarKind.OVEN, BarKind.HOB, BarKind.GRILL, BarKind.MICROWAVE,
        BarKind.OTHER, BarKind.WAIT, BarKind.REST, BarKind.PREP,
    ).filter { kind -> plan.bars.any { it.kind == kind } && (beyondColour || kind != BarKind.OVEN) }
    // On the same ground as the chart, so its patterns look the same here
    val ground = if (beyondColour) {
        Modifier.fillMaxWidth().background(colours.panel, RoundedCornerShape(14.dp)).padding(horizontal = 16.dp, vertical = 12.dp)
    } else {
        Modifier
    }
    FlowRow(ground, horizontalArrangement = Arrangement.spacedBy(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        kinds.forEach { kind ->
            if (beyondColour) {
                KeyItem(kind.title) { PatternSwatch(kind) }
                return@forEach
            }
            KeyDot(kind.title) {
                val colour = colours.bar(kind, 0)
                drawCircle(if (kind == BarKind.HEAT) colour.copy(alpha = .35f) else colour)
                if (kind == BarKind.PREP) {
                    clipPath(Path().apply { addOval(Rect(Offset.Zero, size)) }) {
                        drawChecks(Offset.Zero, size, size.height / 3, lerp(colour, colours.panel, .3f))
                    }
                }
                if (kind == BarKind.HEAT) drawLine(colour, Offset(0f, size.height), Offset(size.width, 0f), 4.dp.toPx())
            }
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
