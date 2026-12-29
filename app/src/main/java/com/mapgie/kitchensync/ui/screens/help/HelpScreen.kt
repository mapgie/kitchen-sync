package com.mapgie.kitchensync.ui.screens.help

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Accessibility
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CheckBox
import androidx.compose.material.icons.filled.CheckBoxOutlineBlank
import androidx.compose.material.icons.filled.Kitchen
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SoupKitchen
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Update
import androidx.compose.material.icons.filled.ViewTimeline
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.mapgie.kitchensync.permission.PermissionHelper
import com.mapgie.kitchensync.ui.planner.HelpGroup
import com.mapgie.kitchensync.ui.planner.HelpPage
import com.mapgie.kitchensync.ui.planner.HelpPoint
import com.mapgie.kitchensync.ui.planner.HelpSample
import com.mapgie.kitchensync.ui.screens.settings.SettingsGroup
import com.mapgie.kitchensync.ui.screens.settings.SettingsNavItem
import com.mapgie.kitchensync.ui.screens.settings.renderInlineMarkdown
import com.mapgie.kitchensync.ui.theme.Dimens
import com.mapgie.kitchensync.ui.theme.LocalChartColors
import com.mapgie.kitchensync.ui.theme.PillShape

private val HelpPage.icon
    get() = when (this) {
        HelpPage.HOW_IT_WORKS -> Icons.Filled.Lightbulb
        HelpPage.COOKING -> Icons.Filled.SoupKitchen
        HelpPage.CHANGES -> Icons.Filled.Update
        HelpPage.TIMERS -> Icons.Filled.Timer
        HelpPage.TIMELINE -> Icons.Filled.ViewTimeline
        HelpPage.OVENS -> Icons.Filled.Kitchen
        HelpPage.FOODS -> Icons.Filled.Restaurant
        HelpPage.PLANNING -> Icons.Filled.CalendarMonth
        HelpPage.MEALS -> Icons.Filled.Search
        HelpPage.SHARING -> Icons.Filled.Sync
        HelpPage.SEEING -> Icons.Filled.Accessibility
    }

/** Settings > Help: the list of pages, and each page. */
@Composable
fun HelpScreen(onBack: () -> Unit) {
    var page by rememberSaveable { mutableStateOf<HelpPage?>(null) }
    // Kept here so that the list is where it was left when someone comes back to it
    val list = rememberScrollState()
    BackHandler(enabled = page != null) { page = null }
    val open = page
    Scaffold(topBar = { Title(open?.title ?: "Help", onBack = { if (open == null) onBack() else page = null }) }) { padding ->
        if (open == null) {
            Column(Modifier.fillMaxSize().padding(padding).verticalScroll(list).padding(vertical = Dimens.page), Arrangement.spacedBy(Dimens.section)) {
                HelpGroup.entries.forEach { group ->
                    SettingsGroup(group.title) {
                        HelpPage.entries.filter { it.group == group }.forEach { SettingsNavItem(it.title, it.about, it.icon, onClick = { page = it }) }
                    }
                }
            }
        } else {
            Column(Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState())) { Points(open.points) }
        }
    }
}

/** What new users see once, before anything else: [HelpPage.HOW_IT_WORKS], and where to find it again. */
@Composable
fun HowItWorksScreen(onDone: () -> Unit) {
    val page = HelpPage.HOW_IT_WORKS
    Scaffold(
        bottomBar = {
            Surface(color = MaterialTheme.colorScheme.surfaceContainerLow) {
                Button(onDone, Modifier.fillMaxWidth().navigationBarsPadding().padding(Dimens.page).heightIn(min = 52.dp)) { Text("Got it") }
            }
        },
    ) { padding ->
        // The title scrolls too, as large text would leave little room under it
        Column(Modifier.fillMaxSize().padding(bottom = padding.calculateBottomPadding()).verticalScroll(rememberScrollState())) {
            Title(page.title, intro = "Four things to know before you cook. The rest can wait.")
            Points(page.points + HelpPoint("Read this again any time", "It’s in Settings, under Help, with a page on each part of the app."))
        }
    }
}

/** On the coloured band, like every other title, but on as many lines as it needs. */
@Composable
private fun Title(title: String, intro: String? = null, onBack: (() -> Unit)? = null) {
    val colours = LocalChartColors.current
    Surface(color = colours.deck, contentColor = colours.onDeck) {
        Row(
            Modifier.fillMaxWidth().statusBarsPadding().padding(start = if (onBack == null) Dimens.page else Dimens.line, end = Dimens.page).padding(vertical = Dimens.related),
            Arrangement.spacedBy(Dimens.related),
            Alignment.CenterVertically,
        ) {
            onBack?.let { IconButton(it, Modifier.size(48.dp)) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") } }
            Column(Modifier.weight(1f).padding(vertical = Dimens.related), Arrangement.spacedBy(Dimens.line)) {
                Text(title, Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineMedium)
                intro?.let { Text(it) }
            }
        }
    }
}

@Composable
private fun Points(points: List<HelpPoint>) {
    Column(Modifier.fillMaxWidth().padding(Dimens.page), Arrangement.spacedBy(20.dp)) {
        points.forEach { point ->
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(point.title, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium)
                Text(renderInlineMarkdown(point.text), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyLarge)
                point.sample?.let { Sample(it) }
            }
        }
    }
}

@Composable
private fun Sample(sample: HelpSample) {
    if (sample == HelpSample.NOTIFICATIONS) {
        val context = LocalContext.current
        OutlinedButton({ context.startActivity(PermissionHelper.notificationSettingsIntent(context)) }) { Text("Open notification settings") }
        return
    }
    // Only pictures. The words above say the same, so they aren't read out
    Box(Modifier.clearAndSetSemantics {}) {
        when (sample) {
            HelpSample.TICKED -> SampleStep("17:05", "Roast potatoes into the oven", done = true)
            HelpSample.TO_TICK -> SampleStep("17:05", "Roast potatoes into the oven")
            HelpSample.SKIP -> SampleStep("17:35", "Roast potatoes: turn") { Text("Skip", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge) }
            HelpSample.SET_TIMER -> SampleButton("Set timer")
            HelpSample.TIMER_ON_STEP -> SampleStep("17:05", "Roast potatoes into the oven", done = true, below = { SampleButton("Set timer") })
            HelpSample.BELL -> SampleStep("16:40", "Preheat the oven to 200°C") {
                Surface(color = MaterialTheme.colorScheme.primaryContainer, contentColor = MaterialTheme.colorScheme.onPrimaryContainer, shape = CircleShape) {
                    Icon(Icons.Filled.NotificationsActive, contentDescription = null, Modifier.padding(6.dp).size(20.dp))
                }
            }
            HelpSample.NOTIFICATIONS -> Unit
        }
    }
}

/** What a step looks like on Cook, but for the frame that shows it's an example. */
@Composable
private fun SampleStep(time: String, title: String, done: Boolean = false, below: @Composable ColumnScope.() -> Unit = {}, end: @Composable () -> Unit = {}) {
    val scheme = MaterialTheme.colorScheme
    Surface(Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.medium, border = BorderStroke(1.dp, scheme.outlineVariant)) {
        Row(Modifier.padding(horizontal = 12.dp, vertical = 10.dp), Arrangement.spacedBy(12.dp)) {
            Icon(
                if (done) Icons.Default.CheckBox else Icons.Default.CheckBoxOutlineBlank, contentDescription = null,
                tint = if (done) scheme.primary else scheme.onSurfaceVariant,
            )
            Text(time, color = scheme.primary, style = MaterialTheme.typography.titleMedium, textDecoration = TextDecoration.Underline)
            Column(Modifier.weight(1f), Arrangement.spacedBy(6.dp)) {
                Text(title, style = MaterialTheme.typography.titleMedium, textDecoration = if (done) TextDecoration.LineThrough else null)
                below()
            }
            end()
        }
    }
}

/** Looks like an outlined button, without being one that does nothing. */
@Composable
private fun SampleButton(text: String) {
    Surface(shape = PillShape, border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)) {
        Text(text, Modifier.padding(horizontal = 20.dp, vertical = 8.dp), color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge)
    }
}
