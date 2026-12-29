package com.mapgie.kitchensync.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.mapgie.kitchensync.R
import com.mapgie.kitchensync.ui.theme.BrandFontFamily
import com.mapgie.kitchensync.ui.theme.Dimens
import com.mapgie.kitchensync.ui.theme.LocalChartColors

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

/** A card like every other card in the app. */
@Composable
fun AppCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Card(
        modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(MaterialTheme.colorScheme.surfaceContainer, MaterialTheme.colorScheme.onSurface),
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
fun UnsavedCard(what: String, name: String, onOpen: () -> Unit, modifier: Modifier = Modifier) {
    AppCard(modifier) {
        Column(Modifier.padding(Dimens.card), Arrangement.spacedBy(Dimens.related)) {
            Text("You have $what you haven’t saved: ${name.ifBlank { "not named yet" }}.")
            OutlinedButton(onClick = onOpen) { Text("Carry on") }
        }
    }
}
