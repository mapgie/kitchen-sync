package com.mapgie.kitchensync.ui.screens.settings

import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.ImportExport
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Kitchen
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.ViewTimeline
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.mapgie.kitchensync.BuildConfig
import com.mapgie.kitchensync.KitchenSyncApplication
import com.mapgie.kitchensync.R
import com.mapgie.kitchensync.data.model.PlannerData
import com.mapgie.kitchensync.data.sharing.KitchenSharing
import com.mapgie.kitchensync.ui.components.AppNameBar
import com.mapgie.kitchensync.ui.components.ScreenTitle
import com.mapgie.kitchensync.ui.components.SoftText
import com.mapgie.kitchensync.ui.planner.PlannerViewModel
import com.mapgie.kitchensync.ui.theme.AppTheme
import com.mapgie.kitchensync.ui.theme.CompactThemePicker
import com.mapgie.kitchensync.ui.theme.Dimens
import com.mapgie.kitchensync.ui.theme.SavedThemesList
import com.mapgie.kitchensync.ui.theme.timelineLook

private enum class SettingsSubScreen { SHARING, KITCHEN, LISTS, DATA, APPEARANCE, TIMELINE, ABOUT }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    data: PlannerData,
    planner: PlannerViewModel,
    sharing: KitchenSharing,
    onNavigateToLicenses: () -> Unit,
    app: KitchenSyncApplication = LocalContext.current.applicationContext as KitchenSyncApplication,
    viewModel: SettingsViewModel = viewModel(
        factory = SettingsViewModel.Factory(app.preferencesStore, app.customColorThemeDao)
    ),
) {
    var subScreen by rememberSaveable { mutableStateOf<SettingsSubScreen?>(null) }

    BackHandler(enabled = subScreen != null) {
        subScreen = null
    }

    when (subScreen) {
        null -> SettingsMainList(onNavigate = { subScreen = it })
        SettingsSubScreen.SHARING -> SharingSubScreen(sharing, onBack = { subScreen = null })
        SettingsSubScreen.KITCHEN -> KitchenSubScreen(
            settings = data.settings,
            onSave = planner::saveSettings,
            onBack = { subScreen = null },
        )
        SettingsSubScreen.LISTS -> ListsSubScreen(data, planner, onBack = { subScreen = null })
        SettingsSubScreen.DATA -> DataSubScreen(planner, onBack = { subScreen = null })
        SettingsSubScreen.APPEARANCE -> AppearanceSubScreen(
            onBack = { subScreen = null },
            viewModel = viewModel,
        )
        SettingsSubScreen.TIMELINE -> {
            val prefs by viewModel.preferences.collectAsState()
            TimelineSubScreen(
                look = prefs.timelineLook(),
                wcag = prefs.wcagMode,
                ovens = data.settings.kitchen.ovens.map { it.name },
                onColour = viewModel::setTimelineColour,
                onUsualColours = viewModel::clearTimelineColours,
                onPatterns = viewModel::setTimelinePatterns,
                onBack = { subScreen = null },
            )
        }
        SettingsSubScreen.ABOUT -> AboutSubScreen(
            onBack = { subScreen = null },
            onNavigateToLicenses = onNavigateToLicenses,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SettingsMainList(
    onNavigate: (SettingsSubScreen) -> Unit,
) {
    Scaffold(
        topBar = { AppNameBar() }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(innerPadding),
            verticalArrangement = Arrangement.spacedBy(Dimens.section),
        ) {
            ScreenTitle("Settings")
            SettingsGroup("Your kitchen") {
                SettingsNavItem(
                    title    = "Sharing",
                    subtitle = "The same meals on every phone",
                    icon     = Icons.Filled.Sync,
                    onClick  = { onNavigate(SettingsSubScreen.SHARING) },
                )
                SettingsNavItem(
                    title    = "Kitchen",
                    subtitle = "Ovens, hob, and who you cook for",
                    icon     = Icons.Filled.Kitchen,
                    onClick  = { onNavigate(SettingsSubScreen.KITCHEN) },
                )
                SettingsNavItem(
                    title    = "Lists and tags",
                    subtitle = "Categories, methods and jobs",
                    icon     = Icons.AutoMirrored.Filled.List,
                    onClick  = { onNavigate(SettingsSubScreen.LISTS) },
                )
                SettingsNavItem(
                    title    = "Import and export",
                    subtitle = "Bring in the web planner, or save a copy",
                    icon     = Icons.Filled.ImportExport,
                    onClick  = { onNavigate(SettingsSubScreen.DATA) },
                )
            }
            SettingsGroup("Look") {
                SettingsNavItem(
                    title    = "Appearance",
                    subtitle = "Colour themes, light and dark",
                    icon     = Icons.Filled.Palette,
                    onClick  = { onNavigate(SettingsSubScreen.APPEARANCE) },
                )
                SettingsNavItem(
                    title    = "Timeline",
                    subtitle = "Colours and patterns for each oven, the hob and more",
                    icon     = Icons.Filled.ViewTimeline,
                    onClick  = { onNavigate(SettingsSubScreen.TIMELINE) },
                )
            }
            SettingsGroup("The app") {
                SettingsNavItem(
                    title    = "About",
                    subtitle = "Version, what’s new and licences",
                    icon     = Icons.Filled.Info,
                    onClick  = { onNavigate(SettingsSubScreen.ABOUT) },
                )
            }

            Spacer(Modifier.height(Dimens.page))
        }
    }
}

@Composable
private fun AppearanceSubScreen(
    onBack: () -> Unit,
    viewModel: SettingsViewModel,
) {
    val prefs by viewModel.preferences.collectAsState()
    val currentTheme = runCatching { AppTheme.valueOf(prefs.theme) }.getOrDefault(AppTheme.PEACH_LILAC)
    val savedThemes  by viewModel.customColorThemes.collectAsState()
    val activeProfileId = prefs.customActiveProfileId

    var themeName by rememberSaveable { mutableStateOf("") }

    LaunchedEffect(activeProfileId) {
        if (activeProfileId != -1L) {
            val active = savedThemes.find { it.id == activeProfileId }
            if (active != null) themeName = active.name
        } else {
            themeName = "Theme ${savedThemes.size + 1}"
        }
    }

    SettingsSubScreenScaffold(title = "Appearance", onBack = onBack) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(innerPadding)
                .padding(Dimens.page),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            CompactThemePicker(
                currentTheme        = currentTheme,
                wcagMode            = prefs.wcagMode,
                onThemeSelected     = { viewModel.setTheme(it.name) },
                onWcagToggled       = { viewModel.setWcagMode(it) },
                customPrimaryHue    = prefs.customPrimaryHue,
                customSecondaryHue  = prefs.customSecondaryHue,
                customTertiaryHue   = prefs.customTertiaryHue,
                customPrimaryArgb   = prefs.customPrimaryArgb,
                customSecondaryArgb = prefs.customSecondaryArgb,
                customTertiaryArgb  = prefs.customTertiaryArgb,
                customLightBackgroundArgb = prefs.customLightBackgroundArgb,
                customDarkBackgroundArgb  = prefs.customDarkBackgroundArgb,
                customThemeMode     = prefs.customThemeMode,
                onCustomHuesChange  = { pH, sH, tH -> viewModel.setCustomHues(pH, sH, tH) },
                onCustomArgbsChange = { p, s, t -> viewModel.setCustomArgbs(p, s, t) },
                onCustomBackgroundArgbsChange = { light, dark ->
                    viewModel.setCustomBackgroundArgbs(light, dark)
                },
                onCustomThemeModeChange = { viewModel.setCustomThemeMode(it) },
            )

            HorizontalDivider()

            // ── Save current custom theme ─────────────────────────────────────
            Text(
                "Saved themes",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            if (currentTheme == AppTheme.CUSTOM) {
                OutlinedTextField(
                    value         = themeName,
                    onValueChange = { themeName = it },
                    label         = { Text("Theme name") },
                    singleLine    = true,
                    modifier      = Modifier.fillMaxWidth(),
                )
                if (activeProfileId != -1L) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick  = { if (themeName.isNotBlank()) viewModel.saveCustomColorTheme(themeName.trim()) },
                            enabled  = themeName.isNotBlank(),
                            modifier = Modifier.weight(1f),
                        ) { Text("Save as new") }
                        FilledTonalButton(
                            onClick  = { if (themeName.isNotBlank()) viewModel.updateCustomColorTheme(themeName.trim()) },
                            enabled  = themeName.isNotBlank(),
                            modifier = Modifier.weight(1f),
                        ) { Text("Update") }
                    }
                } else {
                    FilledTonalButton(
                        onClick  = { if (themeName.isNotBlank()) viewModel.saveCustomColorTheme(themeName.trim()) },
                        enabled  = themeName.isNotBlank(),
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text("Save") }
                }
            }

            // ── Saved themes list ─────────────────────────────────────────────
            SavedThemesList(
                themes          = savedThemes,
                activeProfileId = activeProfileId,
                onLoad          = { viewModel.loadCustomColorTheme(it) },
                onDelete        = { viewModel.deleteCustomColorTheme(it) },
                onRename        = { theme, name -> viewModel.renameCustomColorTheme(theme, name) },
            )
        }
    }

}

@Composable
private fun AboutSubScreen(
    onBack: () -> Unit,
    onNavigateToLicenses: () -> Unit,
) {
    val context = LocalContext.current
    var showChangelog by remember { mutableStateOf(false) }

    SettingsSubScreenScaffold(title = "About", onBack = onBack) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(innerPadding)
                .padding(Dimens.page),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                Modifier.semantics(mergeDescendants = true) { heading() },
                Arrangement.spacedBy(12.dp),
                Alignment.CenterVertically,
            ) {
                Image(painterResource(R.drawable.ic_bowls), contentDescription = null, Modifier.size(64.dp, 50.dp))
                Column {
                    Text(stringResource(R.string.app_name), style = MaterialTheme.typography.headlineMedium)
                    SoftText("Version ${BuildConfig.VERSION_NAME}")
                }
            }

            Text(
                "Works out when to start each part of a meal, so it’s all ready at the same time.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )

            HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))

            FilledTonalButton(
                onClick  = { showChangelog = true },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("What's New")
            }

            OutlinedButton(
                onClick  = onNavigateToLicenses,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("Open-source licences")
            }
        }
    }

    if (showChangelog) {
        val entries = remember {
            runCatching {
                context.assets.open("CHANGELOG.md").bufferedReader().readText()
                    .let { parseChangelog(it) }
            }.getOrDefault(emptyList())
        }
        ChangelogDialog(
            entries   = entries,
            onDismiss = { showChangelog = false },
        )
    }
}
