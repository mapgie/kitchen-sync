package com.mapgie.kitchensync.ui.screens.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.mapgie.kitchensync.data.model.MealLook
import com.mapgie.kitchensync.data.model.PlannerSettings
import com.mapgie.kitchensync.ui.components.Picker
import com.mapgie.kitchensync.ui.components.SoftText
import com.mapgie.kitchensync.ui.components.TagSwatch
import com.mapgie.kitchensync.ui.components.TimeDot
import com.mapgie.kitchensync.ui.components.keySwatch
import com.mapgie.kitchensync.ui.planner.CookingTime
import com.mapgie.kitchensync.ui.planner.chosenGroup
import com.mapgie.kitchensync.ui.planner.colourOf
import com.mapgie.kitchensync.ui.theme.Dimens

/** What the meal cards show with colour, each with a key to what the colours mean. */
@Composable
fun MealLookSettings(look: MealLook, settings: PlannerSettings, onChange: (MealLook) -> Unit, onTags: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(Dimens.cardGap)) {
        SwitchRow("Show cooking time dots", "A dot by each meal’s length, from green for quick to red for long", look.timeDots) { onChange(look.copy(timeDots = it)) }
        if (look.timeDots) Key(CookingTime.entries, { it.title }) { TimeDot(it) }

        SwitchRow("Colour meals by tag", "The date on each meal takes the colour of its tag", look.colourByTag) { onChange(look.copy(colourByTag = it)) }
        if (look.colourByTag) {
            val group = look.chosenGroup(settings)
            if (group == null) {
                SoftText("You don’t have any meal tags yet.")
                TextButton(onTags) { Text("Add meal tags") }
            } else {
                Picker("Tag category", group.id, settings.mealTags.map { it.id to it.name }, { onChange(look.copy(group = it)) }, Modifier.fillMaxWidth())
                if (group.tags.isEmpty()) SoftText("${group.name} has no tags yet.") else Key(group.tags, { it.name }) { TagSwatch(group.colourOf(it), keySwatch()) }
                TextButton(onTags) { Text("Change tags and colours") }
                SwitchRow("Show the tag on each meal", "A small badge beside the time", look.badges) { onChange(look.copy(badges = it)) }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun <T> Key(items: List<T>, name: (T) -> String, mark: @Composable (T) -> Unit) {
    FlowRow(Modifier.padding(bottom = Dimens.line), Arrangement.spacedBy(Dimens.card), Arrangement.spacedBy(Dimens.related)) {
        items.forEach { item ->
            Row(horizontalArrangement = Arrangement.spacedBy(Dimens.related), verticalAlignment = Alignment.CenterVertically) {
                mark(item)
                Text(name(item), style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}
