package com.mapgie.kitchensync.ui.components

import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.WbTwilight
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mapgie.kitchensync.data.model.MealLabel
import com.mapgie.kitchensync.ui.theme.mealtimeColour

/** True with "Show mealtime indicators" on. Otherwise a meal's label is kept, but shown and asked for nowhere. */
val LocalShowMealtimes = staticCompositionLocalOf { false }

/** The picture for [label], which grows with the phone's text. [says] is read out, or null where a word beside it already says it. */
@Composable
fun MealtimeIcon(label: MealLabel, says: String? = label.title, modifier: Modifier = Modifier) {
    val size = with(LocalDensity.current) { 18.sp.toDp() }
    Icon(iconOf(label), says, modifier.size(size), tint = MaterialTheme.colorScheme.mealtimeColour(label))
}

private fun iconOf(label: MealLabel): ImageVector = when (label) {
    MealLabel.BREAKFAST -> Icons.Default.WbTwilight
    MealLabel.LUNCH -> Icons.Default.LightMode
    MealLabel.DINNER -> Icons.Default.DarkMode
    MealLabel.SNACK -> APPLE
}

private const val APPLE_PATH = "M12 8 C10.5 7 9 6.6 7.6 7 C5 7.7 4 10.3 4.4 13.2 C4.9 17 7.2 21 9.6 21 C10.5 21 11.2 20.5 12 20.5 " +
    "C12.8 20.5 13.5 21 14.4 21 C16.8 21 19.1 17 19.6 13.2 C20 10.3 19 7.7 16.4 7 C15 6.6 13.5 7 12 8 Z " +
    "M12.2 6.3 C12 4 13.6 2.2 16 2 C16.2 4.4 14.6 6.2 12.2 6.3 Z"

/** Solid, to match the other three. */
private val APPLE: ImageVector by lazy {
    ImageVector.Builder("apple", 24.dp, 24.dp, 24f, 24f)
        .addPath(PathParser().parsePathString(APPLE_PATH).toNodes(), fill = SolidColor(Color.Black)).build()
}
