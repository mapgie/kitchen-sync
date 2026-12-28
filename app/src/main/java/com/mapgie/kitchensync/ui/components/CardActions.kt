package com.mapgie.kitchensync.ui.components

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp

private val TAP = 44.dp
private val ICON = 20.dp

/** How far an icon in a [TAP] area is moved so that the icon, not the area, meets the card's edge. */
val iconInset = (TAP - ICON) / 2

/**
 * The heart and pen in the top corner of a card about [name], in the same spot on every card. They sit level
 * with the first line of the name, which is in [nameStyle], and take up no more height than it does.
 */
@Composable
fun CardActions(name: String, favourite: Boolean, onFavourite: (Boolean) -> Unit, onEdit: () -> Unit, nameStyle: TextStyle) {
    val line = with(LocalDensity.current) { nameStyle.lineHeight.toDp() }
    Row(Modifier.offset(x = iconInset).height(line).wrapContentHeight(unbounded = true)) {
        FavouriteButton(name, favourite, onFavourite, Modifier.size(TAP))
        IconButton(onEdit, Modifier.size(TAP)) {
            Icon(Icons.Outlined.Edit, contentDescription = "Edit $name", Modifier.size(ICON), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
