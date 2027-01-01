package com.mapgie.kitchensync.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.mapgie.kitchensync.engine.PlannedBowl
import com.mapgie.kitchensync.engine.contentsText
import com.mapgie.kitchensync.ui.theme.BrandFontFamily
import com.mapgie.kitchensync.ui.theme.Dimens
import com.mapgie.kitchensync.ui.theme.LocalBeyondColour
import com.mapgie.kitchensync.ui.theme.PlannerColors
import com.mapgie.kitchensync.ui.theme.bowl
import com.mapgie.kitchensync.ui.theme.bowlCard

private val WOOD = Color(0xFF9A6748)
private val FLOUR = Color(0xFFFFEDC9)
private val FLOUR_EDGE = Color(0xFFD9B27C)

/** One bowl from the app's icon, which is 42 wide. Its rim is 15 down, which leaves room for a spoon and what's in it. */
private const val BOWL = "M1.5,15H40.5a1.5,1.5 0 0 1 1.5,1.5C42,33.7 32.5,41 29,41H13C9.5,41 0,33.7 0,16.5a1.5,1.5 0 0 1 1.5,-1.5z"
private const val FOOT = "M12.5,38h17v4.1a2.4,2.4 0 0 1 -2.4,2.4h-12.2a2.4,2.4 0 0 1 -2.4,-2.4z"
private const val WIDE = 42f
private const val TALL = 45f
private const val RIM = 15f

/**
 * A bowl like the ones in the app's icon, with its number on. [full], from 0 to 1, is how much has gone in.
 * Always beside its name, so it says nothing to a screen reader.
 */
@Composable
fun BowlPicture(number: Int, width: Dp, modifier: Modifier = Modifier, full: Float = 1f) {
    val colour = MaterialTheme.colorScheme.bowl(number)
    val outline = if (LocalBeyondColour.current) MaterialTheme.colorScheme.outline else null
    val filled by animateFloatAsState(full, label = "filling the bowl")
    Box(modifier.size(width, width * (TALL / WIDE)).clearAndSetSemantics {}, Alignment.Center) {
        Canvas(Modifier.matchParentSize()) {
            scale(size.width / WIDE, size.width / WIDE, Offset.Zero) {
                drawLine(WOOD, Offset(29f, 20f), Offset(35.5f, 2.5f), 3.6f, StrokeCap.Round)
                contents(filled)
                val body = PathParser().parsePathString(BOWL).toPath()
                val foot = PathParser().parsePathString(FOOT).toPath()
                drawPath(foot, lerp(colour, Color.Black, .12f))
                outline?.let { drawPath(foot, it, style = Stroke(1.4f)) }
                drawPath(body, colour)
                clipPath(body) { glaze(number, lerp(colour, Color.White, .6f)) }
                outline?.let { drawPath(body, it, style = Stroke(1.4f)) }
            }
        }
        // Sized to the bowl, not to the phone's text size, or it wouldn't fit
        val size = with(LocalDensity.current) { (width * .32f).toSp() }
        Text(
            "$number", Modifier.offset(y = width * .19f), color = PlannerColors.on(colour),
            style = TextStyle(fontWeight = FontWeight.Bold, fontSize = size, lineHeight = size, fontFamily = BrandFontFamily),
        )
    }
}

/** A heap that rises over the rim as things go in. */
private fun DrawScope.contents(full: Float) {
    if (full <= 0f) return
    val height = 2.5f + 7.5f * full
    val heap = Rect(6f, RIM - height, 31f, RIM + height)
    clipRect(0f, 0f, WIDE, RIM + 1) {
        drawOval(FLOUR, heap.topLeft, heap.size)
        drawOval(FLOUR_EDGE, heap.topLeft, heap.size, style = Stroke(1f))
    }
}

/** The pattern under the rim: dots, a band, or waves. */
private fun DrawScope.glaze(number: Int, colour: Color) {
    when ((number - 1) % 3) {
        0 -> (0..7).forEach { drawCircle(colour, 1.3f, Offset(3f + it * 5.15f, 20f)) }
        1 -> listOf(18.3f, 21.3f).forEach { drawRect(colour, Offset(0f, it), Size(WIDE, 1.5f)) }
        else -> (0..6).forEach { drawArc(colour, 0f, 180f, useCenter = true, Offset(it * 6f, 14.5f), Size(6f, 7.5f)) }
    }
}

/** The colour behind a bowl and its words. Plain when nothing may rely on colour, so that the words have the most contrast. */
@Composable
fun bowlCardColour(number: Int): Color =
    if (LocalBeyondColour.current) MaterialTheme.colorScheme.surfaceContainer else MaterialTheme.colorScheme.bowlCard(number)

/** A bowl and what's in it, at the step that uses it. */
@Composable
fun BowlToUse(bowl: PlannedBowl, modifier: Modifier = Modifier) {
    Surface(modifier.fillMaxWidth(), MaterialTheme.shapes.medium, bowlCardColour(bowl.number), MaterialTheme.colorScheme.onSurface) {
        Row(Modifier.padding(horizontal = Dimens.cardGap, vertical = Dimens.related), Arrangement.spacedBy(Dimens.cardGap), Alignment.CenterVertically) {
            BowlPicture(bowl.number, 44.dp)
            Column {
                Text("Bowl ${bowl.number}", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                Text(bowl.contentsText, style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}
