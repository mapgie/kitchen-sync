package com.mapgie.kitchensync.ui.screens.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import com.mapgie.kitchensync.engine.BarGroup
import com.mapgie.kitchensync.engine.BarKind
import com.mapgie.kitchensync.engine.MealPlan
import com.mapgie.kitchensync.engine.PlanBar
import com.mapgie.kitchensync.ui.components.AppCard
import com.mapgie.kitchensync.ui.components.BarSwatch
import com.mapgie.kitchensync.ui.components.SoftText
import com.mapgie.kitchensync.ui.screens.cook.ChartRow
import com.mapgie.kitchensync.ui.screens.cook.title
import com.mapgie.kitchensync.ui.theme.Dimens
import com.mapgie.kitchensync.ui.theme.LocalChartColors
import com.mapgie.kitchensync.ui.theme.TimelineColour
import com.mapgie.kitchensync.ui.theme.TimelineLook
import com.mapgie.kitchensync.ui.theme.TimelineSlot

/** A bar that can be given a look, with what it's called in this kitchen. */
internal data class TimelineRow(val slot: TimelineSlot, val name: String, val kind: BarKind, val oven: Int? = null)

/** The bars this kitchen can have. Ovens past the fifth share a look, so they share a row. */
internal fun timelineRows(ovens: List<String>): List<TimelineRow> {
    val ovenRows = ovens.indices.groupBy { TimelineSlot.oven(it) }
        .map { (slot, sharing) -> TimelineRow(slot, sharing.joinToString(" and ") { ovens[it] }, BarKind.OVEN, sharing.first()) }
    val others = listOf(
        BarKind.HEAT, BarKind.HOB, BarKind.GRILL, BarKind.MICROWAVE, BarKind.OTHER, BarKind.PREP, BarKind.WAIT, BarKind.REST,
    ).map { TimelineRow(TimelineSlot.of(it, null), it.title, it) }
    return ovenRows + others
}

/** "Hob and Grill look the same.", for each group that only their names tell apart. */
internal fun lookAlikeText(look: TimelineLook, rows: List<TimelineRow>): String =
    look.lookAlikes(rows.map { it.slot }).joinToString(" ") { group ->
        val names = group.map { slot -> rows.first { it.slot == slot }.name }
        "${names.dropLast(1).joinToString(", ")} and ${names.last()} look the same."
    }

/** Settings › Timeline: a colour and a pattern for each kind of bar, with a piece of timeline to try them on. */
@Composable
fun TimelineSubScreen(
    look: TimelineLook,
    wcag: Boolean,
    ovens: List<String>,
    onColour: (TimelineSlot, TimelineColour) -> Unit,
    onUsualColours: () -> Unit,
    onPatterns: (Collection<TimelineSlot>, Boolean) -> Unit,
    onBack: () -> Unit,
) {
    val rows = timelineRows(ovens)
    val slots = rows.map { it.slot }
    var open by rememberSaveable { mutableStateOf<TimelineSlot?>(null) }
    SettingsSubScreenScaffold("Timeline", onBack) { padding ->
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(padding).padding(vertical = Dimens.page),
            Arrangement.spacedBy(Dimens.section),
        ) {
            Column(Modifier.padding(horizontal = Dimens.page), Arrangement.spacedBy(Dimens.related)) {
                Preview(ovens)
                val alike = lookAlikeText(look, rows)
                if (alike.isNotEmpty()) SoftText(alike, Modifier.semantics { liveRegion = LiveRegionMode.Polite })
            }
            Column(Modifier.padding(horizontal = Dimens.page), Arrangement.spacedBy(Dimens.related)) {
                AppCard {
                    Box(Modifier.padding(Dimens.card)) {
                        SwitchRow(
                            label = "All patterns",
                            supportingText = if (wcag) {
                                "WCAG accessible colours turned these on. If you turn one off, its name still shows above the bar"
                            } else {
                                "Tell bars apart by more than their colour"
                            },
                            checked = look.patterns.containsAll(slots),
                            onCheckedChange = { onPatterns(slots, it) },
                        )
                    }
                }
            }
            SettingsGroup("Colours and patterns") {
                rows.forEachIndexed { i, row ->
                    if (i > 0) HorizontalDivider()
                    LookRow(
                        row, look,
                        open = open == row.slot,
                        onOpen = { open = row.slot.takeIf { it != open } },
                        onColour = { onColour(row.slot, it) },
                        onPattern = { onPatterns(listOf(row.slot), it) },
                    )
                }
            }
            Column {
                SoftText(
                    "Tap a bar to change its colour. Its switch turns the pattern on or off. These are only for this phone.",
                    Modifier.padding(horizontal = Dimens.page + Dimens.line),
                )
                if (look.chosen.isNotEmpty()) {
                    TextButton(onUsualColours, Modifier.padding(horizontal = Dimens.line)) { Text("Use the usual colours") }
                }
            }
        }
    }
}

@Composable
private fun LookRow(
    row: TimelineRow,
    look: TimelineLook,
    open: Boolean,
    onOpen: () -> Unit,
    onColour: (TimelineColour) -> Unit,
    onPattern: (Boolean) -> Unit,
) {
    val colour = look.colour(row.slot)
    val patterned = row.slot in look.patterns
    val opens = if (colour == null) Modifier else {
        Modifier.semantics { role = Role.Button; stateDescription = if (open) "Colours showing" else "Colours hidden" }.clickable(onClick = onOpen)
    }
    Column {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Row(
                Modifier.weight(1f).then(opens).heightIn(min = 72.dp).padding(start = Dimens.card, top = Dimens.related, bottom = Dimens.related),
                Arrangement.spacedBy(12.dp),
                Alignment.CenterVertically,
            ) {
                // On the timeline's own ground, so it looks here as it does there
                Box(Modifier.background(LocalChartColors.current.panel, RoundedCornerShape(8.dp)).padding(6.dp)) {
                    BarSwatch(row.kind, row.oven, Modifier.size(44.dp, 22.dp))
                }
                Column(Modifier.weight(1f)) {
                    Text(row.name, style = MaterialTheme.typography.titleMedium)
                    val hue = colour?.title ?: "Its oven’s colour"
                    SoftText(if (patterned) "$hue, ${row.slot.pattern.title.lowercase()}" else hue)
                }
                if (colour != null) {
                    Icon(
                        if (open) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Switch(
                patterned, onPattern,
                Modifier.padding(horizontal = 12.dp).semantics { contentDescription = "${row.name}: ${row.slot.pattern.title.lowercase()}" },
            )
        }
        if (open && colour != null) ColourDots(row.name, colour, onColour)
    }
}

/** Every colour as a dot. The one in use has a ring around it. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ColourDots(name: String, selected: TimelineColour, onSelect: (TimelineColour) -> Unit) {
    val colours = LocalChartColors.current
    FlowRow(
        Modifier.fillMaxWidth().padding(horizontal = 12.dp).padding(bottom = 12.dp).selectableGroup(),
        Arrangement.spacedBy(8.dp),
        maxItemsInEachRow = 6,
    ) {
        TimelineColour.entries.forEach { colour ->
            val chosen = colour == selected
            val ring = if (chosen) Modifier.border(2.5.dp, MaterialTheme.colorScheme.onSurface, CircleShape) else Modifier
            Box(
                Modifier.size(48.dp).clip(CircleShape)
                    .semantics { role = Role.RadioButton; contentDescription = "$name: ${colour.title}" }
                    .selectable(chosen, onClick = { onSelect(colour) }),
                Alignment.Center,
            ) {
                Box(Modifier.size(40.dp).then(ring).padding(5.dp).background(colours.shown(colour), CircleShape))
            }
        }
    }
}

/** A made-up piece of timeline with every kind of bar in it. */
@Composable
private fun Preview(ovens: List<String>) {
    fun bar(kind: BarKind, from: Int, to: Int, oven: Int? = null) = PlanBar(BarGroup.TOP, oven, "", from, to, kind, "")
    val lines = buildList {
        ovens.take(TimelineSlot.ovens.size).forEachIndexed { i, name ->
            if (i == 0) add("Preheat" to listOf(bar(BarKind.HEAT, 100, 76, 0)))
            add(name to listOf(bar(BarKind.WAIT, 98, 74), bar(BarKind.OVEN, 70, 30, i), bar(BarKind.REST, 30, 4)))
        }
        add("Hob" to listOf(bar(BarKind.PREP, 96, 80), bar(BarKind.HOB, 76, 46)))
        add("Grill and more" to listOf(bar(BarKind.GRILL, 96, 72), bar(BarKind.MICROWAVE, 62, 34), bar(BarKind.OTHER, 24, 2)))
    }
    val plan = MealPlan(emptyList(), lines.flatMap { it.second }, emptyList(), emptyList(), 0, emptyList(), 100, 0, 0, emptyList(), 18 * 60)
    Column(
        Modifier.fillMaxWidth()
            .background(LocalChartColors.current.panel, RoundedCornerShape(16.dp))
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(16.dp))
            .padding(horizontal = 12.dp, vertical = 8.dp)
            .clearAndSetSemantics { contentDescription = "A sample of the timeline with these colours and patterns" },
    ) {
        lines.forEach { (name, bars) -> ChartRow(name, bars, plan, now = null, selected = null, onSelect = {}) }
    }
}
