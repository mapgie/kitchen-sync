package com.mapgie.kitchensync.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.mapgie.kitchensync.ui.theme.Dimens
import com.mapgie.kitchensync.ui.theme.LocalChartColors
import com.mapgie.kitchensync.ui.theme.PillShape

/** The heart for [name], on the coloured band at the top of its own screen. Filled in when it's a favourite, so it doesn't rely on colour. */
@Composable
fun FavouriteButton(name: String, favourite: Boolean, onChange: (Boolean) -> Unit) {
    val colours = LocalChartColors.current
    IconToggleButton(
        favourite, onChange, Modifier.size(48.dp),
        colors = IconButtonDefaults.iconToggleButtonColors(contentColor = colours.onDeck, checkedContentColor = colours.accent),
    ) {
        Icon(if (favourite) Icons.Default.Favorite else Icons.Default.FavoriteBorder, contentDescription = "Favourite $name")
    }
}

/** A small heart on the card of a favourite, beside its name. Only a mark: it can't be tapped, and doesn't make the card any taller. */
@Composable
fun FavouriteMark(favourite: Boolean) {
    if (!favourite) return
    Icon(
        Icons.Default.Favorite, contentDescription = "Favourite",
        Modifier.padding(start = Dimens.related).offset(y = 2.dp).size(18.dp), tint = MaterialTheme.colorScheme.primary,
    )
}

/** Shows only the favourites in a list. */
@Composable
fun FavouritesChip(on: Boolean, onChange: (Boolean) -> Unit, modifier: Modifier = Modifier) =
    FilledFilterChip(on, "Favourites", { onChange(!on) }, modifier) {
        Icon(Icons.Default.FavoriteBorder, contentDescription = null, Modifier.size(18.dp))
    }

/** A chip with a fill of its own, for the main ways to narrow a list and for labels. [icon], if there is one, gives way to a tick when it's on, unless [keepIcon] has it stay beside the tick. On a card, where the fill hardly shows, it needs [outlined]. */
@Composable
fun FilledFilterChip(on: Boolean, label: String, onClick: () -> Unit, modifier: Modifier = Modifier, outlined: Boolean = false, keepIcon: Boolean = false, icon: (@Composable () -> Unit)? = null) {
    val scheme = MaterialTheme.colorScheme
    FilterChip(
        on, onClick, { Text(label) }, modifier,
        leadingIcon = if (!on) icon else ({
            Row(horizontalArrangement = Arrangement.spacedBy(Dimens.line), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Check, contentDescription = null, Modifier.size(18.dp))
                if (keepIcon) icon?.invoke()
            }
        }),
        shape = PillShape,
        colors = FilterChipDefaults.filterChipColors(
            containerColor = scheme.surfaceContainerHigh,
            labelColor = scheme.onSurface,
            iconColor = scheme.onSurface,
            selectedContainerColor = scheme.primaryContainer,
            selectedLabelColor = scheme.onPrimaryContainer,
            selectedLeadingIconColor = scheme.onPrimaryContainer,
        ),
        border = if (on) BorderStroke(1.5.dp, scheme.primary) else if (outlined) BorderStroke(1.dp, scheme.outline) else null,
    )
}
