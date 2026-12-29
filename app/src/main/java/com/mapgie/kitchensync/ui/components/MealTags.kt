package com.mapgie.kitchensync.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mapgie.kitchensync.ui.planner.CookingTime
import com.mapgie.kitchensync.ui.theme.LocalBeyondColour
import com.mapgie.kitchensync.ui.theme.PillShape
import com.mapgie.kitchensync.ui.theme.PlannerColors
import com.mapgie.kitchensync.ui.theme.TagPattern
import com.mapgie.kitchensync.ui.theme.TagStrip
import com.mapgie.kitchensync.ui.theme.dot
import com.mapgie.kitchensync.ui.theme.tagStrip

/** The clear space kept around words and dots on a pattern. */
private val CLEAR = 2.dp

/** Fills the first [width] of this with [strip], and its pattern if it has one. */
fun Modifier.tagStrip(strip: TagStrip, width: Dp = Dp.Infinity): Modifier = drawWithCache {
    val area = Size(minOf(width.toPx(), size.width), size.height)
    val lines = strip.pattern?.let { it.lines(area, this) }
    val style = if (strip.pattern == TagPattern.DOTS) Fill else Stroke(1.dp.toPx())
    onDrawBehind {
        drawRect(strip.fill, size = area)
        if (lines != null) clipRect(right = area.width) { drawPath(lines, strip.ink, style = style) }
    }
}

/** This pattern over the whole of [area], in one path so that it's cheap to draw. */
private fun TagPattern.lines(area: Size, density: Density): Path = with(density) {
    val path = Path()
    fun line(x1: Float, y1: Float, x2: Float, y2: Float) {
        path.moveTo(x1, y1)
        path.lineTo(x2, y2)
    }
    val (w, h) = area
    when (this@lines) {
        TagPattern.DIAGONAL -> steps(-h, w, 6.dp) { line(it, h, it + h, 0f) }
        TagPattern.DOTS -> steps(1.5.dp.toPx(), w, 5.dp) { x ->
            steps(1.5.dp.toPx(), h, 5.dp) { y -> path.addOval(Rect(Offset(x, y), .95.dp.toPx())) }
        }
        TagPattern.WAVES -> steps(3.dp.toPx(), h, 6.dp) { y ->
            path.moveTo(0f, y)
            steps(0f, w, 10.dp) { x ->
                path.quadraticTo(x + 2.5.dp.toPx(), y - 3.dp.toPx(), x + 5.dp.toPx(), y)
                path.quadraticTo(x + 7.5.dp.toPx(), y + 3.dp.toPx(), x + 10.dp.toPx(), y)
            }
        }
        TagPattern.UPRIGHT -> steps(2.dp.toPx(), w, 5.dp) { line(it, 0f, it, h) }
        TagPattern.ZIGZAG -> steps(5.dp.toPx(), h + 5.dp.toPx(), 6.dp) { y ->
            path.moveTo(0f, y)
            steps(0f, w, 8.dp) { x ->
                path.lineTo(x + 4.dp.toPx(), y - 4.dp.toPx())
                path.lineTo(x + 8.dp.toPx(), y)
            }
        }
        TagPattern.LEVEL -> steps(2.dp.toPx(), h, 5.dp) { line(0f, it, w, it) }
        TagPattern.PLUSES -> {
            val arm = 1.5.dp.toPx()
            listOf(2.dp.toPx(), 6.dp.toPx()).forEach { from ->
                steps(from, w, 8.dp) { x -> steps(from, h, 8.dp) { y -> line(x - arm, y, x + arm, y); line(x, y - arm, x, y + arm) } }
            }
        }
        TagPattern.SQUARES -> {
            steps(.5.dp.toPx(), w, 7.dp) { line(it, 0f, it, h) }
            steps(.5.dp.toPx(), h, 7.dp) { line(0f, it, w, it) }
        }
        TagPattern.BRICKS -> listOf(0.dp to 2.5.dp, 4.dp to 7.5.dp).forEach { (row, along) ->
            steps(row.toPx(), h, 8.dp) { y ->
                line(0f, y, w, y)
                steps(along.toPx(), w, 10.dp) { x -> line(x, y, x, y + 4.dp.toPx()) }
            }
        }
        TagPattern.DIAMONDS -> steps(-h, w, 8.dp) { line(it, h, it + h, 0f); line(it, 0f, it + h, h) }
    }
    path
}

private inline fun Density.steps(from: Float, to: Float, step: Dp, draw: (Float) -> Unit) {
    var at = from
    while (at < to) {
        draw(at)
        at += step.toPx()
    }
}

/** Text with a gap around each letter in the colour [clear], for on top of a pattern. Null for plain text. */
@Composable
fun ClearText(text: String, style: TextStyle, clear: Color?, modifier: Modifier = Modifier, colour: Color = LocalContentColor.current) {
    Box(modifier) {
        if (clear != null) {
            val width = with(LocalDensity.current) { (CLEAR * 2).toPx() }
            Text(text, color = clear, softWrap = false, style = style.copy(drawStyle = Stroke(width, join = StrokeJoin.Round)))
        }
        Text(text, color = colour, softWrap = false, style = style)
    }
}

/** A dot for how long a meal takes, which grows with the phone's text. The time is always written beside it, so it says nothing to a screen reader. */
@Composable
fun TimeDot(time: CookingTime, modifier: Modifier = Modifier, clear: Color? = null, outline: Color = LocalContentColor.current) {
    val size = with(LocalDensity.current) { 11.sp.toDp() }
    Box(
        (if (clear == null) modifier else modifier.background(clear, CircleShape).padding(CLEAR))
            .size(size).background(time.dot, CircleShape).border(1.25.dp, outline, CircleShape),
    )
}

/** A tag's name on its colour. */
@Composable
fun TagBadge(name: String, colour: String, modifier: Modifier = Modifier) {
    val strip = MaterialTheme.colorScheme.tagStrip(colour, LocalBeyondColour.current)
    Text(
        name,
        modifier.background(strip.fill, PillShape).border(1.dp, strip.ink, PillShape).padding(horizontal = 8.dp, vertical = 1.dp),
        color = strip.text, style = MaterialTheme.typography.labelMedium,
    )
}

/** A circle of a tag's colour, with its pattern when colour can't be relied on. Always beside a name. */
@Composable
fun TagSwatch(colour: String, size: Dp, modifier: Modifier = Modifier, ticked: Boolean = false) {
    val strip = MaterialTheme.colorScheme.tagStrip(colour, wcag = true).takeIf { LocalBeyondColour.current }
    val fill = strip?.let { Modifier.clip(CircleShape).tagStrip(it) } ?: Modifier.background(PlannerColors.categories.getValue(colour), CircleShape)
    Box(modifier.size(size).then(fill).border(1.dp, MaterialTheme.colorScheme.outline, CircleShape), Alignment.Center) {
        if (ticked) {
            Icon(
                Icons.Default.Check, contentDescription = null,
                if (strip == null) Modifier else Modifier.background(strip.fill, CircleShape),
                tint = strip?.text ?: PlannerColors.onColour,
            )
        }
    }
}

/** How big a [TagSwatch] in a key or on a chip has to be: bigger when it has a pattern to show. */
@Composable
fun keySwatch(): Dp = if (LocalBeyondColour.current) 24.dp else 16.dp
