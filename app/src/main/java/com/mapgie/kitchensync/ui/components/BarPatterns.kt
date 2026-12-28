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
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.unit.dp
import com.mapgie.kitchensync.engine.BarKind
import com.mapgie.kitchensync.ui.theme.LocalChartColors

/** What a section of the cooking chart is filled with when "WCAG accessible colours" is on. */
enum class BarPattern { SOLID, DIAGONAL, DOTS, UPRIGHT, ZIGZAG, CROSSED, DASHED, LEVEL, OUTLINED }

/** Every kind has a pattern of its own, so none needs its colour to be recognised. */
val BarKind.pattern: BarPattern
    get() = when (this) {
        BarKind.OVEN -> BarPattern.SOLID
        BarKind.HEAT -> BarPattern.DIAGONAL
        BarKind.HOB -> BarPattern.DOTS
        BarKind.GRILL -> BarPattern.UPRIGHT
        BarKind.MICROWAVE -> BarPattern.ZIGZAG
        BarKind.OTHER -> BarPattern.CROSSED
        BarKind.WAIT -> BarPattern.DASHED
        BarKind.REST -> BarPattern.LEVEL
        BarKind.PREP -> BarPattern.OUTLINED
    }

/**
 * A section filled with [colour] and its kind's pattern in [ink], the colour behind it.
 * Every bar colour has at least 3:1 contrast with the chart's panel, so the pattern has too.
 */
fun DrawScope.drawPatterned(pattern: BarPattern, colour: Color, ink: Color, origin: Offset, size: Size, corner: CornerRadius) {
    if (pattern == BarPattern.DASHED || pattern == BarPattern.OUTLINED) {
        val line = minOf(2.5.dp.toPx(), size.width / 2)
        val dashes = if (pattern == BarPattern.DASHED) PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 3.dp.toPx())) else null
        // Covers the lines for the time, as the filled patterns do
        drawRoundRect(ink, origin, size, corner)
        if (pattern == BarPattern.OUTLINED) drawRoundRect(colour.copy(alpha = .35f), origin, size, corner)
        drawRoundRect(
            colour, origin + Offset(line / 2, line / 2), Size(size.width - line, size.height - line),
            CornerRadius(maxOf(0f, corner.x - line / 2)), Stroke(line, pathEffect = dashes),
        )
        return
    }
    drawRoundRect(colour, origin, size, corner)
    val area = Rect(origin, size)
    val line = 2.dp.toPx()
    val step = 7.dp.toPx()
    clipPath(Path().apply { addRoundRect(RoundRect(area, corner)) }) {
        when (pattern) {
            BarPattern.SOLID, BarPattern.DASHED, BarPattern.OUTLINED -> Unit
            BarPattern.DIAGONAL -> slanted(area, ink, line, step, up = true)
            BarPattern.CROSSED -> {
                slanted(area, ink, line * .75f, step, up = true)
                slanted(area, ink, line * .75f, step, up = false)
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

private fun DrawScope.slanted(area: Rect, ink: Color, line: Float, step: Float, up: Boolean) {
    val lean = area.height / 2
    along(area.left - lean, area.right + lean, step) { x ->
        drawLine(ink, Offset(if (up) x else x + lean, area.bottom), Offset(if (up) x + lean else x, area.top), line)
    }
}

/** A small sample of how a kind looks on the chart, to go beside its name. */
@Composable
fun PatternSwatch(kind: BarKind, modifier: Modifier = Modifier) {
    val colours = LocalChartColors.current
    Canvas(modifier.size(28.dp, 16.dp)) {
        drawPatterned(kind.pattern, colours.bar(kind, 0), colours.panel, Offset.Zero, size, CornerRadius(4.dp.toPx()))
    }
}
