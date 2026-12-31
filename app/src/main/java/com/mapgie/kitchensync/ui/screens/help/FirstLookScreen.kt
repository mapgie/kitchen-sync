package com.mapgie.kitchensync.ui.screens.help

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.mapgie.kitchensync.ui.planner.FirstLook
import com.mapgie.kitchensync.ui.theme.Dimens
import com.mapgie.kitchensync.ui.theme.LocalChartColors
import kotlinx.coroutines.launch

/** What new users see once, before anything else: what the app does for them, a page at a time. */
@Composable
fun FirstLookScreen(onDone: () -> Unit) {
    val pages = FirstLook.entries
    val pager = rememberPagerState { pages.size }
    val scope = rememberCoroutineScope()
    val at = pager.currentPage
    BackHandler(enabled = at > 0) { scope.launch { pager.animateScrollToPage(at - 1) } }
    Surface(Modifier.fillMaxSize()) {
        Column {
            HorizontalPager(pager, Modifier.weight(1f)) { Page(pages[it], onSkip = onDone) }
            Row(
                Modifier.fillMaxWidth().navigationBarsPadding().padding(Dimens.section),
                Arrangement.SpaceBetween,
                Alignment.CenterVertically,
            ) {
                Row(
                    Modifier.clearAndSetSemantics {
                        contentDescription = "Page ${at + 1} of ${pages.size}: ${pages[at].title}"
                        liveRegion = LiveRegionMode.Polite
                    },
                    Arrangement.spacedBy(Dimens.related),
                ) {
                    val scheme = MaterialTheme.colorScheme
                    // The page it's on is longer as well as darker
                    pages.indices.forEach { Box(Modifier.size(if (it == at) 24.dp else 8.dp, 8.dp).background(if (it == at) scheme.primary else scheme.outline, CircleShape)) }
                }
                val last = at == pages.lastIndex
                Button({ if (last) onDone() else scope.launch { pager.animateScrollToPage(at + 1) } }, Modifier.heightIn(min = 52.dp)) { Text(if (last) "Let’s cook" else "Next") }
            }
        }
    }
}

/** All of it scrolls, as large text would leave little room under the title. */
@Composable
private fun Page(page: FirstLook, onSkip: () -> Unit) {
    val colours = LocalChartColors.current
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        Surface(color = colours.deck, contentColor = colours.onDeck) {
            Column(Modifier.fillMaxWidth().statusBarsPadding().padding(start = Dimens.section, end = 12.dp, top = 12.dp, bottom = 28.dp), Arrangement.spacedBy(Dimens.related)) {
                TextButton(onSkip, Modifier.align(Alignment.End)) { Text("Skip", color = colours.accent) }
                Text(page.title, Modifier.padding(end = 12.dp).semantics { heading() }, style = MaterialTheme.typography.headlineLarge)
                Text(page.intro, Modifier.padding(end = 12.dp), style = MaterialTheme.typography.bodyLarge)
            }
        }
        Column(Modifier.fillMaxWidth().padding(horizontal = Dimens.section, vertical = 28.dp), Arrangement.spacedBy(28.dp)) {
            page.points.forEach { Point(it) }
            page.end?.let { Words(it) }
        }
    }
}
