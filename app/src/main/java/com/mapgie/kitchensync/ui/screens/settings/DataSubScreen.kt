package com.mapgie.kitchensync.ui.screens.settings

import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.mapgie.kitchensync.ui.components.Section
import com.mapgie.kitchensync.ui.planner.PlannerViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException
import java.time.LocalDate

internal suspend fun Context.read(uri: Uri): String? = withContext(Dispatchers.IO) {
    try {
        contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
    } catch (_: IOException) {
        null
    }
}

private suspend fun Context.write(uri: Uri, text: String): Boolean = withContext(Dispatchers.IO) {
    try {
        contentResolver.openOutputStream(uri, "wt")?.bufferedWriter()?.use { it.write(text) } != null
    } catch (_: IOException) {
        false
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DataSubScreen(viewModel: PlannerViewModel, onBack: () -> Unit) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    var status by rememberSaveable { mutableStateOf("") }

    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            scope.launch {
                val text = context.read(uri)
                if (text == null) status = "That file couldn’t be opened." else viewModel.import(text) { status = it }
            }
        }
    }
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        val text = viewModel.export()
        if (uri != null && text != null) {
            scope.launch { status = if (context.write(uri, text)) "Saved." else "That file couldn’t be saved." }
        }
    }

    SettingsSubScreenScaffold("Import and export", onBack) { padding ->
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(padding).padding(16.dp),
            Arrangement.spacedBy(28.dp),
        ) {
            if (status.isNotEmpty()) {
                Text(status, Modifier.semantics { liveRegion = LiveRegionMode.Polite }, fontWeight = FontWeight.Bold)
            }
            Section(
                "Bring in your planner",
                help = "In the web planner, open Kitchen, scroll to “Take your data with you”, and download or copy it. " +
                    "Foods and meals you already have here are updated, and your lists and kitchen are replaced.",
            ) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    // Some file apps don't know a .json file by its type, so allow any
                    Button(onClick = { open.launch(arrayOf("*/*")) }) { Text("Choose a file") }
                    OutlinedButton(onClick = {
                        val text = clipboard.getText()?.text.orEmpty()
                        if (text.isBlank()) status = "There’s nothing copied yet." else viewModel.import(text) { status = it }
                    }) { Text("Paste what I copied") }
                }
            }
            Section("Take your data with you", help = "Everything as one file: foods, meals, tags and settings. The web planner’s format.") {
                OutlinedButton(onClick = { save.launch("kitchen-sync-${LocalDate.now()}.json") }) { Text("Save a copy") }
            }
        }
    }
}
