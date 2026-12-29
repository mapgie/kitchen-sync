package com.mapgie.kitchensync.decisions

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.unit.height
import com.mapgie.kitchensync.data.model.CookMethod
import com.mapgie.kitchensync.data.model.CookStep
import com.mapgie.kitchensync.data.model.Food
import com.mapgie.kitchensync.data.model.Meal
import com.mapgie.kitchensync.data.model.MealItem
import com.mapgie.kitchensync.data.model.MethodKind
import com.mapgie.kitchensync.data.model.PlannerSettings
import com.mapgie.kitchensync.data.planner.FakeDao
import com.mapgie.kitchensync.data.planner.PlannerRepository
import com.mapgie.kitchensync.engine.SERVE_KEY
import com.mapgie.kitchensync.ui.planner.PlannerViewModel
import com.mapgie.kitchensync.ui.planner.dayText
import com.mapgie.kitchensync.ui.screens.meals.MealViewScreen
import com.mapgie.kitchensync.ui.screens.meals.MealsScreen
import com.mapgie.kitchensync.ui.theme.KitchenSyncTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate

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
    private val header = hasText("Past meals") and hasClickAction()

    private fun showMeals(vararg meals: Meal) {
        runBlocking { meals.forEach { planner.addMeal(it) } }
        screen.setContent {
            KitchenSyncTheme { Surface { viewModel.data.collectAsState().value?.let { MealsScreen(it, viewModel, {}, {}, {}) } } }
        }
        screen.waitUntil(5_000) { screen.onAllNodes(hasText("Upcoming meals")).fetchSemanticsNodes().isNotEmpty() }
    }

    private fun meal(name: String, daysAway: Long) =
        Meal(name, name, date = LocalDate.now().plusDays(daysAway).toString(), serve = "00:00")

    @Test
    @Decision("Meals in the past are hidden under a \"Past meals\" cut.")
    fun `past meals stay folded away until Past meals is tapped`() {
        showMeals(meal("Pie today", 0), meal("Boxing Day", -2))
        screen.onNodeWithText("Pie today").assertIsDisplayed()
        screen.onAllNodesWithText("Boxing Day").assertCountEquals(0)

        screen.onNode(header).performClick()
        screen.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("Boxing Day"))
        screen.onNodeWithText("Boxing Day").assertIsDisplayed()

        screen.onNode(hasScrollToNodeAction()).performScrollToNode(header)
        screen.onNode(header).performClick()
        screen.onAllNodesWithText("Boxing Day").assertCountEquals(0)
    }

    @Test
    @Decision("Planned upcoming meals can be seen on the Meals screen.")
    fun `upcoming meals have their own heading under today's, soonest first`() {
        showMeals(meal("Later", 9), meal("Pie today", 0), meal("Soon", 1))
        val names = listOf("Pie today", "Upcoming meals", "Soon", "Later")
        assertEquals(names, names.sortedBy { screen.onNodeWithText(it).getUnclippedBoundsInRoot().top })
    }

    /** What can be tapped on the only card there is, apart from the card. */
    private fun buttons() = screen.onAllNodes(hasClickAction() and hasAnyAncestor(hasText("Pie"))).fetchSemanticsNodes()
        .map { it.config[SemanticsProperties.Text].joinToString("") }

    @Test
    @Decision("A meal's card has one button: Cook if it's for today or later, and View if it's past.")
    fun `today's and upcoming meals have only Cook`() {
        showMeals(meal("Pie", 0))
        assertEquals(listOf("Cook"), buttons())
        runBlocking { planner.addMeal(meal("Pie", 3)) }
        screen.waitUntil(5_000) { viewModel.data.value!!.meals.single().date == meal("Pie", 3).date }
        assertEquals(listOf("Cook"), buttons())
        screen.onNodeWithText("Cook").performClick()
        assertEquals("Pie", viewModel.cookingId)
    }

    @Test
    @Decision("A meal's card has one button: Cook if it's for today or later, and View if it's past.")
    fun `past meals have only View`() {
        showMeals(meal("Pie", -1))
        screen.onNode(header).performClick()
        assertEquals(listOf("View"), buttons())
        screen.onNodeWithText("View").performClick()
        assertEquals("Pie", viewModel.viewingId)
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
                Surface { viewModel.data.collectAsState().value?.let { MealsScreen(it, viewModel, {}, {}, {}) } }
            }
        }
        screen.waitUntil(5_000) { screen.onAllNodesWithText("Pie").fetchSemanticsNodes().isNotEmpty() }
        val picture = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(picture))
        // From the side of the screen into the card, before anything in it
        val across = screen.onNodeWithText("Pie").fetchSemanticsNode().boundsInRoot.center.y.toInt()
        val colours = (0 until 28).map { picture.getPixel(it, across) }.distinct()
        assertEquals(listOf(scheme.surface, scheme.surfaceContainer).map { it.toArgb() }, colours)
    }

    @Test
    @Decision("Make again asks for a day and time, and adds a new meal. The old one stays as it was.")
    fun `making a past meal again adds a new one for the day and time chosen`() {
        val old = meal("Pie", -1).copy(serve = "18:30", ticks = mapOf("pie-c0" to true))
        showMeals(old)
        screen.onNode(header).performClick()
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
        screen.waitUntil(5_000) { screen.onAllNodesWithText("Serve at 18:00").fetchSemanticsNodes().isNotEmpty() }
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
        assertEquals(listOf("Favourite Friday tea", "Edit Friday tea", "Make again…", "Close"), buttons)
    }

    @Test
    @Decision("A meal's card doesn't say how many people it's for.")
    fun `a meal's card leaves out the number of people, but says if it lasts more than a day`() {
        showMeals(meal("Pie", 1).copy(people = 2), meal("Stew", 2).copy(people = 4, days = 2))
        screen.onAllNodes(hasText("people", substring = true)).assertCountEquals(0)
        screen.onNodeWithText("Over 2 days", substring = true).assertIsDisplayed()
    }

    @Test
    @Decision("A meal's card lines its words up in one column beside the date, with its button at the bottom left.")
    fun `the name, time, days and foods share a left edge, and Cook is on its own underneath, level with the date`() {
        runBlocking { planner.saveFood(Food("peas", "Peas")) }
        showMeals(meal("Pie", 1).copy(days = 2, items = listOf(MealItem("peas"))))
        fun at(what: SemanticsMatcher) = screen.onNode(what, useUnmergedTree = true).getUnclippedBoundsInRoot()
        val words = listOf(hasText("Pie"), hasText("Serve at 00:00"), hasText("Over 2 days", substring = true), hasContentDescription("Foods: Peas")).map(::at)
        assertEquals(words.toString(), 1, words.map { it.left }.toSet().size)
        assertEquals(words, words.sortedBy { it.top })
        val cook = screen.onNodeWithText("Cook").getUnclippedBoundsInRoot()
        val date = at(hasContentDescription(dayText(LocalDate.now().plusDays(1), LocalDate.now())))
        assertEquals(date.left, cook.left)
        assertTrue(cook.top >= words.last().bottom)
    }

    @Test
    @Decision("The headings on Meals are small and quiet, not large and bold.")
    fun `Today, Upcoming meals and Past meals are smaller than a meal's name`() {
        showMeals(meal("Pie", 0), meal("Stew", -1))
        fun height(text: String) = screen.onNodeWithText(text, useUnmergedTree = true).getUnclippedBoundsInRoot().height
        listOf("Today", "Upcoming meals", "Past meals").forEach { assertTrue(it, height(it) < height("Pie")) }
    }

    @Test
    fun `with only past meals, it says nothing is planned`() {
        showMeals(meal("Boxing Day", -2))
        screen.onNodeWithText("Nothing planned yet. Plan a meal and choose its day.").assertIsDisplayed()
        screen.onNode(header).assertIsDisplayed()
    }
}
