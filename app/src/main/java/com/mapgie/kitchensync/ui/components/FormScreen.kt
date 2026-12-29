package com.mapgie.kitchensync.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.mapgie.kitchensync.ui.theme.Dimens

/** A scrolling form with Save always in reach at the bottom. [intro] goes under the title, [beside] beside it, and [more] adds buttons beside Cancel. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FormScreen(
    title: String?,
    saveLabel: String,
    problem: String?,
    onSave: () -> Unit,
    onCancel: () -> Unit,
    intro: String? = null,
    cancelLabel: String = "Cancel",
    more: @Composable () -> Unit = {},
    beside: @Composable () -> Unit = {},
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(Modifier.fillMaxSize().imePadding()) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            title?.let { ScreenTitle(it, underName = false, intro = intro, action = beside) }
            Column(Modifier.padding(Dimens.page), Arrangement.spacedBy(Dimens.section), content = content)
        }
        Surface(color = MaterialTheme.colorScheme.surfaceContainer) {
            Column(Modifier.fillMaxWidth().padding(horizontal = Dimens.page, vertical = 8.dp)) {
                problem?.let {
                    Text(
                        it,
                        Modifier.semantics { liveRegion = LiveRegionMode.Assertive },
                        color = MaterialTheme.colorScheme.error,
                        fontWeight = FontWeight.Bold,
                    )
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), itemVerticalAlignment = Alignment.CenterVertically) {
                    Button(onClick = onSave) { Text(saveLabel) }
                    TextButton(onClick = onCancel) { Text(cancelLabel) }
                    more()
                }
            }
        }
    }
}
