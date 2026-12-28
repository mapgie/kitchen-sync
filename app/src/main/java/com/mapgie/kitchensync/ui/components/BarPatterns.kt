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
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.unit.dp
import com.mapgie.kitchensync.engine.BarKind
import com.mapgie.kitchensync.ui.theme.LocalChartColors

/**
 * What a section of the cooking chart is filled with when "WCAG accessible colours" is on.
 * None is an outline, because that means the section is selected.
 */
enum class BarPattern { SOLID, DIAGONAL, DOTS, UPRIGHT, ZIGZAG, PLUSES, ARROWS, LEVEL, CHECKED }

/** Every kind has a pattern of its own, so none needs its colour to be recognised. */
val BarKind.pattern: BarPattern
    get() = when (this) {
        BarKind.OVEN -> BarPattern.SOLID
        BarKind.HEAT -> BarPattern.DIAGONAL
        BarKind.HOB -> BarPattern.DOTS
        BarKind.GRILL -> BarPattern.UPRIGHT
        BarKind.MICROWAVE -> BarPattern.ZIGZAG
        BarKind.OTHER -> BarPattern.PLUSES
        BarKind.WAIT -> BarPattern.ARROWS
        BarKind.REST -> BarPattern.LEVEL
        BarKind.PREP -> BarPattern.CHECKED
    }

/**
 * A section filled with [colour] and its kind's pattern in [ink], the colour behind it.
 * Every bar colour has at least 3:1 contrast with the chart's panel, so the pattern has too.
 */
fun DrawScope.drawPatterned(pattern: BarPattern, colour: Color, ink: Color, origin: Offset, size: Size, corner: CornerRadius) {
    drawRoundRect(colour, origin, size, corner)
    val area = Rect(origin, size)
    val line = 2.dp.toPx()
    val step = 7.dp.toPx()
    clipPath(Path().apply { addRoundRect(RoundRect(area, corner)) }) {
        when (pattern) {
            BarPattern.SOLID -> Unit
            BarPattern.DIAGONAL -> along(area.left - area.height / 2, area.right, step) { x ->
                drawLine(ink, Offset(x, area.bottom), Offset(x + area.height / 2, area.top), line)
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

/** A small sample of how a kind looks on the chart, to go beside its name. */
@Composable
fun PatternSwatch(kind: BarKind, modifier: Modifier = Modifier) {
    val colours = LocalChartColors.current
    Canvas(modifier.size(28.dp, 16.dp)) {
        drawPatterned(kind.pattern, colours.bar(kind, 0), colours.panel, Offset.Zero, size, CornerRadius(4.dp.toPx()))
    }
}
