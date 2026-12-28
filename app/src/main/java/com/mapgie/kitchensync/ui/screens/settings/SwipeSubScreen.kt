package com.mapgie.kitchensync.ui.screens.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import com.mapgie.kitchensync.data.model.SwipeAction
import com.mapgie.kitchensync.data.model.SwipeDirection
import com.mapgie.kitchensync.data.model.SwipeList
import com.mapgie.kitchensync.data.model.SwipePair
import com.mapgie.kitchensync.ui.components.FilledFilterChip
import com.mapgie.kitchensync.ui.components.SoftText
import com.mapgie.kitchensync.ui.theme.Dimens

/** What swiping a card does, for each list and direction. Laid out as in choreDash. */
@Composable
fun SwipeSubScreen(swipes: Map<SwipeList, SwipePair>, onChoose: (SwipeList, SwipeDirection, SwipeAction) -> Unit, onBack: () -> Unit) {
    SettingsSubScreenScaffold("Swipe actions", onBack) { padding ->
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(padding).padding(vertical = Dimens.page),
            Arrangement.spacedBy(Dimens.section),
        ) {
            SoftText(
                "Swipe a card sideways to act on it without opening it. Choose Nothing to turn that swipe off. This is for this phone only.",
                Modifier.padding(horizontal = Dimens.page),
            )
            SwipeList.entries.forEach { list ->
                val pair = swipes[list] ?: list.usual
                SettingsGroup(list.title) {
                    SwipeDirection.entries.forEachIndexed { i, direction ->
                        if (i > 0) HorizontalDivider()
                        Choices(list, direction, pair[direction]) { onChoose(list, direction, it) }
                    }
                }
            }
            SoftText("Tapping a card opens it, and everything here can be done from there too.", Modifier.padding(horizontal = Dimens.page))
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Choices(list: SwipeList, direction: SwipeDirection, chosen: SwipeAction, onChoose: (SwipeAction) -> Unit) {
    Column(Modifier.padding(horizontal = Dimens.card, vertical = Dimens.cardGap)) {
        Text(direction.title, style = MaterialTheme.typography.titleMedium)
        FlowRow(
            Modifier.selectableGroup().semantics { contentDescription = "${list.title}, ${direction.title}" },
            horizontalArrangement = Arrangement.spacedBy(Dimens.related),
        ) {
            list.choices.forEach { action ->
                FilledFilterChip(action == chosen, action.title, { onChoose(action) }, Modifier.semantics { role = Role.RadioButton }, outlined = true)
            }
        }
    }
}
