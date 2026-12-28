package com.mapgie.kitchensync.ui.theme

import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.mapgie.kitchensync.data.db.entities.CustomColorTheme
import com.mapgie.kitchensync.ui.components.NameDialog

/**
 * The colour themes someone has saved. Tapping one uses it; the buttons rename, use and delete it.
 *
 * @param activeProfileId the theme in use, or -1 for none.
 */
@Composable
fun SavedThemesList(
    themes: List<CustomColorTheme>,
    activeProfileId: Long,
    onLoad: (CustomColorTheme) -> Unit,
    onDelete: (CustomColorTheme) -> Unit,
    onRename: (CustomColorTheme, String) -> Unit,
) {
    var renaming by remember { mutableStateOf<CustomColorTheme?>(null) }
    var deleting by remember { mutableStateOf<CustomColorTheme?>(null) }
    Column(verticalArrangement = Arrangement.spacedBy(Dimens.related)) {
        themes.forEach { theme ->
            SavedThemeRow(theme, theme.id == activeProfileId, { onLoad(theme) }, { renaming = theme }, { deleting = theme })
        }
    }
    renaming?.let { theme ->
        NameDialog("Rename theme", { onRename(theme, it); renaming = null }, { renaming = null }, theme.name, "Rename")
    }
    deleting?.let { theme ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text("Delete ${theme.name}?") },
            text = { Text("This can’t be undone.") },
            confirmButton = {
                TextButton(onClick = { deleting = null; onDelete(theme) }) { Text("Delete", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun SavedThemeRow(theme: CustomColorTheme, active: Boolean, onLoad: () -> Unit, onRename: () -> Unit, onDelete: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val dark = theme.mode == "DARK" || (theme.mode != "LIGHT" && isSystemInDarkTheme())
    Surface(
        Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = if (active) scheme.primaryContainer else scheme.surfaceContainer,
        contentColor = if (active) scheme.onPrimaryContainer else scheme.onSurface,
    ) {
        Row(
            Modifier
                .semantics { role = Role.Button }
                .clickable(onClickLabel = "use this theme", onClick = onLoad)
                .padding(start = Dimens.card, end = Dimens.line, top = Dimens.related, bottom = Dimens.related),
            Arrangement.spacedBy(Dimens.line),
            Alignment.CenterVertically,
        ) {
            Swatch(resolveCustomRoleColor(theme.primaryArgb, theme.primaryHue, isPrimary = true, isDark = dark), Dimens.icon)
            Swatch(resolveCustomRoleColor(theme.secondaryArgb, theme.secondaryHue, isPrimary = false, isDark = dark), Dimens.icon)
            Swatch(resolveCustomRoleColor(theme.tertiaryArgb, theme.tertiaryHue, isPrimary = false, isDark = dark), Dimens.icon)
            Column(Modifier.weight(1f).padding(start = Dimens.related)) {
                Text(theme.name, style = MaterialTheme.typography.titleMedium)
                if (active) Text("In use", style = MaterialTheme.typography.labelLarge)
            }
            IconButton(onClick = onRename) { Icon(Icons.Outlined.Edit, contentDescription = "Rename ${theme.name}") }
            if (active) {
                // Keeps the buttons in line with the rows around it
                Box(Modifier.size(48.dp), Alignment.Center) { Icon(Icons.Default.Check, contentDescription = null) }
            } else {
                IconButton(onClick = onLoad) { Icon(Icons.Outlined.PlayArrow, contentDescription = "Use ${theme.name}", tint = scheme.primary) }
            }
            IconButton(onClick = onDelete) { Icon(Icons.Outlined.Delete, contentDescription = "Delete ${theme.name}", tint = scheme.error) }
        }
    }
}
