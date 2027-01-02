package com.mapgie.kitchensync.ui.screens.cook

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Kitchen
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.mapgie.kitchensync.alarm.CookTimer
import com.mapgie.kitchensync.data.model.Meal
import com.mapgie.kitchensync.data.model.PlannerData
import com.mapgie.kitchensync.engine.clockTime
import com.mapgie.kitchensync.engine.leftBehind
import com.mapgie.kitchensync.engine.listText
import com.mapgie.kitchensync.engine.planMeal
import com.mapgie.kitchensync.engine.postponed
import com.mapgie.kitchensync.engine.stillCooking
import com.mapgie.kitchensync.ui.components.AppCard
import com.mapgie.kitchensync.ui.components.DayAndTime
import com.mapgie.kitchensync.ui.components.FormScreen
import com.mapgie.kitchensync.ui.components.Section
import com.mapgie.kitchensync.ui.components.SoftText
import com.mapgie.kitchensync.ui.planner.day
import com.mapgie.kitchensync.ui.planner.dayText
import com.mapgie.kitchensync.ui.planner.otherPartText
import com.mapgie.kitchensync.ui.planner.plural
import com.mapgie.kitchensync.ui.theme.Dimens
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

/** The day after the meal's own, or today if that has gone, as after midnight "tomorrow" is today. */
internal fun postponeTo(meal: Meal, today: LocalDate): LocalDate = maxOf((meal.day() ?: today).plusDays(1), today)

/** Chooses when to finish [meal], showing the new times before anything is saved. */
@Composable
fun PostponeScreen(
    data: PlannerData,
    meal: Meal,
    timers: List<CookTimer>,
    onPostpone: (LocalDate, String) -> Unit,
    onClose: () -> Unit,
    now: LocalDateTime = remember { LocalDateTime.now() },
) {
    val today = now.toLocalDate()
    var date by rememberSaveable { mutableStateOf(postponeTo(meal, today).toString()) }
    var serve by rememberSaveable { mutableStateOf(meal.serve) }
    val day = LocalDate.parse(date)
    val foods = remember(data.foods) { data.foods.associateBy { it.id } }
    val plan = remember(meal, data) { planMeal(meal, foods, data.settings) }
    val after = remember(meal, data, date, serve) { meal.postponed(plan, day, serve, today, newId = "rest") }
    val later = after.next
    val left = remember(later, data) { planMeal(later, foods, data.settings) }
    val begins = left.jobs.filterNot(later::hasSkipped).maxOfOrNull { it.before }?.let { day.atStartOfDay().plusMinutes((left.serve - it).toLong()) }
    val isTomorrow = day == today.plusDays(1)

    FormScreen(
        title = "Postpone",
        saveLabel = if (isTomorrow) "Move to tomorrow" else if (day == today) "Move to later today" else "Move to ${dayText(day, today)}",
        problem = if (begins != null && begins < now) "That’s too soon. The first step would be at ${clockTime(left.serve, left.start)}." else null,
        onSave = { if (begins == null || begins >= now) { onPostpone(day, serve); onClose() } },
        onCancel = onClose,
        intro = meal.name,
    ) {
        DayAndTime(day, serve, { date = (it ?: day).toString() }, { serve = it }, from = today)
        Section(if (isTomorrow) "Tomorrow" else dayText(day, today)) {
            AppCard {
                Column(Modifier.fillMaxWidth().padding(Dimens.card), Arrangement.spacedBy(Dimens.cardGap)) {
                    if (begins != null && begins.toLocalDate() < day) SoftText("Starts ${dayText(begins.toLocalDate(), today).replace("Today", "today")}")
                    left.before.filterNot { later.isSkipped(it.key) }.forEach { Time("Before", "${it.name}: ${it.what.replaceFirstChar(Char::lowercaseChar)}") }
                    left.jobs.filterNot(later::hasSkipped).forEach { Time(clockTime(left.serve, it.before), it.title) }
                    Time(clockTime(left.serve, left.end), "Serve up")
                }
            }
        }
        if (after.rest != null) {
            val done = plan.before.count { meal.isDone(it.key) } + plan.jobs.count { it.keys.all(meal::isDone) }
            Section("Before you stop") {
                val cooking = plan.stillCooking(meal)
                if (cooking.isNotEmpty()) {
                    Note(Icons.Default.WarningAmber, "Is the ${listText(cooking.map { it.replaceFirstChar(Char::lowercaseChar) })} off the heat?", "Anything you’ve ticked counts as finished.")
                }
                Note(Icons.Default.Check, "${plural(done, "step stays", "steps stay")} on ${dayText(meal.day() ?: today, today).replace("Today", "today")}", "They’re done, at the times you did them. The rest gets a meal of its own.")
                val missed = plan.leftBehind(after, left)
                if (missed.isNotEmpty()) Note(Icons.Default.WarningAmber, "Not ticked, and not moved", "${missed.joinToString(". ")}. What ${if (missed.size == 1) "it goes" else "they go"} with is done, so tick ${if (missed.size == 1) "it" else "them"} first if you did ${if (missed.size == 1) "it" else "them"}.")
                timers.filter { it.mealId == meal.id }.sortedBy { it.ends }.forEach {
                    val ends = it.ends.atZone(ZoneId.systemDefault())
                    Note(Icons.Default.Timer, "Your timer still rings at ${clockTime(ends.hour * 60 + ends.minute, 0)}", "It’s for: ${it.title}.")
                }
                Note(Icons.Default.Kitchen, "Does anything need to go in the fridge?", "Kitchen Sync can’t tell, so check before you leave it.")
            }
        }
    }
}

@Composable
private fun Time(time: String, what: String) = Row(Modifier.semantics(mergeDescendants = true) {}, Arrangement.spacedBy(Dimens.card)) {
    Text(time, Modifier.widthIn(min = 52.dp), style = MaterialTheme.typography.titleMedium)
    Text(what, style = MaterialTheme.typography.bodyLarge)
}

@Composable
private fun Note(icon: ImageVector, title: String, text: String) = Row(Modifier.semantics(mergeDescendants = true) {}, Arrangement.spacedBy(Dimens.cardGap)) {
    Icon(icon, contentDescription = null, Modifier.padding(top = 2.dp).size(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
    Column {
        Text(title, style = MaterialTheme.typography.titleMedium)
        SoftText(text)
    }
}

/** Says which day has the other part of a meal cooked over two days, with a way to get there. */
@Composable
internal fun OtherPartCard(data: PlannerData, meal: Meal, today: LocalDate, onOpen: (String) -> Unit) {
    AppCard(Modifier.padding(horizontal = Dimens.page).padding(top = Dimens.page)) {
        Column(Modifier.fillMaxWidth().padding(Dimens.card), Arrangement.spacedBy(Dimens.line)) {
            Text("${otherPartText(meal, data.meals, today)}.", style = MaterialTheme.typography.titleMedium)
            if (meal.startedIn != null) SoftText("Only the steps that were left are here.")
            Row {
                listOfNotNull(meal.startedIn?.let { it.meal to "See what’s done" }, meal.finishedIn?.let { it.meal to "See what’s left" })
                    .filter { (id, _) -> data.meals.any { it.id == id } }
                    .forEach { (id, label) -> TextButton({ onOpen(id) }, contentPadding = PaddingValues(end = Dimens.card)) { Text(label) } }
            }
        }
    }
}
