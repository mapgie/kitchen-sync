package com.mapgie.kitchensync.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.mapgie.kitchensync.data.model.Category
import com.mapgie.kitchensync.data.model.Food
import com.mapgie.kitchensync.data.model.MethodKind
import com.mapgie.kitchensync.data.model.PlannerSettings
import com.mapgie.kitchensync.engine.BarKind
import com.mapgie.kitchensync.ui.planner.colourOf
import com.mapgie.kitchensync.ui.planner.iconOf
import com.mapgie.kitchensync.ui.planner.stageLines
import com.mapgie.kitchensync.ui.theme.CategoryIcons
import com.mapgie.kitchensync.ui.theme.Dimens
import com.mapgie.kitchensync.ui.theme.LocalBeyondColour
import com.mapgie.kitchensync.ui.theme.LocalChartColors
import com.mapgie.kitchensync.ui.theme.LocalTimelineLook
import com.mapgie.kitchensync.ui.theme.PillShape
import com.mapgie.kitchensync.ui.theme.PlannerColors

/** A small rounded label on one of the planner's colours. */
@Composable
fun ColourLabel(text: String, colour: Color, modifier: Modifier = Modifier, icon: ImageVector? = null) {
    // Outlined when colour can't be relied on, so it still looks like a label
    val outline = if (LocalBeyondColour.current) Modifier.border(1.dp, MaterialTheme.colorScheme.outline, PillShape) else Modifier
    Row(
        modifier.background(colour, PillShape).then(outline).padding(start = if (icon == null) 10.dp else 7.dp, end = 10.dp, top = 2.dp, bottom = 2.dp),
        Arrangement.spacedBy(4.dp),
        Alignment.CenterVertically,
    ) {
        icon?.let { Icon(it, contentDescription = null, Modifier.size(16.dp), tint = PlannerColors.on(colour)) }
        Text(text, style = MaterialTheme.typography.labelMedium, color = PlannerColors.on(colour))
    }
}

/** A category's icon on its colour. Always beside the category's name, so it says nothing to a screen reader. */
@Composable
fun CategoryBadge(category: Category, settings: PlannerSettings, size: Dp, modifier: Modifier = Modifier) {
    val colour = PlannerColors.categories.getValue(colourOf(category, settings))
    // Outlined, because several of these colours are too pale to see on a light background
    Box(modifier.size(size).background(colour, CircleShape).border(1.dp, MaterialTheme.colorScheme.onSurfaceVariant, CircleShape), Alignment.Center) {
        Icon(CategoryIcons[iconOf(category)], contentDescription = null, Modifier.size(size * .68f), tint = PlannerColors.on(colour))
    }
}

/** A food's name, category, cooking stages and tags. [markFavourite] is for lists without a [FavouriteButton]. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FoodSummary(food: Food, settings: PlannerSettings, modifier: Modifier = Modifier, markFavourite: Boolean = false) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(Dimens.line)) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), itemVerticalAlignment = Alignment.CenterVertically) {
            Text(food.name, style = MaterialTheme.typography.titleMedium)
            if (markFavourite && food.favourite) {
                Icon(Icons.Default.Favorite, contentDescription = "Favourite", Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            settings.categories.find { it.id == food.category }?.let {
                ColourLabel(it.name, PlannerColors.categories.getValue(colourOf(it, settings)), icon = CategoryIcons[iconOf(it)])
            }
        }
        stageLines(food, settings).forEach { stage ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                if (stage.kind != MethodKind.NONE) StageDot(stage.kind)
                Text(stage.text, style = MaterialTheme.typography.bodyMedium)
            }
        }
        if (food.tags.isNotEmpty()) {
            Text(
                food.tags.joinToString(", "),
                Modifier.padding(top = Dimens.line),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun StageDot(kind: MethodKind?) {
    if (LocalBeyondColour.current || LocalTimelineLook.current.patterns.isNotEmpty()) {
        BarSwatch(
            when (kind) {
                MethodKind.OVEN -> BarKind.OVEN
                MethodKind.HOB -> BarKind.HOB
                MethodKind.GRILL -> BarKind.GRILL
                MethodKind.MICROWAVE -> BarKind.MICROWAVE
                MethodKind.OTHER, MethodKind.NONE -> BarKind.OTHER
                null -> BarKind.REST
            },
        )
        return
    }
    val colours = LocalChartColors.current
    // Outlined, because several of these colours are too pale to see on a light background
    val colour = when (kind) {
        MethodKind.OVEN -> colours.oven(0)
        MethodKind.HOB -> colours.bar(BarKind.HOB, null)
        MethodKind.GRILL -> colours.bar(BarKind.GRILL, null)
        MethodKind.MICROWAVE -> colours.bar(BarKind.MICROWAVE, null)
        else -> Color.Transparent
    }
    Box(Modifier.size(8.dp).background(colour, CircleShape).border(1.dp, MaterialTheme.colorScheme.onSurfaceVariant, CircleShape))
}
