package com.mapgie.kitchensync.ui.screens.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.mapgie.kitchensync.ui.components.SoftText
import com.mapgie.kitchensync.ui.theme.Dimens

/** What foods and meals say about themselves. How they're coloured is in Appearance. */
@Composable
fun CardsSubScreen(mealtimes: Boolean, lastCooked: Boolean, onMealtimes: (Boolean) -> Unit, onLastCooked: (Boolean) -> Unit, onBack: () -> Unit) {
    SettingsSubScreenScaffold("Foods and meals", onBack) { padding ->
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(padding).padding(Dimens.page),
            Arrangement.spacedBy(Dimens.cardGap),
        ) {
            SwitchRow("Show mealtime indicators", "Label a meal breakfast, lunch, dinner or snack, and see its icon in Meals", mealtimes, onMealtimes)
            SwitchRow("Show last cooked on cards", "On foods and meals. It’s always in their details.", lastCooked, onLastCooked)
            SoftText("These are for this phone only.")
        }
    }
}
