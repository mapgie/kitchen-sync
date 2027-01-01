package com.mapgie.kitchensync.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.mapgie.kitchensync.engine.PlannedBowl
import com.mapgie.kitchensync.engine.contentsText
import com.mapgie.kitchensync.ui.theme.Dimens
import com.mapgie.kitchensync.ui.theme.PlannerColors

/** A bowl with its number on. Always beside its name, so it says nothing to a screen reader. */
@Composable
fun BowlPicture(number: Int, width: Dp, modifier: Modifier = Modifier) {
    val colour = PlannerColors.bowl(number)
    val outline = MaterialTheme.colorScheme.onSurfaceVariant
    Box(modifier.size(width, width * .75f).clearAndSetSemantics {}, Alignment.Center) {
        Canvas(Modifier.matchParentSize()) {
            fun x(n: Float) = n / 40 * size.width
            fun y(n: Float) = n / 30 * size.height
            val path = Path().apply {
                moveTo(x(1.5f), y(3f))
                lineTo(x(38.5f), y(3f))
                cubicTo(x(38.5f), y(15f), x(32f), y(25f), x(26f), y(27.5f))
                lineTo(x(14f), y(27.5f))
                cubicTo(x(8f), y(25f), x(1.5f), y(15f), x(1.5f), y(3f))
                close()
            }
            drawPath(path, colour)
            // Outlined, because several of these colours are too pale to see on a light background
            drawPath(path, outline, style = Stroke(1.dp.toPx(), join = StrokeJoin.Round))
        }
        // Sized to the bowl, not to the phone's text size, or it wouldn't fit
        val size = with(LocalDensity.current) { (width * .4f).toSp() }
        Text("$number", color = PlannerColors.on(colour), style = TextStyle(fontWeight = FontWeight.Bold, fontSize = size, lineHeight = size))
    }
}

/** A bowl and what's in it, at the step that uses it. */
@Composable
fun BowlToUse(bowl: PlannedBowl, modifier: Modifier = Modifier) {
    Surface(modifier.fillMaxWidth(), MaterialTheme.shapes.small, MaterialTheme.colorScheme.surfaceContainer, MaterialTheme.colorScheme.onSurface) {
        Row(Modifier.padding(horizontal = Dimens.cardGap, vertical = Dimens.related), Arrangement.spacedBy(Dimens.cardGap), Alignment.CenterVertically) {
            BowlPicture(bowl.number, 32.dp)
            Column {
                Text("Bowl ${bowl.number}", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                Text(bowl.contentsText, style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}
