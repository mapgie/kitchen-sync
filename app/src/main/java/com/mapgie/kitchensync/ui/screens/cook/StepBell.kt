package com.mapgie.kitchensync.ui.screens.cook

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.outlined.NotificationsNone
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import com.mapgie.kitchensync.alarm.StepDing
import com.mapgie.kitchensync.data.model.Meal
import java.time.LocalDate

/** The bells on this phone. [change] is given the steps one bell is for. */
class StepBells(
    val on: Set<StepDing>,
    /** How long before a step it dings, such as "5 seconds". */
    val before: String,
    val change: (Meal, Set<String>, LocalDate, Boolean) -> Unit,
)

/** Turns the ding before a step on or off. The step also says so in words when it's on. */
@Composable
internal fun StepBell(title: String, on: Boolean, onChange: (Boolean) -> Unit) {
    IconToggleButton(
        on, onChange,
        Modifier.semantics {
            role = Role.Switch
            contentDescription = "Ding before $title"
            stateDescription = if (on) "On" else "Off"
        },
        colors = IconButtonDefaults.iconToggleButtonColors(
            contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
            checkedContainerColor = MaterialTheme.colorScheme.primaryContainer,
            checkedContentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        ),
    ) {
        Icon(if (on) Icons.Filled.NotificationsActive else Icons.Outlined.NotificationsNone, contentDescription = null)
    }
}
