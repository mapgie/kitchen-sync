package com.mapgie.kitchensync.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import com.mapgie.kitchensync.data.model.Appliance
import com.mapgie.kitchensync.data.model.ApplianceJob
import com.mapgie.kitchensync.ui.planner.applianceText
import com.mapgie.kitchensync.ui.theme.Dimens

/** An appliance being edited. [was] is its place in the saved kitchen, or null for a new one. */
data class ApplianceDraft(val appliance: Appliance, val was: Int? = null)

/** Ovens go in after the last oven, because each one's colour goes by its place. */
internal fun List<ApplianceDraft>.adding(appliance: Appliance): List<ApplianceDraft> {
    val at = if (appliance.bakes) indexOfLast { it.appliance.bakes } + 1 else size
    return take(at) + ApplianceDraft(appliance) + drop(at)
}

/** The appliances to save, giving any left without a name one. */
internal fun List<ApplianceDraft>.named(): List<Appliance> =
    mapIndexed { i, it -> it.appliance.copy(name = it.appliance.name.trim().ifEmpty { "Appliance ${i + 1}" }) }

/** "Oven", or "Oven 2" when there's one already. */
internal fun List<ApplianceDraft>.freeName(name: String): String {
    val taken = map { it.appliance.name.trim().lowercase() }
    return generateSequence(1) { it + 1 }.map { if (it == 1) name else "$name $it" }.first { it.lowercase() !in taken }
}

/** Every appliance in the kitchen, each on one line until it's opened, and a button to add more. */
@Composable
fun ApplianceList(drafts: List<ApplianceDraft>, onChange: (List<ApplianceDraft>) -> Unit) {
    var open by rememberSaveable { mutableStateOf<Int?>(null) }
    Column(verticalArrangement = Arrangement.spacedBy(Dimens.related)) {
        drafts.forEachIndexed { i, draft ->
            ApplianceCard(
                draft.appliance,
                isOpen = open == i,
                canBeLast = drafts.count { it.appliance.bakes } > 1,
                onToggle = { open = if (open == i) null else i },
                onChange = { edited -> onChange(drafts.mapIndexed { n, old -> if (n == i) old.copy(appliance = edited) else old }) },
                onRemove = { open = null; onChange(drafts.filterIndexed { n, _ -> n != i }) },
            )
        }
        AddAppliance { name, does ->
            val more = drafts.adding(Appliance(drafts.freeName(name), does))
            onChange(more)
            open = more.indices.first { it !in drafts.indices || more[it] !== drafts[it] }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ApplianceCard(
    appliance: Appliance,
    isOpen: Boolean,
    canBeLast: Boolean,
    onToggle: () -> Unit,
    onChange: (Appliance) -> Unit,
    onRemove: () -> Unit,
) {
    AppCard {
        Row(
            Modifier.fillMaxWidth().heightIn(min = Dimens.row)
                .semantics { role = Role.Button; stateDescription = if (isOpen) "Open" else "Closed" }
                .clickable(onClick = onToggle)
                .padding(horizontal = Dimens.card, vertical = Dimens.related),
            Arrangement.spacedBy(Dimens.related),
            Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(appliance.name.ifBlank { "No name" }, style = MaterialTheme.typography.titleMedium)
                SoftText(applianceText(appliance))
            }
            Icon(if (isOpen) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown, contentDescription = null)
        }
        if (!isOpen) return@AppCard
        Column(Modifier.padding(start = Dimens.card, end = Dimens.card, bottom = Dimens.related), Arrangement.spacedBy(Dimens.line)) {
            TextInput("Name", appliance.name, { onChange(appliance.copy(name = it)) }, maxLength = 30)
            SoftText("Use it to", Modifier.padding(top = Dimens.related))
            ToggleChips(
                listOf(ApplianceJob.BAKE to "Bake", ApplianceJob.GRILL to "Grill", ApplianceJob.MICROWAVE to "Microwave", ApplianceJob.HOB to "Hob"),
                appliance.does, { onChange(appliance.copy(does = it)) },
            )
            if ((appliance.does - ApplianceJob.HOB).size > 1) SoftText("The plan bakes, grills or microwaves in it, one at a time.")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(Dimens.section)) {
                if (appliance.bakes) SmallNumber("Trays", appliance.trays, 1..8, { onChange(appliance.copy(trays = it)) })
                if (ApplianceJob.HOB in appliance.does) SmallNumber("Rings", appliance.rings, 1..8, { onChange(appliance.copy(rings = it)) })
            }
            ToggleChips(
                buildList {
                    if (appliance.bakes) add(Setting.FAN to "Fan oven")
                    if (appliance.bakes && canBeLast) add(Setting.LAST to "Use last")
                    add(Setting.OFF to "Out of use")
                },
                buildSet {
                    if (appliance.fan) add(Setting.FAN)
                    if (appliance.last) add(Setting.LAST)
                    if (appliance.off) add(Setting.OFF)
                },
                { onChange(appliance.copy(fan = Setting.FAN in it, last = Setting.LAST in it, off = Setting.OFF in it)) },
            )
            if (appliance.bakes && canBeLast && appliance.last) {
                SoftText("Baking goes here only when the other ovens are full or at the wrong temperature. Food that rests, such as a roast, stays in the others.")
            }
            if (appliance.off) SoftText("The plan won’t use it for anything. Its setup is kept for when it’s back.")
            TextButton(onClick = onRemove, Modifier.align(Alignment.End)) { Text("Remove") }
        }
    }
}

private enum class Setting { FAN, LAST, OFF }

@Composable
private fun AddAppliance(onAdd: (String, Set<ApplianceJob>) -> Unit) {
    var choosing by rememberSaveable { mutableStateOf(false) }
    Box {
        OutlinedButton(onClick = { choosing = true }) { Text("Add an appliance") }
        DropdownMenu(choosing, { choosing = false }) {
            listOf(
                "Oven" to setOf(ApplianceJob.BAKE),
                "Hob" to setOf(ApplianceJob.HOB),
                "Grill" to setOf(ApplianceJob.GRILL),
                "Microwave" to setOf(ApplianceJob.MICROWAVE),
                "Combination oven" to setOf(ApplianceJob.BAKE, ApplianceJob.GRILL, ApplianceJob.MICROWAVE),
            ).forEach { (name, does) ->
                DropdownMenuItem(text = { Text(name) }, onClick = { choosing = false; onAdd(name, does) })
            }
        }
    }
}
