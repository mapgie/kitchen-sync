package com.mapgie.kitchensync.decisions

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.mapgie.kitchensync.data.model.CookMethod
import com.mapgie.kitchensync.data.model.CookStep
import com.mapgie.kitchensync.data.model.Food
import com.mapgie.kitchensync.data.model.Meal
import com.mapgie.kitchensync.data.model.MealItem
import com.mapgie.kitchensync.data.model.MethodKind
import com.mapgie.kitchensync.data.model.People
import com.mapgie.kitchensync.data.model.PlannerSettings
import com.mapgie.kitchensync.data.model.SwipeAction
import com.mapgie.kitchensync.data.model.SwipeList
import com.mapgie.kitchensync.data.model.SwipePair
import com.mapgie.kitchensync.data.planner.FakeDao
import com.mapgie.kitchensync.data.planner.PlannerRepository
import com.mapgie.kitchensync.engine.SERVE_KEY
import com.mapgie.kitchensync.ui.planner.PlannerViewModel
import com.mapgie.kitchensync.ui.screens.meals.MealViewScreen
import com.mapgie.kitchensync.ui.screens.meals.MealsScreen
import com.mapgie.kitchensync.ui.theme.KitchenSyncTheme
import com.mapgie.kitchensync.ui.theme.listCard
import com.mapgie.kitchensync.ui.theme.listPage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking

private val MEAL_TABS = listOf("Upcoming", "Past", "Favourites")
private const val SWIPE_TABS = "A swipe on a card does the card's action. A swipe on the tabs or on empty space changes tab."
private const val ONE_TAP = "A meal's card has no buttons. Tapping it opens Cook if it's for today or later, and View if it's past."

/** Runs the real Meals screen. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE) // measures words at their real width
@Config(application = Application::class, qualifiers = "w400dp-h800dp")
class MealListTest {

    @get:Rule(order = 0) val decisions = ProtectsDecisions()

    @get:Rule(order = 1) val emptyActivity = EmptyActivity()
    @get:Rule(order = 2) val screen = createComposeRule()

    private val planner = PlannerRepository(FakeDao())
    private val viewModel = PlannerViewModel(planner)

    private fun openTab(name: String) = screen.onNode(hasText(name) and isTab).performClick()
    private val isTab = SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab)

    private fun showMeals(vararg meals: Meal) {
        runBlocking { meals.forEach { planner.addMeal(it) } }
        screen.setContent {
            KitchenSyncTheme { Surface { viewModel.data.collectAsState().value?.let { MealsScreen(it, viewModel, {}, {}, {}, {}) } } }
        }
        screen.waitUntil(5_000) { screen.onAllNodes(hasText("Upcoming")).fetchSemanticsNodes().isNotEmpty() }
    }

    private fun meal(name: String, daysAway: Long) =
        Meal(name, name, date = LocalDate.now().plusDays(daysAway).toString(), serve = "00:00")

    /** The names of the meals listed, from the top. */
    private fun listed(vararg names: String) = names.filter { screen.onAllNodesWithText(it).fetchSemanticsNodes().isNotEmpty() }
        .sortedBy { screen.onNodeWithText(it).getUnclippedBoundsInRoot().top }

    @Test
    @Decision("Upcoming and past meals are like different screens, each on a tab of its own.")
    fun `Meals opens on Upcoming, with today's first and then the soonest, and past meals are only under Past`() {
        showMeals(meal("Later", 9), meal("Older", -9), meal("Pie today", 0), meal("Boxing Day", -2), meal("Soon", 1))
        val all = arrayOf("Later", "Older", "Pie today", "Boxing Day", "Soon")
        assertEquals(listOf("Pie today", "Soon", "Later"), listed(*all))
        openTab("Past")
        assertEquals(listOf("Boxing Day", "Older"), listed(*all))
        openTab("Upcoming")
        assertEquals(listOf("Pie today", "Soon", "Later"), listed(*all))
    }

    @Test
    fun `Favourites has every favourite, planned or past`() {
        showMeals(meal("Pie", 1).copy(favourite = true), meal("Stew", 2), meal("Curry", -5).copy(favourite = true))
        openTab("Favourites")
        assertEquals(listOf("Pie", "Curry"), listed("Pie", "Stew", "Curry"))
    }

    @Test
    fun `with no foods or meals, Upcoming offers to add a food`() {
        showMeals()
        screen.onNodeWithText("Your meals will show up here").assertIsDisplayed()
        screen.onNodeWithText("Add a food").assertIsDisplayed()
        openTab("Past")
        screen.waitUntil(5_000) { screen.onAllNodesWithText("Add a food").fetchSemanticsNodes().isEmpty() }
        screen.onNodeWithText("No past meals yet", substring = true).assertIsDisplayed()
    }

    @Test
    fun `an empty tab says why`() {
        runBlocking { planner.saveFood(Food("peas", "Peas")) }
        showMeals()
        screen.onNodeWithText("Nothing planned yet. Plan a meal and choose its day.").assertIsDisplayed()
        openTab("Past")
        screen.onNodeWithText("No past meals yet. Meals move here once their day is over.").assertIsDisplayed()
        openTab("Favourites")
        screen.onNodeWithText("No favourites yet. Swipe a meal to the right, then tap Favourite.").assertIsDisplayed()
    }

    @Test
    fun `the tabs stay in reach down a long list, and a new tab starts at its top`() {
        showMeals(*(1L..12L).flatMap { listOf(meal("Next $it", it), meal("Last $it", -it)) }.toTypedArray())
        screen.onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange)).performScrollToNode(hasText("Next 12"))
        openTab("Past")
        screen.onNodeWithText("Last 1").assertIsDisplayed()
        screen.onNode(hasText("Past") and isTab).assertIsDisplayed()
    }

    @Test
    @Decision("Upcoming, Past and Favourites are at the bottom, on top of the app's menu.")
    fun `the tabs are under the meals, at the bottom of the screen`() {
        showMeals(meal("Pie", 1))
        val tabs = MEAL_TABS.map { screen.onNode(hasText(it) and isTab).assertHeightIsAtLeast(44.dp).getUnclippedBoundsInRoot() }
        tabs.forEach { assertEquals(800.dp, it.bottom) }
        assertEquals(tabs, tabs.sortedBy { it.left })
    }

    @Test
    @Config(qualifiers = "w320dp-h568dp")
    fun `the tabs' names fit on a small phone with double-size text`() {
        screen.setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, 2f)) {
                KitchenSyncTheme { Surface { viewModel.data.collectAsState().value?.let { MealsScreen(it, viewModel, {}, {}, {}, {}) } } }
            }
        }
        screen.waitUntil(5_000) { screen.onAllNodes(isTab).fetchSemanticsNodes().isNotEmpty() }
        MEAL_TABS.forEach { name ->
            val layouts = mutableListOf<TextLayoutResult>()
            screen.onNode(hasText(name) and isTab).fetchSemanticsNode().config[SemanticsActions.GetTextLayoutResult].action!!(layouts)
            assertFalse(name, layouts.single().hasVisualOverflow)
        }
    }

    private fun chosenTab() = MEAL_TABS.single { screen.onNode(hasText(it) and isTab).fetchSemanticsNode().config[SemanticsProperties.Selected] }

    @Test
    @Decision(SWIPE_TABS)
    fun `swiping along the tabs, or where there's no card, changes tab`() {
        showMeals(meal("Pie", 1), meal("Stew", -1))
        screen.onNode(hasText("Past") and isTab).performTouchInput { swipeLeft(startX = 130f, endX = -120f) }
        screen.waitForIdle()
        assertEquals("Past", chosenTab())
        assertEquals(listOf("Stew"), listed("Pie", "Stew"))
        screen.onRoot().performTouchInput { swipe(Offset(340f, 600f), Offset(60f, 600f)) }
        screen.waitForIdle()
        assertEquals("Favourites", chosenTab())
        screen.onRoot().performTouchInput { swipe(Offset(60f, 600f), Offset(340f, 600f)) }
        screen.waitForIdle()
        assertEquals("Past", chosenTab())
    }

    @Test
    @Decision(SWIPE_TABS)
    fun `swiping a card never changes tab, even if that swipe is turned off`() {
        var swipes by mutableStateOf(SwipeList.MEALS.usual)
        runBlocking { planner.addMeal(meal("Pie", 1)) }
        screen.setContent {
            KitchenSyncTheme { Surface { viewModel.data.collectAsState().value?.let { MealsScreen(it, viewModel, {}, {}, {}, {}, swipes) } } }
        }
        screen.waitUntil(5_000) { screen.onAllNodesWithText("Pie").fetchSemanticsNodes().isNotEmpty() }
        listOf(SwipeList.MEALS.usual, SwipePair(SwipeAction.NONE, SwipeAction.NONE)).forEach {
            swipes = it
            screen.waitForIdle()
            screen.onNodeWithText("Pie").performTouchInput { swipeLeft() }
            screen.waitForIdle()
            assertEquals("Upcoming", chosenTab())
        }
    }

    /** What can be tapped on the only card there is, apart from the card. */
    private fun buttons() = screen.onAllNodes(hasClickAction() and hasAnyAncestor(hasText("Pie"))).fetchSemanticsNodes()

    @Test
    @Decision(ONE_TAP)
    fun `tapping a meal for today or later opens it in Cook`() {
        listOf(0L, 3L).forEach { day ->
            if (day == 0L) showMeals(meal("Pie", day)) else runBlocking { planner.addMeal(meal("Pie", day)) }
            screen.waitUntil(5_000) { viewModel.data.value!!.meals.single().date == meal("Pie", day).date }
            viewModel.cookingId = null
            assertEquals(0, buttons().size)
            screen.onNodeWithText("Pie").performClick()
            assertEquals("Pie", viewModel.cookingId)
            assertEquals(null, viewModel.viewingId)
        }
    }

    @Test
    @Decision(ONE_TAP)
    fun `tapping a past meal opens View, on Favourites too`() {
        showMeals(meal("Pie", -1).copy(favourite = true))
        listOf("Past", "Favourites").forEach { tab ->
            viewModel.viewingId = null
            openTab(tab)
            assertEquals(0, buttons().size)
            screen.onNodeWithText("Pie").performClick()
            assertEquals("Pie", viewModel.viewingId)
        }
        assertEquals(null, viewModel.cookingId)
    }

    @Test
    @Decision(ONE_TAP)
    fun `a favourite that isn't past opens in Cook, and so does one with no date`() {
        showMeals(meal("Pie", 2).copy(favourite = true), meal("Soup", 0).copy(date = "", favourite = true))
        openTab("Favourites")
        listOf("Pie", "Soup").forEach { name ->
            screen.onNodeWithText(name).performClick()
            assertEquals(name, viewModel.cookingId)
        }
        assertEquals(null, viewModel.viewingId)
    }

    @Test
    fun `holding a card shows a menu of everything else`() {
        showMeals(meal("Pie", 1))
        fun hold() = screen.onNodeWithText("Pie").performTouchInput { longClick() }
        hold()
        listOf("View", "Add to favourites", "Edit", "Make again").forEach { screen.onNodeWithText(it).assertIsDisplayed() }
        assertEquals(null, viewModel.cookingId)
        screen.onNodeWithText("View").performClick()
        assertEquals("Pie", viewModel.viewingId)
        hold()
        screen.onNodeWithText("Edit").performClick()
        assertEquals("Pie", viewModel.mealDraft?.name)
    }

    @Test
    @Decision("Cards are a soft fill with no outline.")
    fun `nothing is drawn round the edge of a card`() {
        lateinit var view: View
        lateinit var scheme: ColorScheme
        runBlocking { planner.addMeal(meal("Pie", 1)) }
        screen.setContent {
            view = LocalView.current
            KitchenSyncTheme {
                scheme = MaterialTheme.colorScheme
                Surface { viewModel.data.collectAsState().value?.let { MealsScreen(it, viewModel, {}, {}, {}, {}) } }
            }
        }
        screen.waitUntil(5_000) { screen.onAllNodesWithText("Pie").fetchSemanticsNodes().isNotEmpty() }
        val picture = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(picture))
        // From the side of the screen into the card, before anything in it
        val across = screen.onNodeWithText("Pie").fetchSemanticsNode().boundsInRoot.center.y.toInt()
        val colours = (0 until 28).map { picture.getPixel(it, across) }.distinct()
        assertEquals(listOf(scheme.listPage, scheme.surfaceVariant).map { it.toArgb() }, colours)
    }

    @Test
    @Decision("Make again asks for a day and time, and adds a new meal. The old one stays as it was.")
    fun `making a past meal again adds a new one for the day and time chosen`() {
        val old = meal("Pie", -1).copy(serve = "18:30", ticks = mapOf("pie-c0" to true))
        showMeals(old)
        openTab("Past")
        screen.onNodeWithText("Pie").performTouchInput { swipeLeft() }
        screen.onNodeWithText("Make again").performClick()
        screen.onNodeWithText("Day").assertIsDisplayed()
        screen.onNodeWithContentDescription("Hour, 18").performClick()
        screen.onNodeWithText("19").performClick()
        assertEquals(listOf(old), runBlocking { planner.data.first().meals })

        screen.onNodeWithText("Cook today").performClick()
        screen.waitUntil(5_000) { runBlocking { planner.data.first().meals.size } == 2 }
        val meals = runBlocking { planner.data.first().meals }.associateBy { it.id == old.id }
        assertEquals(old, meals[true])
        assertEquals(old.uncooked().copy(id = meals[false]!!.id, date = LocalDate.now().toString(), serve = "19:30"), meals[false])
        assertEquals(meals[false]!!.id, viewModel.cookingId)
    }

    @Test
    fun `a meal made again for another day waits in the list, and Cook stays where it was`() {
        showMeals(meal("Pie", -1))
        viewModel.makeAgain(meal("Pie", -1), LocalDate.now().plusDays(3), "18:00")
        screen.waitUntil(5_000) { screen.onAllNodes(hasContentDescription("Serve at 18:00")).fetchSemanticsNodes().isNotEmpty() }
        assertEquals(null, viewModel.cookingId)
    }

    @Test
    @Decision("View shows a meal's foods, Timeline, steps and what was ticked, and none of those can be changed there.")
    fun `viewing a meal shows its Timeline and what was done, with nothing to tick or change`() {
        runBlocking {
            planner.saveSettings(PlannerSettings(methods = listOf(CookMethod("oven", "Oven", MethodKind.OVEN))))
            planner.saveFood(Food("pie", "Fish pie", cook = listOf(CookStep("oven", 30.0, temp = "180"))))
            planner.addMeal(meal("Friday tea", -1).copy(serve = "18:30", items = listOf(MealItem("pie")), ticks = mapOf("pie-c0" to true, SERVE_KEY to true)))
        }
        viewModel.viewingId = "Friday tea"
        screen.setContent {
            KitchenSyncTheme { Surface { viewModel.data.collectAsState().value?.let { MealViewScreen(it, viewModel, {}, {}, {}) } } }
        }
        screen.waitUntil(5_000) { screen.onAllNodesWithText("Foods").fetchSemanticsNodes().isNotEmpty() }
        screen.onNodeWithText("Fish pie").assertExists()
        screen.onNodeWithText("Timeline").assertExists()
        screen.onNode(hasContentDescription("Fish pie", substring = true) and hasContentDescription("30 minutes", substring = true)).assertExists()
        screen.onNode(hasText("Serve up") and hasText("Done")).assertExists()
        screen.onAllNodes(isToggleable() and !hasContentDescription("Favourite Friday tea")).assertCountEquals(0)
        screen.onAllNodes(hasSetTextAction()).assertCountEquals(0)
        val buttons = screen.onAllNodes(hasClickAction()).fetchSemanticsNodes()
            .map { (it.config.getOrNull(SemanticsProperties.Text) ?: it.config[SemanticsProperties.ContentDescription]).joinToString("") }
        // How it turned out is only known after eating, so a past meal can still be given stars and a photo
        val rating = listOf("1 star", "2 stars", "3 stars", "4 stars", "5 stars", "Add a photo")
        assertEquals(rating + listOf("Favourite Friday tea", "Edit Friday tea", "Make again…", "Close"), buttons)
    }

    private val longName = "Christmas dinner for the whole family and the neighbours"

    /** Opens View on a meal with enough foods to scroll, at [font] times the usual text size. */
    private fun viewLongMeal(font: Float = 1f, foods: Int = 40) {
        runBlocking {
            repeat(foods) { planner.saveFood(Food("f$it", "Food $it")) }
            planner.addMeal(meal(longName, -1).copy(items = List(foods) { MealItem("f$it") }))
        }
        viewModel.viewingId = longName
        screen.setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, font)) {
                KitchenSyncTheme { Surface { viewModel.data.collectAsState().value?.let { MealViewScreen(it, viewModel, {}, {}, {}) } } }
            }
        }
        screen.waitUntil(5_000) { screen.onAllNodesWithText("Foods").fetchSemanticsNodes().isNotEmpty() }
    }

    private fun title() = screen.onNodeWithText(longName).assertIsDisplayed().getUnclippedBoundsInRoot()

    private fun assertTitlePins() {
        val full = title()
        assertTrue("The page starts under its title", screen.onNodeWithText("serve at", substring = true).getUnclippedBoundsInRoot().top >= full.bottom)
        screen.onNodeWithText("Food 39").performScrollTo()
        val small = title()
        assertTrue("$small", small.top >= 0.dp && small.bottom <= 64.dp && small.bottom - small.top < full.bottom - full.top)
        screen.onNodeWithContentDescription("Favourite $longName").assertIsDisplayed()
        screen.onNodeWithContentDescription("Edit $longName").assertIsDisplayed().performClick()
        assertEquals(longName, viewModel.mealDraft?.name)
        screen.onNodeWithText("serve at", substring = true).performScrollTo()
        repeat(2) { screen.onRoot().performTouchInput { swipeDown(startY = height * .5f, endY = height * .8f) } }
        screen.waitForIdle()
        assertEquals(full, title())
    }

    @Test
    @Decision("When a meal's View is scrolled, its name stays at the top.")
    fun `a meal's name, heart and pen stay at the top of View, and take less room once it's scrolled`() {
        viewLongMeal()
        assertTitlePins()
    }

    @Test
    @Config(qualifiers = "w320dp-h568dp")
    fun `a long name stays at the top on a small phone with large text too`() {
        viewLongMeal(font = 2f)
        assertTitlePins()
    }

    @Test
    @Decision("A meal's card doesn't say how many people it's for.")
    fun `a meal's card leaves out the number of people, but says if it lasts more than a day`() {
        showMeals(meal("Pie", 1).copy(people = People(2)), meal("Stew", 2).copy(people = People(4), days = 2))
        listOf("people", "adult").forEach { screen.onAllNodes(hasText(it, substring = true)).assertCountEquals(0) }
        screen.onNodeWithText("Over 2 days", substring = true).assertIsDisplayed()
    }

    @Test
    @Decision("A meal's card has its date down the whole of one side, with how long it takes under it, and its words in one column beside it.")
    fun `the name, times, days and foods share a left edge, beside a strip as tall as the card`() {
        lateinit var view: View
        lateinit var scheme: ColorScheme
        runBlocking {
            planner.saveSettings(PlannerSettings(methods = listOf(CookMethod("hob", "Hob", MethodKind.HOB))))
            planner.saveFood(Food("peas", "Peas", cook = listOf(CookStep("hob", 20.0))))
            planner.addMeal(meal("Pie", 1).copy(serve = "18:00", days = 2, items = listOf(MealItem("peas"))))
        }
        screen.setContent {
            view = LocalView.current
            KitchenSyncTheme {
                scheme = MaterialTheme.colorScheme
                Surface { viewModel.data.collectAsState().value?.let { MealsScreen(it, viewModel, {}, {}, {}, {}) } }
            }
        }
        screen.waitUntil(5_000) { screen.onAllNodesWithText("Pie").fetchSemanticsNodes().isNotEmpty() }
        fun at(what: SemanticsMatcher) = screen.onNode(what, useUnmergedTree = true).getUnclippedBoundsInRoot()
        val words = listOf(hasText("Pie"), hasContentDescription("Start 17:35, serve 18:00, 25 minutes"), hasText("Over 2 days", substring = true), hasContentDescription("Foods: Peas")).map(::at)
        assertEquals(words.toString(), 1, words.map { it.left }.toSet().size)
        assertEquals(words, words.sortedBy { it.top })

        val card = screen.onNodeWithText("Pie").fetchSemanticsNode().boundsInRoot
        val picture = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(picture))
        fun colour(x: Float, y: Float) = picture.getPixel(x.toInt(), y.toInt())
        // Clear of the rounded corners, and of the date's own words
        listOf(card.top + 1, card.bottom - 2).forEach { y -> assertEquals(scheme.surfaceVariant.toArgb(), colour(card.left + 50, y)) }
        assertEquals(scheme.listCard.toArgb(), colour(card.left + 70, card.center.y))
    }

    @Test
    fun `Make again is in line with the card's words, with the day and time together, and the date's strip goes on beside it`() {
        lateinit var view: View
        lateinit var scheme: ColorScheme
        runBlocking { planner.addMeal(meal("Pie", 1)) }
        screen.setContent {
            view = LocalView.current
            KitchenSyncTheme {
                scheme = MaterialTheme.colorScheme
                Surface { viewModel.data.collectAsState().value?.let { MealsScreen(it, viewModel, {}, {}, {}, {}) } }
            }
        }
        screen.waitUntil(5_000) { screen.onAllNodesWithText("Pie").fetchSemanticsNodes().isNotEmpty() }
        val name = screen.onNodeWithText("Pie", useUnmergedTree = true).getUnclippedBoundsInRoot()
        screen.onNodeWithText("Pie").performTouchInput { longClick() }
        screen.onNodeWithText("Make again").performClick()
        val heading = screen.onNodeWithText("Make again").getUnclippedBoundsInRoot()
        val labels = listOf("Day", "Serve at").map { screen.onNodeWithText(it).getUnclippedBoundsInRoot() }
        assertEquals(listOf(name.left, name.left), listOf(heading.left, labels[0].left))
        assertEquals(labels[0].top, labels[1].top)
        val boxes = listOf(screen.onNodeWithText("Today"), screen.onNodeWithContentDescription("Hour, 00"), screen.onNodeWithContentDescription("Minutes, 00"))
        boxes.forEach { it.assertHeightIsAtLeast(44.dp).assertWidthIsAtLeast(44.dp) }

        val picture = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(picture))
        listOf(heading, screen.onNodeWithText("Cancel").getUnclippedBoundsInRoot()).forEach {
            assertEquals(scheme.surfaceVariant.toArgb(), picture.getPixel(40, ((it.top + it.bottom) / 2).value.toInt()))
        }
    }
}
