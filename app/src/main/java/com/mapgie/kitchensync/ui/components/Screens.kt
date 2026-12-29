package com.mapgie.kitchensync.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.isSpecified
import androidx.compose.ui.graphics.takeOrElse
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.mapgie.kitchensync.R
import com.mapgie.kitchensync.ui.theme.BrandFontFamily
import com.mapgie.kitchensync.ui.theme.Dimens
import com.mapgie.kitchensync.ui.theme.LocalChartColors
import com.mapgie.kitchensync.ui.theme.PillShape
import com.mapgie.kitchensync.ui.theme.listCard

/** The app's name, across the top of every tab. */
@Composable
fun AppNameBar() {
    val colours = LocalChartColors.current
    Surface(color = colours.deck, contentColor = colours.accent) {
        Row(
            Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = Dimens.page).padding(top = 12.dp, bottom = 4.dp),
            Arrangement.spacedBy(Dimens.related),
            Alignment.CenterVertically,
        ) {
            Image(painterResource(R.drawable.ic_bowls), contentDescription = null)
            Text(stringResource(R.string.app_name), style = MaterialTheme.typography.titleMedium, fontFamily = BrandFontFamily)
        }
    }
}

/** A screen's title on the coloured band, with its main button if it has one. [underName] is false where [AppNameBar] isn't above it. [intro] is a line under the title. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ScreenTitle(title: String, underName: Boolean = true, intro: String? = null, action: @Composable () -> Unit = {}) {
    val colours = LocalChartColors.current
    Surface(color = colours.deck, contentColor = colours.onDeck) {
        FlowRow(
            Modifier.fillMaxWidth().padding(horizontal = Dimens.page).padding(top = if (underName) 4.dp else 12.dp, bottom = 12.dp),
            Arrangement.SpaceBetween,
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            Text(title, Modifier.heightIn(min = 48.dp).wrapContentHeight().semantics { heading() }, style = MaterialTheme.typography.headlineMedium)
            action()
            intro?.let { Text(it, Modifier.fillMaxWidth()) }
        }
    }
}

/** Takes the place of [ScreenTitle] while someone searches. The keyboard opens with it, unless there's a search in it already. */
@Composable
fun SearchTitle(query: String, onQuery: (String) -> Unit, hint: String, onClose: () -> Unit) {
    val colours = LocalChartColors.current
    val scheme = MaterialTheme.colorScheme
    val focus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    LaunchedEffect(Unit) { if (query.isEmpty()) focus.requestFocus() }
    Surface(color = colours.deck, contentColor = colours.onDeck) {
        Row(Modifier.fillMaxWidth().padding(start = Dimens.line, end = Dimens.page, top = 4.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClose, Modifier.size(48.dp)) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Stop searching") }
            OutlinedTextField(
                query, { onQuery(it.take(80)) },
                Modifier.weight(1f).focusRequester(focus).semantics { contentDescription = "Search" },
                singleLine = true,
                shape = PillShape,
                placeholder = { Text(hint, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                trailingIcon = if (query.isEmpty()) null else ({
                    IconButton({ onQuery(""); focus.requestFocus() }, Modifier.size(48.dp)) { Icon(Icons.Default.Close, contentDescription = "Clear the search") }
                }),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { keyboard?.hide() }),
                colors = OutlinedTextFieldDefaults.colors(focusedContainerColor = scheme.listCard, unfocusedContainerColor = scheme.listCard),
            )
        }
    }
}

/**
 * A page whose title stays at the top while [content] scrolls under it. Once that's scrolled, the title is smaller and on
 * one line. It never takes more than three, or large text could leave no room for the page. [action] is beside it all
 * the while.
 */
@Composable
fun PinnedTitlePage(title: String, modifier: Modifier = Modifier, action: @Composable () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    val colours = LocalChartColors.current
    val scroll = rememberScrollState()
    var fullHeight by remember { mutableIntStateOf(0) }
    val saved = with(LocalDensity.current) { (fullHeight - SMALL_TITLE.roundToPx()).coerceAtLeast(0) }
    // Not until what's under the title has moved up by as much as it shrinks, so that no gap opens
    val small by remember(saved) { derivedStateOf { scroll.value > saved } }
    Box(modifier) {
        // Laid over the page, not above it. If shrinking gave the page more room, a page that only just scrolls would
        // stop scrolling, and the title would flicker between its two sizes.
        Surface(
            // First, as the space left for it below is measured after it
            Modifier.zIndex(1f).layout { measurable, constraints ->
                val bar = measurable.measure(constraints)
                if (!small) fullHeight = bar.height
                layout(bar.width, bar.height) { bar.place(0, 0) }
            },
            color = colours.deck, contentColor = colours.onDeck,
        ) {
            Row(
                Modifier.fillMaxWidth().heightIn(min = SMALL_TITLE).padding(horizontal = Dimens.page, vertical = if (small) Dimens.line else Dimens.cardGap),
                Arrangement.spacedBy(Dimens.related),
                Alignment.CenterVertically,
            ) {
                Text(
                    title, Modifier.weight(1f).semantics { heading() },
                    maxLines = if (small) 1 else 3, overflow = TextOverflow.Ellipsis,
                    style = if (small) MaterialTheme.typography.titleLarge.copy(fontFamily = BrandFontFamily) else MaterialTheme.typography.headlineMedium,
                )
                action()
            }
        }
        Column(Modifier.fillMaxSize().verticalScroll(scroll)) {
            Spacer(Modifier.layout { measurable, _ -> measurable.measure(Constraints()).run { layout(0, fullHeight) { place(0, 0) } } })
            content()
        }
    }
}

/** The height of a title that's been scrolled: the buttons beside it, and a little space. */
private val SMALL_TITLE = 56.dp

/** A card like every other card in the app. [colour] is for a list on a tinted page, where it has a slight shadow too. */
@Composable
fun AppCard(modifier: Modifier = Modifier, colour: Color = Color.Unspecified, content: @Composable ColumnScope.() -> Unit) {
    Card(
        modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(colour.takeOrElse { MaterialTheme.colorScheme.surfaceContainer }, MaterialTheme.colorScheme.onSurface),
        elevation = CardDefaults.cardElevation(if (colour.isSpecified) 1.dp else 0.dp),
        content = content,
    )
}

/** What a tab says while it's empty, and how to start filling it. */
@Composable
fun EmptyTab(title: String, text: String, modifier: Modifier = Modifier, action: @Composable () -> Unit = {}) {
    Column(modifier.fillMaxWidth().padding(Dimens.section), Arrangement.spacedBy(Dimens.cardGap, Alignment.CenterVertically), Alignment.CenterHorizontally) {
        Text(title, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
        Text(text, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
        action()
    }
}

/** Offers to go back to a form that was left without saving. */
@Composable
fun UnsavedCard(what: String, name: String, onOpen: () -> Unit, modifier: Modifier = Modifier, colour: Color = Color.Unspecified) {
    AppCard(modifier, colour) {
        Column(Modifier.padding(Dimens.card), Arrangement.spacedBy(Dimens.related)) {
            Text("You have $what you haven’t saved: ${name.ifBlank { "not named yet" }}.")
            OutlinedButton(onClick = onOpen) { Text("Carry on") }
        }
    }
}
