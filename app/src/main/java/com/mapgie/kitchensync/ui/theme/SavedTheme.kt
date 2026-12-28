package com.mapgie.kitchensync.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import com.mapgie.kitchensync.data.preferences.AppPreferences
import com.mapgie.kitchensync.data.preferences.AppPreferencesStore

/** The theme chosen in Settings, for every screen the app opens. */
@Composable
fun SavedTheme(store: AppPreferencesStore, initial: AppPreferences, content: @Composable () -> Unit) {
    val prefs by store.preferences.collectAsState(initial)
    KitchenSyncTheme(
        appTheme   = runCatching { AppTheme.valueOf(prefs.theme) }.getOrDefault(AppTheme.PEACH_LILAC),
        wcag       = prefs.wcagMode,
        timeline   = prefs.timelineLook(),
        customHues = Triple(prefs.customPrimaryHue, prefs.customSecondaryHue, prefs.customTertiaryHue),
        customArgbs = Triple(prefs.customPrimaryArgb, prefs.customSecondaryArgb, prefs.customTertiaryArgb),
        customThemeMode           = prefs.customThemeMode,
        customLightBackgroundArgb = prefs.customLightBackgroundArgb,
        customDarkBackgroundArgb  = prefs.customDarkBackgroundArgb,
        content = content,
    )
}
