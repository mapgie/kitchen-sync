package com.mapgie.kitchensync.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.mapgie.kitchensync.ui.theme.Dimens
import com.mapgie.kitchensync.ui.theme.PillShape

/** Things that can each be on or off, side by side. The ones that are on are filled and ticked. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun <T> ToggleChips(options: List<Pair<T, String>>, on: Set<T>, onChange: (Set<T>) -> Unit, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    FlowRow(modifier, Arrangement.spacedBy(Dimens.related)) {
        options.forEach { (option, label) ->
            val isOn = option in on
            FilterChip(
                isOn, { onChange(if (isOn) on - option else on + option) }, { Text(label) },
                leadingIcon = if (isOn) ({ Icon(Icons.Default.Check, contentDescription = null, Modifier.size(18.dp)) }) else null,
                shape = PillShape,
                colors = FilterChipDefaults.filterChipColors(
                    labelColor = scheme.onSurface,
                    selectedContainerColor = scheme.primaryContainer,
                    selectedLabelColor = scheme.onPrimaryContainer,
                    selectedLeadingIconColor = scheme.onPrimaryContainer,
                ),
                border = BorderStroke(if (isOn) 1.5.dp else 1.dp, if (isOn) scheme.primary else scheme.outline),
            )
        }
    }
}

/** Two or three choices side by side in one pill. The chosen one is filled and ticked. */
@Composable
fun <T> Segmented(options: List<Pair<T, String>>, chosen: T, onChoose: (T) -> Unit, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    Row(
        modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min)
            .clip(PillShape)
            .border(1.dp, scheme.outline, PillShape)
            .selectableGroup(),
    ) {
        options.forEachIndexed { index, (option, label) ->
            val on = option == chosen
            if (index > 0) Box(Modifier.width(1.dp).fillMaxHeight().background(scheme.outline))
            Row(
                Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .heightIn(min = 48.dp)
                    .background(if (on) scheme.primaryContainer else Color.Transparent)
                    .selectable(on, role = Role.RadioButton) { onChoose(option) }
                    .padding(Dimens.related),
                Arrangement.spacedBy(Dimens.line, Alignment.CenterHorizontally),
                Alignment.CenterVertically,
            ) {
                val colour = if (on) scheme.onPrimaryContainer else scheme.onSurface
                if (on) Icon(Icons.Default.Check, contentDescription = null, Modifier.size(18.dp), tint = colour)
                Text(label, color = colour, style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}
