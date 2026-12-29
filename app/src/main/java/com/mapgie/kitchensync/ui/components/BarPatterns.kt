package com.mapgie.kitchensync.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.unit.dp
import com.mapgie.kitchensync.engine.BarKind
import com.mapgie.kitchensync.ui.theme.BarPattern
import com.mapgie.kitchensync.ui.theme.ChartColors
import com.mapgie.kitchensync.ui.theme.LocalChartColors
import com.mapgie.kitchensync.ui.theme.LocalTimelineLook
import com.mapgie.kitchensync.ui.theme.TimelineLook
import com.mapgie.kitchensync.ui.theme.TimelineSlot

/** A bar filled with [colour], and with [pattern] in [ink] if it has one. See [ChartColors.fill] and [ChartColors.ink]. */
private fun DrawScope.drawPatterned(pattern: BarPattern?, colour: Color, ink: Color, origin: Offset, size: Size, corner: CornerRadius) {
    drawRoundRect(colour, origin, size, corner)
    if (pattern == null) return
    val area = Rect(origin, size)
    val line = 2.dp.toPx()
    val step = 7.dp.toPx()
    clipPath(Path().apply { addRoundRect(RoundRect(area, corner)) }) {
        when (pattern) {
            BarPattern.DASHES -> dashes(area, ink, line, rows = 1)
            BarPattern.DOUBLE_DASHES -> dashes(area, ink, line, rows = 2)
            BarPattern.TRIPLE_DASHES -> dashes(area, ink, line, rows = 3)
            BarPattern.DIAGONAL -> along(area.left - area.height, area.right, 9.dp.toPx()) { x ->
                // Broad, so that preheating is nearly as much stripe as tint, and reads as a lighter kind of oven bar
                drawLine(ink, Offset(x, area.bottom), Offset(x + area.height / 2, area.top), 4.dp.toPx(), StrokeCap.Square)
            }
            BarPattern.CROSSED -> along(area.left - area.height, area.right, step * 1.4f) { x ->
                drawLine(ink, Offset(x, area.bottom), Offset(x + area.height, area.top), line * .8f)
                drawLine(ink, Offset(x, area.top), Offset(x + area.height, area.bottom), line * .8f)
            }
            BarPattern.RINGS -> along(area.left + area.height / 2, area.right, area.height * .8f) { x ->
                drawCircle(ink, area.height * .27f, Offset(x, area.center.y), style = Stroke(line))
            }
            BarPattern.PLUSES -> along(area.left + step * .7f, area.right, step * 1.3f) { x ->
                along(area.top + area.height / 4, area.bottom, area.height / 2) { y ->
                    val arm = step * .4f
                    drawLine(ink, Offset(x - arm, y), Offset(x + arm, y), line * .8f)
                    drawLine(ink, Offset(x, y - arm), Offset(x, y + arm), line * .8f)
                }
            }
            // Pointing onwards, since the food is only waiting for what comes next
            BarPattern.ARROWS -> along(area.left - step * .4f, area.right, step * 1.3f) { x ->
                val arrow = Path().apply {
                    moveTo(x, area.top)
                    lineTo(x + area.height / 3, area.center.y)
                    lineTo(x, area.bottom)
                }
                drawPath(arrow, ink, style = Stroke(line))
            }
            BarPattern.CHECKED -> {
                val side = area.height / 4
                for (row in 0 until 4) {
                    along(area.left + if (row % 2 == 0) 0f else side, area.right, side * 2) { x ->
                        drawRect(ink, Offset(x, area.top + row * side), Size(side, side))
                    }
                }
            }
            BarPattern.UPRIGHT -> along(area.left + step / 2, area.right, step) { x ->
                drawLine(ink, Offset(x, area.top), Offset(x, area.bottom), line)
            }
            BarPattern.LEVEL -> along(area.top + step * .7f, area.bottom, step) { y ->
                drawLine(ink, Offset(area.left, y), Offset(area.right, y), line)
            }
            BarPattern.DOTS -> along(area.left + step / 2, area.right, step) { x ->
                along(area.top + step * .6f, area.bottom, step) { y -> drawCircle(ink, line * .8f, Offset(x, y)) }
            }
            BarPattern.ZIGZAG -> along(area.top + step * .3f, area.bottom, step) { y ->
                val zigzag = Path().apply {
                    moveTo(area.left, y)
                    var x = area.left
                    var down = true
                    while (x < area.right) {
                        x += step * .6f
                        lineTo(x, if (down) y + step * .6f else y)
                        down = !down
                    }
                }
                drawPath(zigzag, ink, style = Stroke(line * .75f))
            }
        }
    }
}

private inline fun along(from: Float, to: Float, step: Float, draw: (Float) -> Unit) {
    var at = from
    while (at < to) {
        draw(at)
        at += step
    }
}

/** Every other row starts half a dash along, like bricks. */
private fun DrawScope.dashes(area: Rect, ink: Color, line: Float, rows: Int) {
    val dash = 8.dp.toPx()
    for (row in 1..rows) {
        val y = area.top + area.height * row / (rows + 1)
        along(area.left + if (row % 2 == 1) dash / 4 else -dash / 2, area.right, dash * 1.5f) { x ->
            drawLine(ink, Offset(x, y), Offset(x + dash, y), line)
        }
    }
}

/** One bar of the timeline, in the colour and pattern it has on this phone. */
fun DrawScope.drawTimelineBar(
    kind: BarKind,
    oven: Int?,
    colours: ChartColors,
    look: TimelineLook,
    origin: Offset,
    size: Size,
    corner: CornerRadius,
) {
    drawPatterned(look.pattern(kind, oven), colours.fill(kind, oven, look), colours.ink(kind, oven, look), origin, size, corner)
}

/** A small sample of a bar, to go beside its name. [pattern] shows how it would look with that one. */
@Composable
fun BarSwatch(kind: BarKind, oven: Int? = null, modifier: Modifier = Modifier, pattern: BarPattern? = null) {
    val colours = LocalChartColors.current
    val saved = LocalTimelineLook.current
    val slot = TimelineSlot.of(kind, oven)
    val look = if (pattern == null) saved else saved.copy(patterns = saved.patterns + slot, chosenPatterns = saved.chosenPatterns + (slot to pattern))
    Canvas(modifier.size(28.dp, 16.dp)) {
        drawTimelineBar(kind, oven, colours, look, Offset.Zero, size, CornerRadius(4.dp.toPx()))
    }
}
