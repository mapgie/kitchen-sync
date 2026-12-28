package com.mapgie.kitchensync.ui.components

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.mapgie.kitchensync.ui.theme.PillShape

/** A heart, filled in when [name] is a favourite, so it doesn't rely on colour. */
@Composable
fun FavouriteButton(name: String, favourite: Boolean, onChange: (Boolean) -> Unit, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    IconToggleButton(
        favourite, onChange, modifier.size(48.dp),
        colors = IconButtonDefaults.iconToggleButtonColors(
            contentColor = scheme.onSurfaceVariant,
            checkedContainerColor = scheme.primaryContainer,
            checkedContentColor = scheme.onPrimaryContainer,
        ),
    ) {
        Icon(if (favourite) Icons.Default.Favorite else Icons.Default.FavoriteBorder, contentDescription = "Favourite $name")
    }
}

/** Shows only the favourites in a list. */
@Composable
fun FavouritesChip(on: Boolean, onChange: (Boolean) -> Unit, modifier: Modifier = Modifier) =
    FilledFilterChip(on, "Favourites", { onChange(!on) }, modifier) {
        Icon(Icons.Default.FavoriteBorder, contentDescription = null, Modifier.size(18.dp))
    }

/** A filter with a fill of its own, for the main ways to narrow a list. [icon] gives way to a tick when it's on. */
@Composable
fun FilledFilterChip(on: Boolean, label: String, onClick: () -> Unit, modifier: Modifier = Modifier, icon: @Composable () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    FilterChip(
        on, onClick, { Text(label) }, modifier,
        leadingIcon = { if (on) Icon(Icons.Default.Check, contentDescription = null, Modifier.size(18.dp)) else icon() },
        shape = PillShape,
        colors = FilterChipDefaults.filterChipColors(
            containerColor = scheme.surfaceContainerHigh,
            labelColor = scheme.onSurface,
            iconColor = scheme.onSurface,
            selectedContainerColor = scheme.primaryContainer,
            selectedLabelColor = scheme.onPrimaryContainer,
            selectedLeadingIconColor = scheme.onPrimaryContainer,
        ),
        border = if (on) BorderStroke(1.5.dp, scheme.primary) else null,
    )
}
