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
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.ImportExport
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Kitchen
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.material.icons.filled.Sell
import androidx.compose.material.icons.filled.Swipe
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.ViewTimeline
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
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
import androidx.compose.ui.platform.LocalUriHandler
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
import com.mapgie.kitchensync.data.model.PlannerSettings
import com.mapgie.kitchensync.data.sharing.KitchenSharing
import com.mapgie.kitchensync.ui.components.AppCard
import com.mapgie.kitchensync.ui.components.AppNameBar
import com.mapgie.kitchensync.ui.components.ScreenTitle
import com.mapgie.kitchensync.ui.components.SoftText
import com.mapgie.kitchensync.ui.planner.PlannerViewModel
import com.mapgie.kitchensync.ui.theme.AppTheme
import com.mapgie.kitchensync.ui.theme.CompactThemePicker
import com.mapgie.kitchensync.ui.theme.Dimens
import com.mapgie.kitchensync.ui.theme.SavedThemesList
import com.mapgie.kitchensync.ui.theme.timelineLook

internal const val DISCORD_URL = "https://discord.gg/xphnQCZeYq"
internal const val SUPPORT_URL = "https://github.com/sponsors/mapgie"

private enum class SettingsSubScreen { SHARING, TIMERS, KITCHEN, CATEGORIES, LISTS, MEAL_TAGS, DATA, APPEARANCE, TIMELINE, SWIPES, ABOUT }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    data: PlannerData,
    planner: PlannerViewModel,
    sharing: KitchenSharing,
    onNavigateToLicenses: () -> Unit,
    onHelp: () -> Unit,
    app: KitchenSyncApplication = LocalContext.current.applicationContext as KitchenSyncApplication,
    viewModel: SettingsViewModel = viewModel(
        factory = SettingsViewModel.Factory(app.preferencesStore, app.customColorThemeDao)
    ),
) {
    var subScreen by rememberSaveable { mutableStateOf<SettingsSubScreen?>(null) }

    // Meal tags can be opened from Appearance too, and goes back to where it was opened from
    var tagsFrom by rememberSaveable { mutableStateOf<SettingsSubScreen?>(null) }
    val closeTags = { subScreen = tagsFrom; tagsFrom = null }
    BackHandler(enabled = subScreen != null) {
        if (subScreen == SettingsSubScreen.MEAL_TAGS) closeTags() else subScreen = null
    }

    when (subScreen) {
        null -> SettingsMainList(onNavigate = { subScreen = it }, onHelp = onHelp)
        SettingsSubScreen.SHARING -> SharingSubScreen(sharing, onBack = { subScreen = null })
        SettingsSubScreen.TIMERS -> TimersSubScreen(viewModel, onBack = { subScreen = null })
        SettingsSubScreen.KITCHEN -> KitchenSubScreen(
            settings = data.settings,
            onSave = planner::saveKitchen,
            onBack = { subScreen = null },
        )
        SettingsSubScreen.CATEGORIES -> CategoriesSubScreen(data, planner, onBack = { subScreen = null })
        SettingsSubScreen.LISTS -> ListsSubScreen(data, planner, onBack = { subScreen = null })
        SettingsSubScreen.MEAL_TAGS -> MealTagsSubScreen(data, planner, onBack = closeTags)
        SettingsSubScreen.DATA -> DataSubScreen(planner, onBack = { subScreen = null })
        SettingsSubScreen.APPEARANCE -> AppearanceSubScreen(
            onBack = { subScreen = null },
            viewModel = viewModel,
            settings = data.settings,
            onTags = { tagsFrom = SettingsSubScreen.APPEARANCE; subScreen = SettingsSubScreen.MEAL_TAGS },
        )
        SettingsSubScreen.TIMELINE -> {
            val prefs by viewModel.preferences.collectAsState()
            TimelineSubScreen(
                look = prefs.timelineLook(),
                wcag = prefs.wcagMode,
                ovens = data.settings.kitchen.appliances.filter { it.bakes }.map { it.name },
                onColour = viewModel::setTimelineColour,
                onPattern = viewModel::setTimelinePattern,
                onUsual = viewModel::clearTimelineLook,
                onPatterns = viewModel::setTimelinePatterns,
                onBack = { subScreen = null },
            )
        }
        SettingsSubScreen.SWIPES -> {
            val prefs by viewModel.preferences.collectAsState()
            SwipeSubScreen(prefs.swipes, viewModel::setSwipe, onBack = { subScreen = null })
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
    onHelp: () -> Unit,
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
            SettingsGroup("Help") {
                SettingsNavItem(
                    title    = "How to use Kitchen Sync",
                    subtitle = "A page on each part of the app",
                    icon     = Icons.AutoMirrored.Filled.HelpOutline,
                    onClick  = onHelp,
                )
            }
            SettingsGroup("Your kitchen") {
                SettingsNavItem(
                    title    = "Sharing",
                    subtitle = "The same meals on every phone",
                    icon     = Icons.Filled.Sync,
                    onClick  = { onNavigate(SettingsSubScreen.SHARING) },
                )
                SettingsNavItem(
                    title    = "Timers",
                    subtitle = "Quick timers, and the ding before a step",
                    icon     = Icons.Filled.Timer,
                    onClick  = { onNavigate(SettingsSubScreen.TIMERS) },
                )
                SettingsNavItem(
                    title    = "Kitchen",
                    subtitle = "Ovens, hob, and who you cook for",
                    icon     = Icons.Filled.Kitchen,
                    onClick  = { onNavigate(SettingsSubScreen.KITCHEN) },
                )
                SettingsNavItem(
                    title    = "Food categories",
                    subtitle = "Their order, icons and colours",
                    icon     = Icons.Filled.Restaurant,
                    onClick  = { onNavigate(SettingsSubScreen.CATEGORIES) },
                )
                SettingsNavItem(
                    title    = "Meal tags",
                    subtitle = "Your own ways to sort meals, and their colours",
                    icon     = Icons.Filled.Sell,
                    onClick  = { onNavigate(SettingsSubScreen.MEAL_TAGS) },
                )
                SettingsNavItem(
                    title    = "Lists and tags",
                    subtitle = "Cooking methods, jobs and food tags",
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
                    subtitle = "Colour themes, and colours on meals",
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
            val links = LocalUriHandler.current
            SettingsGroup("Feedback") {
                SettingsNavItem(
                    title    = "Report a bug or suggest a feature",
                    subtitle = "Join the conversation on Discord",
                    icon     = Icons.Filled.BugReport,
                    onClick  = { links.openUri(DISCORD_URL) },
                )
            }
            SupportCard(onSupport = { links.openUri(SUPPORT_URL) }, Modifier.padding(horizontal = Dimens.page))
            SettingsGroup("The app") {
                SettingsNavItem(
                    title    = "Swipe actions",
                    subtitle = "What swiping a meal or food does",
                    icon     = Icons.Filled.Swipe,
                    onClick  = { onNavigate(SettingsSubScreen.SWIPES) },
                )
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

/** Asks for support, in its own colour so it isn't taken for a setting. The same card as in GoFlo. */
@Composable
private fun SupportCard(onSupport: () -> Unit, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    AppCard(modifier, scheme.tertiaryContainer) {
        CompositionLocalProvider(LocalContentColor provides scheme.onTertiaryContainer) {
            Row(
                Modifier.fillMaxWidth().padding(Dimens.card),
                Arrangement.spacedBy(12.dp),
                Alignment.CenterVertically,
            ) {
                Icon(Icons.Filled.FavoriteBorder, contentDescription = null, Modifier.size(Dimens.icon))
                Column(Modifier.weight(1f)) {
                    Text("Enjoying Kitchen Sync?", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "It’s free and open source. If you’d like to, you can buy me a coffee.",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
                Button(onClick = onSupport) { Text("Support") }
            }
        }
    }
}

@Composable
private fun AppearanceSubScreen(
    onBack: () -> Unit,
    viewModel: SettingsViewModel,
    settings: PlannerSettings,
    onTags: () -> Unit,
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
            verticalArrangement = Arrangement.spacedBy(Dimens.cardGap),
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
                customExtra = {
                    SaveTheme(themeName, { themeName = it }, saved = activeProfileId != -1L, viewModel)
                },
            )

            if (savedThemes.isNotEmpty()) GroupLabel("Saved themes", Modifier.padding(top = Dimens.related))
            SavedThemesList(
                themes          = savedThemes,
                activeProfileId = activeProfileId,
                onLoad          = { viewModel.loadCustomColorTheme(it) },
                onDelete        = { viewModel.deleteCustomColorTheme(it) },
                onRename        = { theme, name -> viewModel.renameCustomColorTheme(theme, name) },
            )

            GroupLabel("Meals", Modifier.padding(top = Dimens.related))
            SwitchRow(
                "Show mealtime indicators",
                "Label a meal breakfast, lunch, dinner or snack, and see its icon in Meals",
                prefs.showMealtimes, viewModel::setShowMealtimes,
            )
            MealLookSettings(prefs.mealLook, settings, viewModel::setMealLook, onTags)
        }
    }

}

/** Names and saves the custom colours. [saved] is true when they came from a saved theme, which can then be updated. */
@Composable
private fun SaveTheme(name: String, onName: (String) -> Unit, saved: Boolean, viewModel: SettingsViewModel) {
    val ready = name.isNotBlank()
    Column(Modifier.padding(vertical = Dimens.related), Arrangement.spacedBy(Dimens.related)) {
        OutlinedTextField(name, onName, Modifier.fillMaxWidth(), label = { Text("Theme name") }, singleLine = true)
        Row(horizontalArrangement = Arrangement.spacedBy(Dimens.related)) {
            if (saved) {
                Button(onClick = { viewModel.updateCustomColorTheme(name.trim()) }, enabled = ready) { Text("Update") }
                OutlinedButton(onClick = { viewModel.saveCustomColorTheme(name.trim()) }, enabled = ready) { Text("Save as new") }
            } else {
                Button(onClick = { viewModel.saveCustomColorTheme(name.trim()) }, enabled = ready) { Text("Save") }
            }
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
