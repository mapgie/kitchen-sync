package com.mapgie.kitchensync.ui.screens.welcome

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.mapgie.kitchensync.R
import com.mapgie.kitchensync.data.model.PlannerData
import com.mapgie.kitchensync.data.sharing.KitchenSharing
import com.mapgie.kitchensync.ui.components.SoftText
import com.mapgie.kitchensync.ui.planner.PlannerViewModel
import com.mapgie.kitchensync.ui.screens.settings.SharingSubScreen
import com.mapgie.kitchensync.ui.screens.settings.read
import com.mapgie.kitchensync.ui.theme.BrandFontFamily
import com.mapgie.kitchensync.ui.theme.Dimens
import com.mapgie.kitchensync.ui.theme.LocalChartColors
import kotlinx.coroutines.launch

private enum class Page { WELCOME, KITCHEN, JOIN }

/** The first thing someone sees with nothing saved on this phone. It goes once there is, or once they skip it. */
@Composable
fun WelcomeScreen(data: PlannerData, planner: PlannerViewModel, sharing: KitchenSharing, onSkip: () -> Unit) {
    var page by rememberSaveable { mutableStateOf(Page.WELCOME) }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var problem by rememberSaveable { mutableStateOf("") }
    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            scope.launch {
                val text = context.read(uri)
                if (text == null) problem = "That file couldn’t be opened." else planner.import(text) { problem = it }
            }
        }
    }

    BackHandler(enabled = page != Page.WELCOME) { page = Page.WELCOME }
    when (page) {
        // Some file apps don't know a .json file by its type, so allow any
        Page.WELCOME -> Welcome(problem, { page = Page.KITCHEN }, { page = Page.JOIN }, { open.launch(arrayOf("*/*")) }, onSkip)
        Page.KITCHEN -> Surface(Modifier.fillMaxSize()) {
            KitchenSetUpScreen(data, planner::saveKitchen, "Skip for now", onSkip, Modifier.systemBarsPadding())
        }
        Page.JOIN -> SharingSubScreen(sharing, onBack = { page = Page.WELCOME })
    }
}

@Composable
internal fun Welcome(problem: String, onSetUp: () -> Unit, onJoin: () -> Unit, onOpen: () -> Unit, onSkip: () -> Unit) {
    val colours = LocalChartColors.current
    Surface(Modifier.fillMaxSize(), color = colours.deck, contentColor = colours.onDeck) {
        BoxWithConstraints {
            val height = maxHeight
            // Fills the screen, and scrolls when large text needs more than that
            Column(Modifier.verticalScroll(rememberScrollState()).heightIn(min = height), Arrangement.SpaceBetween) {
                Column(
                    Modifier.fillMaxWidth().statusBarsPadding().padding(Dimens.section).padding(top = (height / 6).coerceAtMost(144.dp)),
                    Arrangement.spacedBy(Dimens.cardGap),
                    Alignment.CenterHorizontally,
                ) {
                    Image(painterResource(R.drawable.ic_bowls), contentDescription = null, Modifier.size(120.dp))
                    Text(
                        stringResource(R.string.app_name), Modifier.semantics { heading() },
                        color = colours.accent, style = MaterialTheme.typography.headlineLarge, fontFamily = BrandFontFamily, textAlign = TextAlign.Center,
                    )
                    Text(
                        "Say what you’re cooking and when you want to eat. It works out when each thing goes in, so it’s all ready together.",
                        style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center,
                    )
                }
                Surface(color = MaterialTheme.colorScheme.surface, shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)) {
                    Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(Dimens.section), Arrangement.spacedBy(Dimens.related)) {
                        val wide = Modifier.fillMaxWidth().heightIn(min = 52.dp)
                        if (problem.isNotEmpty()) {
                            Text(problem, Modifier.semantics { liveRegion = LiveRegionMode.Assertive }, fontWeight = FontWeight.Bold)
                        }
                        Button(onSetUp, wide) { Text("Set up my kitchen") }
                        OutlinedButton(onJoin, wide) { Text("Join a kitchen someone shares") }
                        OutlinedButton(onOpen, wide) { Text("Open a saved copy") }
                        TextButton(onSkip, Modifier.align(Alignment.CenterHorizontally)) { Text("Skip for now") }
                        SoftText("No account needed. Everything stays on this phone unless you choose to share it.")
                    }
                }
            }
        }
    }
}
