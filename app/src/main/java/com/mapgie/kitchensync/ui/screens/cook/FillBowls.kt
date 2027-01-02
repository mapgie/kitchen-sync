package com.mapgie.kitchensync.ui.screens.cook

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.mapgie.kitchensync.data.model.Meal
import com.mapgie.kitchensync.engine.MealPlan
import com.mapgie.kitchensync.engine.PlannedBowl
import com.mapgie.kitchensync.engine.TickChange
import com.mapgie.kitchensync.engine.clockTime
import com.mapgie.kitchensync.engine.fill
import com.mapgie.kitchensync.engine.filledAt
import com.mapgie.kitchensync.engine.freeFor
import com.mapgie.kitchensync.engine.isFilled
import com.mapgie.kitchensync.engine.isIn
import com.mapgie.kitchensync.engine.usedAt
import com.mapgie.kitchensync.ui.components.AppCard
import com.mapgie.kitchensync.ui.components.BowlPicture
import com.mapgie.kitchensync.ui.components.SoftText
import com.mapgie.kitchensync.ui.components.bowlCardColour
import com.mapgie.kitchensync.ui.planner.plural
import com.mapgie.kitchensync.ui.theme.Dimens

/** The title over the bowls that are filled together: "Fill 4 bowls first" when that's before any cooking. */
internal fun bowlsTitle(plan: MealPlan): String {
    val now = plan.bowls.filter { !it.later && !it.waiting }
    val first = plan.before.map { it.key }
    return "Fill ${plural(now.size, "bowl", "bowls")}" + if (now.all { it.key in first }) " first" else ""
}

/** When to fill a bowl, if there's a time for it, and when it's used. */
internal fun bowlTimes(plan: MealPlan, bowl: PlannedBowl): String = listOfNotNull(
    plan.filledAt(bowl)?.let { "Fill it at ${clockTime(plan.serve, it)}." },
    plan.usedAt(bowl)?.let { (if (bowl.intoPan) "Into the pan at " else "Used at ") + "${clockTime(plan.serve, it)}." },
    plan.freeFor(bowl)?.let { "You can wash bowl ${it.number} and use it again." },
).joinToString(" ")

/** One bowl, with each thing that goes in to tick off. */
@Composable
internal fun BowlCard(
    bowl: PlannedBowl, plan: MealPlan, meal: Meal, onTick: (List<TickChange>) -> Unit, onSkip: (Boolean) -> Unit, modifier: Modifier = Modifier,
) {
    val skipped = meal.isSkipped(bowl.key)
    AppCard(modifier, bowlCardColour(bowl.number)) {
        Column(Modifier.padding(horizontal = Dimens.card, vertical = Dimens.cardGap)) {
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(Dimens.cardGap), Alignment.CenterVertically) {
                BowlPicture(bowl.number, 64.dp, full = bowl.contents.indices.count { meal.isIn(bowl, it) } / bowl.contents.size.toFloat())
                Column(Modifier.weight(1f)) {
                    Text("Bowl ${bowl.number}", Modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge)
                    if (skipped) Text("Skipped", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                    // Only worth saying when there's another food it could be for
                    if (plan.times.size > 1) Text("For ${bowl.name}", style = MaterialTheme.typography.bodyMedium)
                    bowlTimes(plan, bowl).takeIf { it.isNotEmpty() }?.let { SoftText(it) }
                }
                if (!meal.isFilled(bowl)) {
                    TextButton(
                        { onSkip(!skipped) },
                        Modifier.semantics { contentDescription = if (skipped) "Undo skipping bowl ${bowl.number}" else "Skip bowl ${bowl.number}" },
                    ) { Text(if (skipped) "Undo" else "Skip") }
                }
            }
            bowl.contents.forEachIndexed { i, item ->
                val isIn = meal.isIn(bowl, i)
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 48.dp).toggleable(isIn, role = Role.Checkbox) { onTick(meal.fill(bowl, i, it)) },
                    Arrangement.spacedBy(Dimens.cardGap),
                    Alignment.CenterVertically,
                ) {
                    // As wide as the bowl, so what goes in lines up with its name
                    Checkbox(isIn, onCheckedChange = null, Modifier.width(64.dp))
                    Text(
                        item, Modifier.weight(1f).alpha(if (isIn || skipped) .7f else 1f),
                        style = MaterialTheme.typography.titleMedium,
                        textDecoration = if (isIn) TextDecoration.LineThrough else null,
                    )
                }
            }
        }
    }
}
