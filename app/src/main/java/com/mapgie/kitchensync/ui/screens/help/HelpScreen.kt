package com.mapgie.kitchensync.ui.screens.help

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Kitchen
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.SoupKitchen
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Update
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.mapgie.kitchensync.ui.components.AppCard
import com.mapgie.kitchensync.ui.planner.HelpFix
import com.mapgie.kitchensync.ui.planner.HelpPoint
import com.mapgie.kitchensync.ui.planner.HelpTopic
import com.mapgie.kitchensync.ui.screens.settings.SettingsNavItem
import com.mapgie.kitchensync.ui.screens.settings.renderInlineMarkdown
import com.mapgie.kitchensync.ui.theme.Dimens
import com.mapgie.kitchensync.ui.theme.LocalChartColors

private val HelpTopic.icon
    get() = when (this) {
        HelpTopic.SET_UP -> Icons.Filled.Kitchen
        HelpTopic.TOGETHER -> Icons.Filled.SoupKitchen
        HelpTopic.NEVER_MISS -> Icons.Filled.NotificationsActive
        HelpTopic.CHANGE -> Icons.Filled.Update
        HelpTopic.AGAIN -> Icons.Filled.Replay
        HelpTopic.PHONES -> Icons.Filled.Sync
    }

private const val FIXES = "Something not working?"

/** Settings > Help: how to make the most of the app, and a page of its own for putting things right. */
@Composable
fun HelpScreen(onBack: () -> Unit) {
    var fixing by rememberSaveable { mutableStateOf(false) }
    // Kept here so that the first page is as it was left when someone comes back to it
    var open by rememberSaveable { mutableStateOf(emptyList<String>()) }
    val scroll = rememberScrollState()
    BackHandler(enabled = fixing) { fixing = false }
    Scaffold(topBar = { Title(if (fixing) FIXES else "Help", onBack = { if (fixing) fixing = false else onBack() }) }) { padding ->
        val page = Modifier.fillMaxSize().padding(padding)
        if (fixing) {
            var openFixes by rememberSaveable { mutableStateOf(emptyList<String>()) }
            Column(page.verticalScroll(rememberScrollState()).padding(vertical = Dimens.related)) {
                HelpFix.entries.forEach { fix ->
                    Opens(fix.title, fix.name in openFixes, { openFixes = openFixes.toggled(fix.name) }) {
                        fix.lines.forEachIndexed { at, line ->
                            Words(line)
                            if (at == 0) fix.button?.let { Sample(it) }
                        }
                    }
                }
            }
        } else {
            Column(page.verticalScroll(scroll).padding(top = 20.dp, bottom = Dimens.section)) {
                Text(
                    "Make the most of it", Modifier.padding(horizontal = Dimens.page).padding(bottom = Dimens.related).semantics { heading() },
                    color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.titleLarge,
                )
                HelpTopic.entries.forEach { topic ->
                    Opens(topic.title, topic.name in open, { open = open.toggled(topic.name) }, topic.about, topic.icon) {
                        topic.points.forEach { Point(it) }
                        topic.important?.let { Important(it) }
                    }
                }
                AppCard(Modifier.padding(horizontal = Dimens.page).padding(top = 28.dp)) {
                    SettingsNavItem(FIXES, "Quick fixes, such as a timer that didn’t ring", Icons.Filled.Build, onClick = { fixing = true })
                }
            }
        }
    }
}

private fun List<String>.toggled(name: String) = if (name in this) this - name else this + name

/** On the coloured band, like every other title, but on as many lines as it needs. */
@Composable
private fun Title(title: String, onBack: () -> Unit) {
    val colours = LocalChartColors.current
    Surface(color = colours.deck, contentColor = colours.onDeck) {
        Row(
            Modifier.fillMaxWidth().statusBarsPadding().padding(start = Dimens.line, end = Dimens.page).padding(vertical = Dimens.related),
            Arrangement.spacedBy(Dimens.related),
            Alignment.CenterVertically,
        ) {
            IconButton(onBack, Modifier.size(48.dp)) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") }
            Text(title, Modifier.weight(1f).padding(vertical = Dimens.related).semantics { heading() }, style = MaterialTheme.typography.headlineMedium)
        }
    }
}

/** A title that opens and closes what's under it. */
@Composable
private fun Opens(title: String, open: Boolean, onToggle: () -> Unit, about: String? = null, icon: ImageVector? = null, content: @Composable ColumnScope.() -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Column {
        Row(
            Modifier.fillMaxWidth()
                .semantics {
                    role = Role.Button
                    heading()
                    stateDescription = if (open) "Open" else "Closed"
                }
                .clickable(onClick = onToggle)
                .heightIn(min = 72.dp).padding(horizontal = Dimens.page, vertical = Dimens.related),
            Arrangement.spacedBy(16.dp),
            Alignment.CenterVertically,
        ) {
            icon?.let { Icon(it, contentDescription = null, tint = scheme.primary) }
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                about?.let { Text(it, color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium) }
            }
            Icon(if (open) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore, contentDescription = null, tint = scheme.onSurfaceVariant)
        }
        if (open) Column(Modifier.fillMaxWidth().padding(horizontal = Dimens.page).padding(top = Dimens.line, bottom = 28.dp), Arrangement.spacedBy(18.dp), content = content)
        HorizontalDivider(Modifier.padding(horizontal = Dimens.page))
    }
}

@Composable
internal fun Point(point: HelpPoint) {
    Column(verticalArrangement = Arrangement.spacedBy(Dimens.line)) {
        Text(point.title, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium)
        Words(point.text)
        point.sample?.let { Column(Modifier.padding(top = 6.dp)) { Sample(it) } }
    }
}

@Composable
internal fun Words(text: String) {
    Text(renderInlineMarkdown(text), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyLarge)
}

@Composable
private fun Important(text: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Icon(Icons.Filled.Info, contentDescription = "Important", Modifier.padding(top = 2.dp).size(20.dp), tint = MaterialTheme.colorScheme.primary)
        Text(text, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodyLarge)
    }
}
