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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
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
import androidx.compose.ui.unit.Dp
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
import com.mapgie.kitchensync.ui.screens.foods.FoodsScreen
import com.mapgie.kitchensync.ui.screens.meals.MealViewScreen
import com.mapgie.kitchensync.ui.screens.meals.MealsScreen
import com.mapgie.kitchensync.ui.theme.KitchenSyncTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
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

    @Test
    @Config(qualifiers = "w360dp-h800dp")
    @Decision("All the buttons on a meal's card fit on one line.")
    fun `a meal's buttons share one line, even on a narrow phone`() {
        runBlocking { planner.saveFood(Food("pie", "Pie", cook = listOf(CookStep("oven", 30.0, temp = "180")))) }
        showMeals(meal("Pie", 1).copy(items = listOf(MealItem("pie"))))
        val middles = listOf(screen.onNodeWithText("Cook"), screen.onNodeWithContentDescription("More for Pie"))
            .map { it.getUnclippedBoundsInRoot().run { (top + bottom) / 2 } }
        assertEquals(middles.toString(), 1, middles.toSet().size)
    }

    private fun openMenu(name: String) = screen.onNodeWithContentDescription("More for $name").performClick()

    @Test
    @Decision("Cook is the main button on today's and upcoming meals, and View on past ones. The menu has the rest.")
    fun `a planned meal's card has Cook, with View in its menu`() {
        showMeals(meal("Pie", 1))
        screen.onNodeWithText("Cook").assertIsDisplayed()
        screen.onAllNodesWithText("View").assertCountEquals(0)
        openMenu("Pie")
        screen.onNodeWithText("View").performClick()
        assertEquals("Pie", viewModel.viewingId)
    }

    @Test
    @Decision("Cook is the main button on today's and upcoming meals, and View on past ones. The menu has the rest.")
    fun `a past meal's card has View, and no Cook`() {
        showMeals(meal("Pie", -1))
        screen.onNode(header).performClick()
        screen.onAllNodesWithText("Cook").assertCountEquals(0)
        screen.onNodeWithText("View").performClick()
        assertEquals("Pie", viewModel.viewingId)
    }

    @Test
    @Decision("Edit is a pen in the same spot on every card, on Foods and Meals, past meals too.")
    fun `the pen is in the same spot on a planned meal, a past meal and a food`() {
        runBlocking {
            planner.saveFood(Food("peas", "Peas"))
            planner.addMeal(meal("Pie", 1).copy(name = "A long name for a pie that takes up two lines"))
            planner.addMeal(meal("Stew", -1))
        }
        var foods by mutableStateOf(false)
        screen.setContent {
            KitchenSyncTheme {
                Surface {
                    viewModel.data.collectAsState().value?.let { if (foods) FoodsScreen(it, viewModel, {}) else MealsScreen(it, viewModel, {}, {}, {}) }
                }
            }
        }
        /** How far the pen is from the right of the screen, and below the top of the name. */
        fun pen(name: String): Pair<Dp, Dp> {
            screen.waitUntil(5_000) { screen.onAllNodesWithText(name).fetchSemanticsNodes().isNotEmpty() }
            val pen = screen.onNodeWithContentDescription("Edit $name").getUnclippedBoundsInRoot()
            return pen.right to (pen.top + pen.bottom) / 2 - screen.onNodeWithText(name).getUnclippedBoundsInRoot().top
        }
        val planned = pen("A long name for a pie that takes up two lines")
        screen.onNode(header).performClick()
        assertEquals(planned, pen("Stew"))
        foods = true
        val food = pen("Peas")
        assertEquals(planned.first, food.first)
        // A food's name is in smaller letters, so the middle of its first line is a little higher
        assertEquals(planned.second.value, food.second.value, 2f)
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
        openMenu("Pie")
        screen.onNodeWithText("Make again…").performClick()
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
        screen.waitUntil(5_000) { screen.onAllNodesWithText("18:00").fetchSemanticsNodes().isNotEmpty() }
        assertEquals(null, viewModel.cookingId)
    }

    @Test
    @Decision("View shows a meal's foods, Timeline, steps and what was ticked, and nothing there can be changed.")
    fun `viewing a meal shows its Timeline and what was done, with nothing to tick or change`() {
        runBlocking {
            planner.saveSettings(PlannerSettings(methods = listOf(CookMethod("oven", "Oven", MethodKind.OVEN))))
            planner.saveFood(Food("pie", "Fish pie", cook = listOf(CookStep("oven", 30.0, temp = "180"))))
            planner.addMeal(meal("Friday tea", -1).copy(serve = "18:30", items = listOf(MealItem("pie")), ticks = mapOf("pie-c0" to true, SERVE_KEY to true)))
        }
        viewModel.viewingId = "Friday tea"
        screen.setContent {
            KitchenSyncTheme { Surface { viewModel.data.collectAsState().value?.let { MealViewScreen(it, viewModel, {}, {}) } } }
        }
        screen.waitUntil(5_000) { screen.onAllNodesWithText("Foods").fetchSemanticsNodes().isNotEmpty() }
        screen.onNodeWithText("Fish pie").assertExists()
        screen.onNodeWithText("Timeline").assertExists()
        screen.onNode(hasContentDescription("Fish pie", substring = true) and hasContentDescription("30 minutes", substring = true)).assertExists()
        screen.onNode(hasText("Serve up") and hasText("Done")).assertExists()
        screen.onAllNodes(isToggleable()).assertCountEquals(0)
        screen.onAllNodes(hasSetTextAction()).assertCountEquals(0)
        val buttons = screen.onAllNodes(hasClickAction()).fetchSemanticsNodes().map { it.config[SemanticsProperties.Text].joinToString("") }
        assertEquals(listOf("Make again…", "Close"), buttons)
    }

    @Test
    @Decision("A meal's card doesn't say how many people it's for.")
    fun `a meal's card leaves out the number of people, but says if it lasts more than a day`() {
        showMeals(meal("Pie", 1).copy(people = 2), meal("Stew", 2).copy(people = 4, days = 2))
        screen.onAllNodes(hasText("people", substring = true)).assertCountEquals(0)
        screen.onNodeWithText("Over 2 days", substring = true).assertIsDisplayed()
    }

    @Test
    fun `a screen reader says what the time on a meal's card is`() {
        showMeals(meal("Pie", 1))
        screen.onNode(hasContentDescription("Serve at") and hasText("00:00")).assertIsDisplayed()
    }

    @Test
    fun `with only past meals, it says nothing is planned`() {
        showMeals(meal("Boxing Day", -2))
        screen.onNodeWithText("Nothing planned yet. Plan a meal and choose its day.").assertIsDisplayed()
        screen.onNode(header).assertIsDisplayed()
    }
}
