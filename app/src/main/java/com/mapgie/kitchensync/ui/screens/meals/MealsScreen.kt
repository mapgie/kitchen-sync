package com.mapgie.kitchensync.ui.screens.meals

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.scrollable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mapgie.kitchensync.data.model.Meal
import com.mapgie.kitchensync.data.model.MealLabel
import com.mapgie.kitchensync.data.model.MealLook
import com.mapgie.kitchensync.data.model.PlannerData
import com.mapgie.kitchensync.data.model.SwipeList
import com.mapgie.kitchensync.data.model.SwipePair
import com.mapgie.kitchensync.data.photos.MealPhoto
import com.mapgie.kitchensync.engine.begins
import com.mapgie.kitchensync.engine.planMeal
import com.mapgie.kitchensync.ui.components.CardDeeds
import com.mapgie.kitchensync.ui.components.ClearText
import com.mapgie.kitchensync.ui.components.EmptyTab
import com.mapgie.kitchensync.ui.components.FavouriteMark
import com.mapgie.kitchensync.ui.components.LocalShowMealtimes
import com.mapgie.kitchensync.ui.components.MakeAgain
import com.mapgie.kitchensync.ui.components.MealtimeIcon
import com.mapgie.kitchensync.ui.components.SavedPhoto
import com.mapgie.kitchensync.ui.components.ScreenTitle
import com.mapgie.kitchensync.ui.components.SearchTitle
import com.mapgie.kitchensync.ui.components.SoftText
import com.mapgie.kitchensync.ui.components.StarsLine
import com.mapgie.kitchensync.ui.components.SwipeCard
import com.mapgie.kitchensync.ui.components.SwipedCards
import com.mapgie.kitchensync.ui.components.TagBadge
import com.mapgie.kitchensync.ui.components.TimeDot
import com.mapgie.kitchensync.ui.components.UnsavedCard
import com.mapgie.kitchensync.ui.components.photoOf
import com.mapgie.kitchensync.ui.components.rememberMakeAgain
import com.mapgie.kitchensync.ui.components.tagStrip
import com.mapgie.kitchensync.ui.planner.CookingTime
import com.mapgie.kitchensync.ui.planner.MealSearch
import com.mapgie.kitchensync.ui.planner.MealSections
import com.mapgie.kitchensync.ui.planner.PlannerViewModel
import com.mapgie.kitchensync.ui.planner.TimesText
import com.mapgie.kitchensync.ui.planner.colourOf
import com.mapgie.kitchensync.ui.planner.day
import com.mapgie.kitchensync.ui.planner.dayText
import com.mapgie.kitchensync.ui.planner.daysText
import com.mapgie.kitchensync.ui.planner.foodNames
import com.mapgie.kitchensync.ui.planner.groupIn
import com.mapgie.kitchensync.ui.planner.isPast
import com.mapgie.kitchensync.ui.planner.mealSections
import com.mapgie.kitchensync.ui.planner.mealTagNames
import com.mapgie.kitchensync.ui.planner.searchHint
import com.mapgie.kitchensync.ui.planner.shortList
import com.mapgie.kitchensync.ui.planner.tagOf
import com.mapgie.kitchensync.ui.planner.timesText
import com.mapgie.kitchensync.ui.theme.Dimens
import com.mapgie.kitchensync.ui.theme.LocalBeyondColour
import com.mapgie.kitchensync.ui.theme.PillShape
import com.mapgie.kitchensync.ui.theme.TagStrip
import com.mapgie.kitchensync.ui.theme.listCard
import com.mapgie.kitchensync.ui.theme.listPage
import com.mapgie.kitchensync.ui.theme.tagStrip
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale
import kotlinx.coroutines.launch

/** Where each thing in the list sits: in from the sides, and a gap below the one before. */
private val inList = Modifier.padding(horizontal = Dimens.page).padding(top = Dimens.cardGap)

@Composable
fun MealsScreen(
    data: PlannerData,
    viewModel: PlannerViewModel,
    onEdit: () -> Unit,
    onView: () -> Unit,
    onCook: () -> Unit,
    onNewFood: () -> Unit,
    swipes: SwipePair = SwipeList.MEALS.usual,
    look: MealLook = MealLook(),
) {
    val today = LocalDate.now()
    val sections = remember(data.meals, today) { mealSections(data.meals, today) }
    val tabs = rememberPagerState { MealTab.entries.size }
    val scope = rememberCoroutineScope()
    val cards = remember { SwipedCards() }
    val mealtimes = LocalShowMealtimes.current
    // Null when not searching. Kept while a meal that was found is open, so that going back returns to the others.
    var query by rememberSaveable { mutableStateOf<String?>(null) }

    @Composable
    fun Card(meal: Meal, search: MealSearch? = null) = MealCard(
        data, meal, viewModel.photoOf(meal), today, swipes, cards, look, search,
        onFavourite = { viewModel.setFavouriteMeal(meal.id, it) },
        onCook = { viewModel.cookingId = meal.id; onCook() },
        onEdit = { viewModel.editMeal(meal); onEdit() },
        onView = { viewModel.viewingId = meal.id; onView() },
        onAgain = { day, serve -> viewModel.makeAgain(meal, day, serve); if (day == today) onCook() },
    )

    LaunchedEffect(tabs.currentPage, query) { cards.close() }
    query?.let { words ->
        val search = remember(words, mealtimes) { MealSearch(words, mealtimes) }
        BackHandler { query = null }
        Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.listPage).imePadding()) {
            SearchTitle(words, { query = it }, searchHint(data, mealtimes), onClose = { query = null })
            FoundMeals(data, sections, search) { Card(it, search) }
        }
        return
    }
    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.listPage)) {
        // A swipe that starts on a card is the card's, and anywhere else it changes tab
        HorizontalPager(tabs, Modifier.weight(1f)) { page ->
            val (meals, none) = when (MealTab.entries[page]) {
                MealTab.UPCOMING -> sections.today + sections.upcoming to "Nothing planned yet. Plan a meal and choose its day."
                MealTab.PAST -> sections.past to "No past meals yet. Meals move here once their day is over."
                // However old, as a favourite is often a past meal to make again
                MealTab.FAVOURITES -> data.meals.filter { it.favourite } to swipes.noFavourites("a meal")
            }
            // Upcoming then has a filled button of its own
            val needsFood = page == MealTab.UPCOMING.ordinal && data.foods.isEmpty() && data.meals.isEmpty()
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = Dimens.page)) {
                item {
                    ScreenTitle("Meals") {
                        val plan = { viewModel.newMeal(mealtimes); onEdit() }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (data.meals.isNotEmpty()) {
                                IconButton({ query = "" }, Modifier.padding(end = Dimens.line).size(48.dp)) { Icon(Icons.Default.Search, contentDescription = "Search meals") }
                            }
                            if (needsFood) OutlinedButton(plan) { Text("Plan a meal") } else Button(plan) { Text("Plan a meal") }
                        }
                    }
                }
                viewModel.mealDraft?.let { draft ->
                    item { UnsavedCard("a meal", draft.name, onEdit, inList, MaterialTheme.colorScheme.listCard) }
                }
                if (needsFood) {
                    item {
                        EmptyTab("Your meals will show up here", "A meal is made from your foods, so add at least one of those first.", Modifier.fillParentMaxHeight(.7f)) {
                            Button(onNewFood) { Text("Add a food") }
                        }
                    }
                } else if (meals.isEmpty()) {
                    item { SoftText(none, inList) }
                }
                items(meals, key = { it.id }) { Card(it) }
            }
        }
        MealTabs(tabs) { scope.launch { tabs.animateScrollToPage(it.ordinal) } }
    }
}

/** The meals from every tab that [search] finds. With nothing typed yet, that's all of them. */
@Composable
private fun FoundMeals(data: PlannerData, sections: MealSections, search: MealSearch, card: @Composable (Meal) -> Unit) {
    val found = remember(data, sections, search) {
        listOf(MealTab.UPCOMING to sections.today + sections.upcoming, MealTab.PAST to sections.past)
            .map { (tab, meals) -> tab to meals.filter { search.finds(it, data) } }.filter { (_, meals) -> meals.isNotEmpty() }
    }
    val list = rememberLazyListState()
    // The best place to look for what was just typed is the top, wherever the last search had been scrolled to
    var shown by rememberSaveable { mutableStateOf(search.words.joinToString(" ")) }
    LaunchedEffect(search) {
        val words = search.words.joinToString(" ")
        if (words != shown) list.scrollToItem(0)
        shown = words
    }
    LazyColumn(Modifier.fillMaxSize(), list, PaddingValues(bottom = Dimens.page)) {
        if (found.isEmpty()) {
            item { SoftText("No meals found. Try fewer letters, or another word.", inList.semantics { liveRegion = LiveRegionMode.Polite }) }
        }
        found.forEach { (tab, meals) ->
            item(tab) {
                Text(
                    tab.title, inList.padding(top = Dimens.line).semantics { heading() },
                    color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.titleSmall,
                )
            }
            items(meals, key = { it.id }) { card(it) }
        }
    }
}

private enum class MealTab(val title: String) { UPCOMING("Upcoming"), PAST("Past"), FAVOURITES("Favourites") }

/** Within reach of a thumb, on top of the app's menu and looking like part of it. Tapped, or swiped along. */
@Composable
private fun MealTabs(tabs: PagerState, onChoose: (MealTab) -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Column(Modifier.background(scheme.surfaceContainerLow)) {
        HorizontalDivider(color = scheme.surfaceVariant)
        Row(
            Modifier.fillMaxWidth()
                .scrollable(tabs, Orientation.Horizontal, reverseDirection = true, flingBehavior = PagerDefaults.flingBehavior(tabs))
                .selectableGroup()
                .padding(horizontal = Dimens.cardGap).padding(top = Dimens.line),
        ) {
            MealTab.entries.forEach { tab ->
                val chosen = tab.ordinal == tabs.targetPage
                Box(
                    Modifier.weight(1f).heightIn(min = 48.dp).selectable(chosen, role = Role.Tab) { onChoose(tab) }.padding(horizontal = Dimens.line, vertical = 6.dp)
                        .background(if (chosen) scheme.secondaryContainer else Color.Transparent, PillShape).padding(vertical = Dimens.related),
                    Alignment.Center,
                ) {
                    val style = MaterialTheme.typography.labelLarge
                    // With very large text on a small phone, a name shrinks to fit rather than being cut short
                    BasicText(
                        tab.title, maxLines = 1, softWrap = false, autoSize = TextAutoSize.StepBased(8.sp, style.fontSize, .5.sp),
                        style = style.copy(color = if (chosen) scheme.onSecondaryContainer else scheme.onSurfaceVariant, fontWeight = if (chosen) FontWeight.Bold else style.fontWeight),
                    )
                }
            }
        }
    }
}

/**
 * A meal in brief, with its date down the side. Tapping it opens Cook, or View for a past meal, which is there to look
 * at. Everything else is a swipe or a long press away.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MealCard(
    data: PlannerData,
    meal: Meal,
    photo: MealPhoto?,
    today: LocalDate,
    swipes: SwipePair,
    cards: SwipedCards,
    look: MealLook,
    search: MealSearch?,
    onFavourite: (Boolean) -> Unit,
    onCook: () -> Unit,
    onEdit: () -> Unit,
    onView: () -> Unit,
    onAgain: (LocalDate, String) -> Unit,
) {
    val past = meal.isPast(today)
    val (times, minutes) = remember(meal, data.foods, data.settings, today) {
        val plan = planMeal(meal, data.foods.associateBy { it.id }, data.settings)
        timesText(meal, plan, today) to plan.begins(meal)
    }
    val group = look.groupIn(data.settings)
    val tag = group?.tagOf(meal)
    val colour = tag?.let { group.colourOf(it) }
    val makeAgain = rememberMakeAgain(meal)
    val scheme = MaterialTheme.colorScheme
    val strip = colour?.let { scheme.tagStrip(it, LocalBeyondColour.current) }
        ?: TagStrip(scheme.surfaceVariant, scheme.outline, scheme.onSurface, pattern = null)
    // Grows with the words in it, up to a point
    val width = STRIP * LocalDensity.current.fontScale.coerceIn(1f, 1.5f)
    SwipeCard(
        meal.id, swipes, CardDeeds(meal.favourite, onFavourite, onEdit, makeAgain::open, onView), cards,
        if (past) "View" else "Cook", if (past) onView else onCook,
        inList, scheme.listCard,
        swipeable = !makeAgain.choosing,
        // Drawn rather than laid out, as the date doesn't know how tall what's beside it is
        backing = Modifier.fillMaxWidth().tagStrip(strip, width),
        // In the same column as the words, so that the strip goes on down beside it
        below = { MakeAgain(makeAgain, meal, today, onAgain, Modifier.padding(start = width + Dimens.card, top = Dimens.related, end = Dimens.card, bottom = Dimens.cardGap)) },
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            DateStrip(
                meal.day(), today, times.length, strip, Modifier.width(width),
                time = CookingTime.of(minutes).takeIf { look.timeDots },
                // Said here when it's shown only as a colour
                tag = tag?.name?.takeIf { !look.badges },
            )
            Column(Modifier.weight(1f).padding(horizontal = Dimens.card, vertical = Dimens.cardGap), Arrangement.spacedBy(Dimens.line)) {
                Row {
                    Text(marked(meal.name, search), Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                    FavouriteMark(meal.favourite)
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(Dimens.related), itemVerticalAlignment = Alignment.CenterVertically) {
                    TimesLine(times, MealLabel.of(meal).takeIf { LocalShowMealtimes.current })
                    if (tag != null && colour != null && look.badges) TagBadge(tag.name, colour)
                }
                daysText(meal, today).ifEmpty { null }?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
                Row(horizontalArrangement = Arrangement.spacedBy(Dimens.cardGap)) {
                    Column(Modifier.weight(1f), Arrangement.spacedBy(Dimens.line)) {
                        StarsLine(meal)
                        FoodList(foodNames(meal, data), search)
                    }
                    photo?.let { SavedPhoto(it, meal.name, 72.dp, Modifier.size(72.dp)) }
                }
                // Otherwise there'd be nothing to say why this meal was found
                val tags = mealTagNames(meal, data.settings).filter { search?.isIn(it) == true && !(look.badges && it == tag?.name) }
                if (tags.isNotEmpty()) {
                    Text(marked("Tagged ${tags.joinToString(", ")}", search, from = "Tagged ".length), color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
}

/** When to cook and serve, with [mealtime]'s icon after it. It's read out as one. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TimesLine(times: TimesText, mealtime: MealLabel?) {
    FlowRow(
        Modifier.clearAndSetSemantics { contentDescription = listOfNotNull(times.spoken, mealtime?.title?.lowercase()).joinToString(", ") },
        horizontalArrangement = Arrangement.spacedBy(Dimens.related),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        Text(times.text, style = MaterialTheme.typography.labelMedium)
        mealtime?.let { MealtimeIcon(it) }
    }
}

/** [text] with what was searched for in bold and underlined, so that it doesn't rely on weight alone. Nothing before [from] is marked. */
private fun marked(text: String, search: MealSearch?, from: Int = 0): AnnotatedString = buildAnnotatedString {
    append(text)
    search?.foundIn(text)?.filter { it.first >= from }?.forEach {
        addStyle(SpanStyle(fontWeight = FontWeight.Bold, textDecoration = TextDecoration.Underline), it.first, it.last + 1)
    }
}

/** Up to two lines of a meal's foods. A screen reader gets them all, and so does View. */
@Composable
private fun FoodList(foods: List<String>, search: MealSearch?) {
    if (foods.isEmpty()) return
    val names = search?.foundFirst(foods) ?: foods
    val measurer = rememberTextMeasurer()
    val style = MaterialTheme.typography.bodyMedium
    BoxWithConstraints(Modifier.clearAndSetSemantics { contentDescription = "Foods: ${names.joinToString(", ")}" }) {
        val width = constraints.maxWidth
        val text = remember(names, search, width, style, measurer) {
            shortList(names) { !measurer.measure(marked(it, search), style, maxLines = 2, constraints = Constraints(maxWidth = width)).hasVisualOverflow }
        }
        Text(marked(text, search), color = MaterialTheme.colorScheme.onSurfaceVariant, style = style, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

private val STRIP = 64.dp

/**
 * The date, and under it how long the meal takes, with a dot for [time]. The length is read out with the times, so only
 * the date and [tag] are here.
 */
@Composable
private fun DateStrip(day: LocalDate?, today: LocalDate, length: String?, strip: TagStrip, modifier: Modifier, time: CookingTime?, tag: String?) {
    val small = MaterialTheme.typography.labelMedium
    val clear = strip.fill.takeIf { strip.pattern != null }
    CompositionLocalProvider(LocalContentColor provides strip.text) {
        Column(
            modifier.padding(vertical = Dimens.cardGap)
                .clearAndSetSemantics { contentDescription = listOfNotNull(dayText(day, today), tag).joinToString(", ") },
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (day == null) {
                ClearText("No date", small, clear)
            } else {
                ClearText(day.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.UK), small, clear)
                ClearText("${day.dayOfMonth}", MaterialTheme.typography.titleLarge, clear)
                ClearText(day.month.getDisplayName(TextStyle.SHORT, Locale.UK), small, clear)
            }
            length?.let {
                Row(Modifier.padding(top = 6.dp), Arrangement.spacedBy(if (clear == null) 4.dp else 2.dp), Alignment.CenterVertically) {
                    time?.let { TimeDot(it, clear = clear) }
                    ClearText(it, small, clear)
                }
            }
        }
    }
}
